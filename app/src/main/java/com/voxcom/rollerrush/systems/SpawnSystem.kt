package com.voxcom.rollerrush.systems

import com.voxcom.rollerrush.entities.Obstacle
import com.voxcom.rollerrush.entities.ObstacleType
import com.voxcom.rollerrush.game.GameWorld
import com.voxcom.rollerrush.utils.Constants
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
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
    private val coinPatternProtection = 145f
    private val retryDelay = 0.35f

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
        // RUSH RUBY
        // ---------------------------------------------------------

        if (world.scoreSystem.distanceMeters >= nextRushRubyDistance) {

            val ruby = world.acquireRushRuby()

            if (ruby != null) {

                ruby.init(
                    right + Constants.SPAWN_MARGIN + 100f,
                    Constants.GROUND_Y - 72f
                )

                nextRushRubyDistance =
                    world.scoreSystem.distanceMeters +
                            rng.nextInt(1000, 2001)
            }
        }

        // ---------------------------------------------------------
        // SPEED BOOST
        // ---------------------------------------------------------

        if (powerUpTimer <= 0f) {

            if (
                world.scoreSystem.distanceMeters >=
                Constants.SPEED_BOOST_UNLOCK_METERS
            ) {

                val powerUp = world.acquirePowerUp()

                if (powerUp != null) {

                    powerUp.init(
                        com.voxcom.rollerrush.entities.PowerUpType.SPEED,
                        right + Constants.SPAWN_MARGIN + 80f,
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

        val spawnX = right + Constants.SPAWN_MARGIN

        // Container event: preserve the timer and retry shortly.
        if (world.isContainerNear(spawnX, containerProtection)) {
            timer = retryDelay
            return
        }

        // Prevent a new obstacle from being placed too close to
        // another active obstacle.
        if (hasObstacleTooClose(world, spawnX)) {
            timer = retryDelay
            return
        }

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

        obstacle.init(type, spawnX)

        // Only advance the regular spawn timer after successfully
        // placing an obstacle.
        timer = world.difficulty.nextSpawnInterval(rng)

        // ---------------------------------------------------------
        // COIN PATTERN
        // ---------------------------------------------------------

        when (type) {

            ObstacleType.GROUND,
            ObstacleType.TALL,
            ObstacleType.SHOPPING_CART -> {

                if (rng.nextFloat() < 0.65f) {
                    spawnCoinArc(world, obstacle)
                } else {
                    spawnCoinLine(
                        world,
                        obstacle.x + obstacle.width * 0.5f
                    )
                }
            }

            ObstacleType.MOVING -> {

                spawnCoinLine(
                    world,
                    obstacle.x + obstacle.width * 0.5f
                )
            }

            ObstacleType.OVERHEAD,
            ObstacleType.BARRICADE -> {

                spawnCoinLine(
                    world,
                    obstacle.x + obstacle.width * 0.5f
                )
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

                // Distance between the prospective obstacle and
                // the closest active obstacle.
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
    // COIN PATTERN SAFETY
    // -------------------------------------------------------------

    private fun coinPatternIsClear(
        world: GameWorld,
        centerX: Float
    ): Boolean {

        // Prevent pattern overlap with other active coin patterns.
        val overlap = world.coins.any { coin ->

            coin.active &&
                    kotlin.math.abs(coin.centerX - centerX) <
                    coinPatternProtection
        }

        // Coins shouldn't be created inside a container stunt zone.
        val containerNear =
            world.isContainerNear(centerX, containerProtection)

        return !overlap && !containerNear
    }

    private fun spawnCoinArc(
        world: GameWorld,
        obstacle: Obstacle
    ) {

        val count = 5
        val spacing = 22f

        val centerX =
            obstacle.x + obstacle.width / 2f

        if (!coinPatternIsClear(world, centerX)) return

        val peak = min(
            obstacle.height + 70f,
            130f
        )

        val base = 28f

        for (i in 0 until count) {

            val coin = world.acquireCoin() ?: return

            val fraction =
                i / (count - 1).toFloat()

            val height =
                base +
                        (peak - base) *
                        sin(fraction * PI.toFloat())

            coin.init(
                centerX + (i - count / 2) * spacing,
                Constants.GROUND_Y - height,
                i * 0.5f
            )
        }
    }

    private fun spawnCoinLine(
        world: GameWorld,
        centerX: Float
    ) {

        val count = 5

        if (!coinPatternIsClear(world, centerX)) return

        for (i in 0 until count) {

            val coin = world.acquireCoin() ?: return

            coin.init(
                centerX + (i - count / 2) * 24f,
                Constants.GROUND_Y - 26f,
                i * 0.5f
            )
        }
    }
}
