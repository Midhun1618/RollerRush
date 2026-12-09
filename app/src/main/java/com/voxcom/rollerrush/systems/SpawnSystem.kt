package com.voxcom.rollerrush.systems

import com.voxcom.rollerrush.entities.Obstacle
import com.voxcom.rollerrush.entities.ObstacleType
import com.voxcom.rollerrush.entities.PowerUpType
import com.voxcom.rollerrush.game.GameWorld
import com.voxcom.rollerrush.utils.Constants
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

class SpawnSystem {

    private val rng = Random(System.nanoTime())

    private val earlyTypes = arrayOf(ObstacleType.GROUND)

    private val midTypes = arrayOf(
        ObstacleType.GROUND,
        ObstacleType.TALL
    )

    private val lateTypes = arrayOf(
        ObstacleType.GROUND,
        ObstacleType.TALL,
        ObstacleType.MOVING
    )

    private var timer = Constants.FIRST_SPAWN_DELAY
    private var powerUpTimer = Constants.SPEED_BOOST_SPAWN_MIN
    private var nextRushRubyDistance = 0

    private var mysteryBubbleSpawned = false
    private var nextMysteryBubbleDistance = 0

    // Spawn safety tuning.
    private val minimumObstacleGap = 380f
    private val containerProtection = 650f
    private val retryDelay = 0.35f

    private companion object {
        /** Distance between coins along a jump arc. */
        const val COIN_SPACING = 26f

        /** Coin centre sits this far above the ideal feet path. */
        const val COIN_BODY_OFFSET = 14f

        /** Fraction of the jump height the arc rises (lower = flatter arc). */
        const val ARC_HEIGHT_SCALE = 0.9f

        /** Chance that an obstacle gets a coin arc. */
        const val ARC_CHANCE = 0.85f

        /** Barricades are slid under: coins form a low line on the ground. */
        const val SLIDE_LINE_SPACING = 24f
        const val SLIDE_LINE_HEIGHT = 24f
    }

    fun reset() {
        timer = Constants.FIRST_SPAWN_DELAY
        powerUpTimer = Constants.SPEED_BOOST_SPAWN_MIN

        nextRushRubyDistance = rng.nextInt(1000, 3001)

        mysteryBubbleSpawned = false
        nextMysteryBubbleDistance = rng.nextInt(555, 5555)
    }

    fun update(dt: Float, world: GameWorld) {

        timer -= dt
        powerUpTimer -= dt

        val right = maxOf(
            world.camera.viewWidth,
            world.camera.visibleRight
        )

        // ---------------------------------------------------------
        // RUSH RUBY (never inside / near a container event)
        // ---------------------------------------------------------

        val rubyX = right + Constants.SPAWN_MARGIN + 100f

        if (
            world.scoreSystem.distanceMeters >= nextRushRubyDistance &&
            !world.isContainerNear(rubyX, containerProtection)
        ) {

            val ruby = world.acquireRushRuby()

            if (ruby != null) {

                ruby.init(
                    rubyX,
                    Constants.GROUND_Y - 72f
                )

                nextRushRubyDistance =
                    world.scoreSystem.distanceMeters +
                            rng.nextInt(1000, 2001)
            }
        }

        // ---------------------------------------------------------
        // SPEED BOOST (never inside / near a container event)
        // ---------------------------------------------------------

        if (powerUpTimer <= 0f) {

            val boostX = right + Constants.SPAWN_MARGIN + 80f

            if (world.isContainerNear(boostX, containerProtection)) {

                powerUpTimer = retryDelay

            } else {

                if (
                    world.scoreSystem.distanceMeters >=
                    Constants.SPEED_BOOST_UNLOCK_METERS
                ) {

                    val powerUp = world.acquirePowerUp()

                    if (powerUp != null) {
                        powerUp.init(
                            PowerUpType.SPEED,
                            boostX,
                            Constants.GROUND_Y - 72f
                        )
                    }
                }

                powerUpTimer =
                    Constants.SPEED_BOOST_SPAWN_MIN +
                            rng.nextFloat() *
                            (
                                    Constants.SPEED_BOOST_SPAWN_MAX -
                                            Constants.SPEED_BOOST_SPAWN_MIN
                                    )
            }
        }

        // ---------------------------------------------------------
        // MYSTERY BUBBLE
        // ---------------------------------------------------------

        if (
            !mysteryBubbleSpawned &&
            world.scoreSystem.distanceMeters >= nextMysteryBubbleDistance
        ) {

            if (!world.isContainerNear(right + 80f, containerProtection)) {

                world.mysteryBubble.init(
                    right + Constants.SPAWN_MARGIN + 80f,
                    Constants.GROUND_Y - 65f
                )

                mysteryBubbleSpawned = true
            }
        }

        // ---------------------------------------------------------
        // OBSTACLE SPAWNING
        // ---------------------------------------------------------

        if (timer > 0f) return

        val meters = world.scoreSystem.distanceMeters

        val baseTypes = when {
            meters >= Constants.MOVING_UNLOCK_METERS -> lateTypes
            meters >= Constants.TALL_UNLOCK_METERS -> midTypes
            else -> earlyTypes
        }

        val type = chooseObstacleType(meters, baseTypes)

        val obstacle = world.acquireObstacle()

        if (obstacle == null) {
            timer = retryDelay
            return
        }

        // Measure the obstacle, but keep it inactive until placement is valid.
        obstacle.init(type, right)
        val width = obstacle.width
        obstacle.active = false

        val speed = coinSpeed(world)
        val extra = extraSpeed(type)
        val isSlideType = type == ObstacleType.BARRICADE
        val halfSpan =
            if (isSlideType) width / 2f + 20f
            else arcHalfSpan(world, speed, width)

        // Place the obstacle so its coin arc starts fully off-screen.
        // Faster-than-world obstacles (moving / cart) are pushed further right
        // so they reach the player exactly when the arc apex does.
        val arcCenterTarget = right + Constants.SPAWN_MARGIN + halfSpan
        val obstacleCenter = Constants.PLAYER_X +
                (arcCenterTarget - Constants.PLAYER_X) * (speed + extra) / speed
        val spawnX = obstacleCenter - width / 2f

        // Container event: preserve the timer and retry shortly.
        if (world.isContainerNear(spawnX, containerProtection)) {
            timer = retryDelay
            return
        }

        if (hasObstacleTooClose(world, spawnX)) {
            timer = retryDelay
            return
        }

        obstacle.init(type, spawnX)

        timer = world.difficulty.nextSpawnInterval(rng)

        // ---------------------------------------------------------
        // COIN ARC (matches the real jump trajectory)
        // ---------------------------------------------------------

        if (rng.nextFloat() < ARC_CHANCE) {
            if (isSlideType) {
                spawnSlideLine(world, obstacle, halfSpan)
            } else {
                spawnJumpArc(world, obstacle, speed, extra, halfSpan)
            }
        }
    }

    // -------------------------------------------------------------
    // SPACING VALIDATION
    // -------------------------------------------------------------

    private fun hasObstacleTooClose(
        world: GameWorld,
        spawnX: Float
    ): Boolean {

        return world.obstacles.any { obstacle ->

            if (!obstacle.active) {
                false
            } else {

                val obstacleRight = obstacle.x + obstacle.width

                val gap = when {

                    spawnX >= obstacleRight ->
                        spawnX - obstacleRight

                    spawnX + minimumObstacleGap >= obstacle.x ->
                        0f

                    else ->
                        Float.MAX_VALUE
                }

                gap < minimumObstacleGap
            }
        }
    }

    // -------------------------------------------------------------
    // OBSTACLE SELECTION
    // -------------------------------------------------------------

    private fun chooseObstacleType(
        meters: Int,
        baseTypes: Array<ObstacleType>
    ): ObstacleType {

        if (
            meters >= Constants.BARRICADE_UNLOCK_METERS &&
            rng.nextFloat() < Constants.BARRICADE_SPAWN_CHANCE
        ) {
            return ObstacleType.BARRICADE
        }

        if (
            meters >= Constants.CART_UNLOCK_METERS &&
            rng.nextFloat() < Constants.CART_SPAWN_CHANCE
        ) {
            return ObstacleType.SHOPPING_CART
        }

        if (
            meters >= Constants.OVERHEAD_UNLOCK_METERS &&
            rng.nextFloat() < 0.12f
        ) {
            return ObstacleType.OVERHEAD
        }

        return baseTypes[rng.nextInt(baseTypes.size)]
    }

    // -------------------------------------------------------------
    // JUMP ARC MATH
    // -------------------------------------------------------------

    /** World scroll speed without temporary speed-boost scaling. */
    private fun coinSpeed(world: GameWorld): Float =
        world.difficulty.speed * world.controller.stats.speedMultiplier

    /** Extra leftward speed some obstacles have on top of the world scroll. */
    private fun extraSpeed(type: ObstacleType): Float = when (type) {
        ObstacleType.MOVING -> Constants.MOVING_EXTRA_SPEED
        ObstacleType.SHOPPING_CART -> Constants.CART_EXTRA_SPEED
        else -> 0f
    }

    /** Half of the horizontal distance covered during one full jump. */
    private fun halfFlightDistance(world: GameWorld, speed: Float): Float {
        val jumpHeight = world.controller.stats.jumpHeight
        val airTime = 2f * sqrt(2f * jumpHeight / Constants.GRAVITY)
        return speed * airTime / 2f
    }

    /** Half width of the coin arc: inside the jump, wide enough to clear the obstacle. */
    private fun arcHalfSpan(
        world: GameWorld,
        speed: Float,
        obstacleWidth: Float
    ): Float {
        val halfFlight = halfFlightDistance(world, speed)

        return (halfFlight * 0.8f)
            .coerceAtLeast(obstacleWidth / 2f + 30f)
            .coerceAtMost(halfFlight * 0.95f)
    }

    // -------------------------------------------------------------
    // COIN PATTERN SAFETY
    // -------------------------------------------------------------

    private fun coinPatternIsClear(
        world: GameWorld,
        centerX: Float,
        halfSpan: Float
    ): Boolean {

        val left = centerX - halfSpan - 30f
        val right = centerX + halfSpan + 30f

        val overlap = world.coins.any { coin ->
            coin.active && coin.centerX in left..right
        }

        val containerNear =
            world.isContainerNear(left, containerProtection) ||
                    world.isContainerNear(centerX, containerProtection) ||
                    world.isContainerNear(right, containerProtection)

        return !overlap && !containerNear
    }

    /** Low straight line of coins under a barricade, collected while sliding. */
    private fun spawnSlideLine(
        world: GameWorld,
        obstacle: Obstacle,
        halfSpan: Float
    ) {
        val centerX = obstacle.x + obstacle.width / 2f

        if (!coinPatternIsClear(world, centerX, halfSpan)) return

        val count = (halfSpan * 2f / SLIDE_LINE_SPACING)
            .roundToInt()
            .plus(1)
            .coerceAtLeast(5)

        val step = (2f * halfSpan) / (count - 1)

        for (i in 0 until count) {

            val coin = world.acquireCoin() ?: return

            coin.init(
                centerX - halfSpan + i * step,
                Constants.GROUND_Y - SLIDE_LINE_HEIGHT,
                i * 0.35f
            )
        }
    }

    /**
     * Coins follow the player's real jump parabola:
     *   height(dx) = jumpHeight * (1 - (dx / halfFlight)^2)
     * centred on the obstacle (or on where a faster obstacle will be
     * when it reaches the player), so a well-timed jump collects them all.
     */
    private fun spawnJumpArc(
        world: GameWorld,
        obstacle: Obstacle,
        speed: Float,
        extra: Float,
        halfSpan: Float
    ) {

        val jumpHeight = world.controller.stats.jumpHeight
        val halfFlight = halfFlightDistance(world, speed)

        val obstacleCenter = obstacle.x + obstacle.width / 2f

        val centerX = Constants.PLAYER_X +
                (obstacleCenter - Constants.PLAYER_X) * speed / (speed + extra)

        if (!coinPatternIsClear(world, centerX, halfSpan)) return

        val count = (halfSpan * 2f / COIN_SPACING)
            .roundToInt()
            .plus(1)
            .coerceIn(5, 9)

        val hop =
            if (obstacle.type == ObstacleType.MOVING) Constants.MOVING_HOP_HEIGHT else 0f

        val clearance =
            obstacle.height + hop + Constants.COIN_RADIUS + 8f

        val clearHalf =
            obstacle.width / 2f + Constants.COIN_RADIUS + 6f

        for (i in 0 until count) {

            val coin = world.acquireCoin() ?: return

            val dx = -halfSpan + (2f * halfSpan) * i / (count - 1)
            val ratio = dx / halfFlight

            var above = COIN_BODY_OFFSET +
                    jumpHeight * ARC_HEIGHT_SCALE *
                    (1f - ratio * ratio).coerceAtLeast(0f)

            // Static obstacles: never let a coin overlap the obstacle itself.
            if (extra == 0f && abs(dx) < clearHalf) {
                above = maxOf(above, clearance)
            }

            coin.init(
                centerX + dx,
                Constants.GROUND_Y - above,
                i * 0.35f
            )
        }
    }
}