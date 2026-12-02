package com.voxcom.rollerrush.game

import com.voxcom.rollerrush.data.SkateStats
import com.voxcom.rollerrush.entities.Coin
import com.voxcom.rollerrush.entities.Obstacle
import com.voxcom.rollerrush.entities.PowerUp
import com.voxcom.rollerrush.player.Player
import com.voxcom.rollerrush.player.PlayerAnimator
import com.voxcom.rollerrush.player.PlayerController
import com.voxcom.rollerrush.player.PlayerSprites
import com.voxcom.rollerrush.systems.CoinSystem
import com.voxcom.rollerrush.systems.CollisionSystem
import com.voxcom.rollerrush.systems.DifficultySystem
import com.voxcom.rollerrush.systems.ScoreSystem
import com.voxcom.rollerrush.systems.SpawnSystem
import com.voxcom.rollerrush.utils.Constants
import com.voxcom.rollerrush.audio.CoinSoundManager
import com.voxcom.rollerrush.entities.RushRuby
import com.voxcom.rollerrush.entities.MysteryBubble
import com.voxcom.rollerrush.systems.PigeonSystem
import com.voxcom.rollerrush.entities.ContainerPlatform
import com.voxcom.rollerrush.systems.ContainerSystem
import com.voxcom.rollerrush.player.ContainerStuntController

/**
 * Owns ALL simulation state and runs one update step.
 * No Android drawing code in here.
 *
 * GameView/GameLoop call update(dt);
 * GameRenderer only reads the state.
 *
 * Methods that change [state] are @Synchronized and
 * GameView also locks on the world around update()/render(),
 * so UI-thread requests (pause, restart) never race the loop thread.
 */
class GameWorld(
    val camera: Camera,
    sprites: PlayerSprites,
    stats: SkateStats,
    coinSoundManager: CoinSoundManager,
    private val playBoosterSound: (String) -> Unit,
    private val onRushRubyCollected: () -> Unit,
    private val onObstacleHit: () -> Unit,
    private val gotBooster: () -> Unit,
    private val equippedSkateId: () -> String,
    private val onBoosterActivated: () -> Unit,
    private val onMysteryBubbleCollected: () -> Unit
) {

    @Volatile
    var state = GameState.MENU
        private set

    val player = Player(sprites)

    val controller =
        PlayerController(
            player,
            stats
        )

    val animator =
        PlayerAnimator(player)

    val difficulty =
        DifficultySystem()

    val scoreSystem =
        ScoreSystem()

    val coinSystem = CoinSystem(coinSoundManager)

    private val spawner = SpawnSystem()
    val pigeonSystem = PigeonSystem()

    private val containerSystem = ContainerSystem()
    private val containerStunt = ContainerStuntController(player)
    private var lastSupportY = Constants.GROUND_Y

    private val speedMultiplier =
        stats.speedMultiplier

    // ------------------------------------------------------------
    // POOLS
    // ------------------------------------------------------------

    val obstacles: List<Obstacle> =
        List(Constants.MAX_OBSTACLES) {
            Obstacle()
        }

    val containerPlatforms: List<ContainerPlatform> =
        List(Constants.MAX_CONTAINER_PLATFORMS) {
            ContainerPlatform()
        }

    val coins: List<Coin> =
        List(Constants.MAX_COINS) {
            Coin()
        }

    val powerUps: List<PowerUp> =
        List(Constants.MAX_POWERUPS) {
            PowerUp()
        }

    val rushRuby = RushRuby()
    var runRubies: Int = 0
        private set

    val mysteryBubble = MysteryBubble()

    var mysteryRewardType: String = ""
        private set

    var mysteryRewardAmount: Int = 0
        private set

    val mysteryRewardCollected: Boolean
        get() = mysteryRewardType.isNotEmpty()

    private val mysteryRewards = listOf(
        "coins" to 30,
        "coins" to 100,
        "coins" to 200,
        "coins" to 20,
        "coins" to 150,
        "coins" to 50,
        "rubies" to 3,
        "rubies" to 5,
        "rubies" to 10
    )

    private fun collectMysteryBubble() {
        if (!mysteryBubble.active || mysteryRewardCollected) return

        mysteryBubble.active = false

        val reward = mysteryRewards.random()
        mysteryRewardType = reward.first
        mysteryRewardAmount = reward.second

        // Play the mystery sound exactly when the bubble is collected.
        onMysteryBubbleCollected()
    }

    fun acquireRushRuby(): RushRuby? {
        return if (!rushRuby.active) rushRuby else null
    }

    // ------------------------------------------------------------
    // WORLD MOVEMENT
    // ------------------------------------------------------------

    /** Current world scroll speed (units/s). */
    var worldSpeed = 0f
        private set

    /** Total scrolled distance in world units. */
    var scrollX = 0f
        private set

    // ------------------------------------------------------------
    // GAME OVER
    // ------------------------------------------------------------

    private var gameOverTimer = 0f

    private var gameOverEventPending = false
    private var reviveEventPending = false
    private var revivesUsedThisRun = 0
    private var invulnerabilityTimer = 0f

    private var reviveCinematicTimer = 0f
    private var reviveHasLanded = false
    private var reviveStrikeTriggered = false
    private var reviveAfterglowTimer = 0f
    private var reviveAfterglowElapsed = 0f
    private var reviveCameraReturnTimer = 0f

    val reviveCinematicActive: Boolean
        get() = state == GameState.REVIVING

    val reviveVisualActive: Boolean
        get() = reviveCinematicActive || reviveAfterglowTimer > 0f

    val reviveCinematicProgress: Float
        get() = (reviveCinematicTimer / REVIVE_CINEMATIC_DURATION)
            .coerceIn(0f, 1f)

    /** Continuous clock for the lightning / bubble visuals (no jump at hand-over). */
    val reviveVisualTime: Float
        get() = if (reviveCinematicActive) {
            reviveCinematicTimer
        } else {
            REVIVE_LANDING_TIME + reviveAfterglowElapsed
        }

    /** Bubble spin in degrees; the renderer rotates the bubble art with this. */
    val reviveBubbleSpin: Float
        get() = reviveVisualTime * 70f

    /**
     * Grows around the lifted skater, holds full size, then during the cooldown
     * stays full until the last moment and shrinks rapidly to nothing.
     */
    val reviveBubbleScale: Float
        get() = when {
            reviveCinematicActive && !reviveHasLanded -> {
                val p = ((reviveCinematicTimer - REVIVE_BUBBLE_GROW_START) /
                        REVIVE_BUBBLE_GROW_DURATION).coerceIn(0f, 1f)
                val eased = p * p * (3f - 2f * p)
                0.12f + 1.08f * eased
            }
            reviveAfterglowTimer in 0.0001f..REVIVE_BUBBLE_SHRINK_SECONDS -> {
                val q = 1f - reviveAfterglowTimer / REVIVE_BUBBLE_SHRINK_SECONDS
                1.20f * (1f - q) * (1f - q)
            }
            reviveAfterglowTimer > REVIVE_BUBBLE_SHRINK_SECONDS -> 1.20f
            reviveCinematicActive -> 1.20f
            else -> 0f
        }

    /** Fades in while growing, then fades out across the cooldown (2.75 s), then vanishes. */
    val reviveBubbleAlpha: Int
        get() = when {
            reviveCinematicActive && !reviveHasLanded -> {
                val p = ((reviveCinematicTimer - REVIVE_BUBBLE_GROW_START) /
                        0.24f).coerceIn(0f, 1f)
                (255f * p).toInt()
            }
            reviveAfterglowTimer > REVIVE_BUBBLE_SHRINK_SECONDS -> {
                val total = REVIVE_AFTERGLOW_SECONDS
                val f = ((total - reviveAfterglowTimer) /
                        (total - REVIVE_BUBBLE_SHRINK_SECONDS)).coerceIn(0f, 1f)
                (255f * (1f - 0.82f * f)).toInt()
            }
            reviveAfterglowTimer > 0f ->
                (46f * reviveAfterglowTimer / REVIVE_BUBBLE_SHRINK_SECONDS).toInt()
            else -> 0
        }

    val reviveLightningActive: Boolean
        get() = reviveCinematicActive &&
                !reviveHasLanded &&
                reviveCinematicTimer <= REVIVE_LANDING_TIME

    /** 0..1: the sky bolt travelling down to the skater (accelerating). */
    val reviveBoltReveal: Float
        get() {
            val p = (reviveCinematicTimer / REVIVE_STRIKE_TIME).coerceIn(0f, 1f)
            return p * p
        }

    /** Sky bolt strength: full at impact, a steady "pulling" beam while lifted, cut at release. */
    val reviveBoltIntensity: Float
        get() {
            if (!reviveCinematicActive || reviveHasLanded) return 0f
            val t = reviveCinematicTimer
            val settle = REVIVE_LIFT_START + 0.10f
            return when {
                t < settle -> 1f
                t < REVIVE_DROP_START ->
                    1f - 0.55f * ((t - settle) / 0.35f).coerceIn(0f, 1f)
                else -> 0f
            }
        }

    /** 1 -> 0 over 0.3 s right after the bolt hits the skater. */
    val reviveImpactFlash: Float
        get() {
            if (!reviveCinematicActive) return 0f
            val p = (reviveCinematicTimer - REVIVE_STRIKE_TIME) / 0.30f
            return if (p < 0f || p > 1f) 0f else 1f - p
        }

    /** Electric shock strokes (body <-> ground) run from lift-off until the drop ends. */
    val reviveShockActive: Boolean
        get() = reviveCinematicActive &&
                !reviveHasLanded &&
                reviveCinematicTimer >= REVIVE_LIFT_START

    val revivePending: Boolean
        get() = state == GameState.REVIVE_PENDING

    /** 1, 3, 7, 15, 31, 63... */
    val reviveCost: Int
        get() {
            var cost = 1L
            repeat(revivesUsedThisRun) {
                cost = (cost * 2L + 1L).coerceAtMost(Int.MAX_VALUE.toLong())
            }
            return cost.toInt()
        }
    private var slowMotionTimer =
        0f

    private var timeScale =
        1f

    private var eventFired =
        false

    // ------------------------------------------------------------
    // CLOSE CALL REWARD
    // ------------------------------------------------------------

    var closeCallPopupTimer = 0f
        private set

    var closeCallPopupActive = false
        private set

    var closeCallReward = 25
        private set

    private val closeCallPopupDuration = 1.35f

    // ------------------------------------------------------------
    // SPEED BOOST
    // ------------------------------------------------------------

    private var speedBoostReady = false

    private var speedBoostTimer = 0f

    private var introTimer = 0f


    // True when the intro was interrupted by pause(); resume() returns to INTRO.
    private var pausedFromIntro =
        false

    // One-shot: set at the intro touchdown, consumed by the renderer (dust).
    private var introImpactPending =
        false

    /** Returns true exactly once per intro landing. */
    @Synchronized
    fun consumeIntroImpact(): Boolean {
        val v = introImpactPending
        introImpactPending = false
        return v
    }

    // ------------------------------------------------------------
    // STATE CONTROL
    // ------------------------------------------------------------

    @Synchronized
    fun start() {

        // --------------------------------------------------------
        // RESET EVERYTHING
        // --------------------------------------------------------

        camera.resetEffects()

        player.reset()
        controller.reset()
        animator.reset()

        reviveCinematicTimer = 0f
        reviveHasLanded = false
        reviveStrikeTriggered = false
        reviveAfterglowTimer = 0f
        reviveAfterglowElapsed = 0f
        reviveCameraReturnTimer = 0f

        difficulty.reset()
        scoreSystem.reset()
        coinSystem.reset()
        spawner.reset()

        containerSystem.reset()
        containerStunt.reset()

        for (platform in containerPlatforms) {
            platform.active = false
        }

        mysteryBubble.active = false
        mysteryRewardType = ""
        mysteryRewardAmount = 0

        for (i in 0 until obstacles.size) {
            obstacles[i].active = false
            obstacles[i].collisionEnabled = true
        }

        for (i in 0 until coins.size) {
            coins[i].active = false
        }

        for (i in 0 until powerUps.size) {
            powerUps[i].active = false
        }
        rushRuby.active = false
        runRubies = 0

        // Player stays at PLAYER_X during the intro, so the background is
        // staged INTRO_START_X - PLAYER_X units further along.
        scrollX = Constants.INTRO_START_X - Constants.PLAYER_X
        // Create the first pigeon flock before the intro begins.
        pigeonSystem.reset(scrollX)

        worldSpeed =
            Constants.BASE_SPEED *
                    speedMultiplier

        gameOverTimer = 0f
        gameOverEventPending = false

        reviveEventPending = false
        revivesUsedThisRun = 0
        invulnerabilityTimer = 0f

        slowMotionTimer = 0f
        timeScale = 1f

        eventFired = false



        speedBoostReady = false
        speedBoostTimer = 0f

        camera.setSpeedBoost(false)

        // --------------------------------------------------------
        // START INTRO
        // --------------------------------------------------------

        introTimer = 0f
        pausedFromIntro = false
        introImpactPending = false

        player.x =
            Constants.PLAYER_X

        player.bottomY =
            Constants.INTRO_START_Y

        player.grounded = false
        player.crashed = false
        player.vy = 0f
        player.setIntroRotation(Constants.INTRO_START_ROTATION)

        camera.setIntroBlend(Constants.INTRO_CAMERA_START_BLEND)

        // Pose the skater at t=0 now, so no stale (e.g. crashed) pose is
        // drawn for a frame before the first intro update.
        animator.updateIntro(0f, 0f)

        state = GameState.INTRO

        closeCallPopupActive = false
        closeCallPopupTimer = 0f
    }

    @Synchronized
    fun pause() {

        if (state == GameState.PLAYING) {
            pausedFromIntro = false
            state = GameState.PAUSED
        } else if (state == GameState.INTRO) {
            // Freeze the intro; introTimer only advances in updateIntro().
            pausedFromIntro = true
            state = GameState.PAUSED
        }
    }

    @Synchronized
    fun resume() {

        if (state == GameState.PAUSED) {
            state =
                if (pausedFromIntro) GameState.INTRO else GameState.PLAYING
            pausedFromIntro = false
        }
    }

    // ------------------------------------------------------------
    // INPUT
    // ------------------------------------------------------------


    @Synchronized
    fun requestJump() {
        if (state != GameState.PLAYING) return

        controller.requestJump()
    }

    fun requestSlide() {
        if (state != GameState.INTRO) controller.requestSlide()
    }

    /** Double-tap activates a collected speed boost. */
    fun requestSpeedBoost() {
        if (
            state == GameState.PLAYING &&
            speedBoostReady &&
            speedBoostTimer <= 0f
        ) {
            speedBoostReady = false
            speedBoostTimer = Constants.SPEED_BOOST_DURATION

            playBoosterSound(equippedSkateId())

            camera.setSpeedBoost(true)
            onBoosterActivated()
        }
    }

    val speedBoostAvailable: Boolean
        get() = speedBoostReady

    val speedBoostActive: Boolean
        get() = speedBoostTimer > 0f

    // ------------------------------------------------------------
    // GAME OVER EVENT
    // ------------------------------------------------------------

    /** Returns true exactly once after the crash animation has finished. */
    @Synchronized
    fun consumeGameOverEvent(): Boolean {

        val v =
            gameOverEventPending

        gameOverEventPending =
            false

        return v
    }

    /** One-shot notification consumed by GameView after the crash cinematic. */
    @Synchronized
    fun consumeReviveEvent(): Boolean {
        val pending = reviveEventPending
        reviveEventPending = false
        return pending
    }

    /**
     * Restore only the player and temporary gameplay effects.
     * Run score, distance, run coins, collected Rubies and mystery reward
     * are deliberately left untouched.
     */
    @Synchronized
    fun revive(spendRubies: (Int) -> Boolean): Boolean {

        if (state != GameState.REVIVE_PENDING) return false

        if (!spendRubies(reviveCost)) return false

        // Restore the existing player rig; no duplicate/clone character is created.
        // Keep the current skeletal pose and blend it into the suspended revive pose.
        controller.reset()
        animator.prepareRevive()
        player.x = Constants.PLAYER_X
        player.bottomY = Constants.GROUND_Y
        player.vy = 0f
        player.grounded = false
        player.crashed = false
        player.crashVx = 0f
        player.stopSlide()
        player.setIntroRotation(0f)
        player.updateHitboxes()

        // Existing obstacles must not immediately hit the revived player.
        for (obstacle in obstacles) {
            if (obstacle.active) {
                obstacle.collisionEnabled = false
            }
        }

        containerStunt.reset()

        lastSupportY = Constants.GROUND_Y

        camera.resetEffects()
        camera.setSpeedBoost(false)

        speedBoostReady = false
        speedBoostTimer = 0f

        slowMotionTimer = 0f
        timeScale = 1f

        gameOverTimer = 0f
        gameOverEventPending = false
        reviveEventPending = false
        eventFired = false

        reviveCinematicTimer = 0f
        reviveHasLanded = false
        reviveStrikeTriggered = false
        reviveAfterglowTimer = 0f
        reviveAfterglowElapsed = 0f
        reviveCameraReturnTimer = 0f

        // Protection starts at the landing, not when the revive button is tapped.
        invulnerabilityTimer = 0f

        camera.setReviveFocusBlend(0f)

        revivesUsedThisRun++

        // Keep this same player rig; the revive animation takes ownership now.
        state = GameState.REVIVING

        return true
    }

    /** Decline the offer and immediately send the run through the normal GameOver event. */
    @Synchronized
    fun declineRevive(): Boolean {
        if (state != GameState.REVIVE_PENDING) return false

        reviveEventPending = false
        state = GameState.GAME_OVER
        gameOverEventPending = true
        return true
    }

    private fun updateReviving(dt: Float) {
        reviveCinematicTimer += dt
        val t = reviveCinematicTimer
        val zoomRange = REVIVE_ZOOM_MAX - 1f

        if (!reviveHasLanded) {
            // Ease the player into the horizontal centre of the frame.
            val cameraIn = (t / REVIVE_CAMERA_IN_DURATION).coerceIn(0f, 1f)
            camera.setReviveFocusBlend(cameraIn * cameraIn * (3f - 2f * cameraIn))

            // Progressive push-in: starts as the skater nears the top, peaks just before the drop.
            val zp = ((t - REVIVE_ZOOM_START) /
                    (REVIVE_ZOOM_FULL - REVIVE_ZOOM_START)).coerceIn(0f, 1f)
            camera.setReviveZoom(1f + zoomRange * (zp * zp * (3f - 2f * zp)))
        } else {
            // Return to ordinary gameplay framing after the landing.
            reviveCameraReturnTimer =
                (reviveCameraReturnTimer - dt).coerceAtLeast(0f)
            val cameraOut = reviveCameraReturnTimer / REVIVE_CAMERA_RETURN_SECONDS
            val eased = cameraOut * cameraOut * (3f - 2f * cameraOut)
            camera.setReviveFocusBlend(eased)
            camera.setReviveZoom(1f + zoomRange * eased)

            // Protection and bubble fade are measured from touchdown.
            invulnerabilityTimer =
                (invulnerabilityTimer - dt).coerceAtLeast(0f)
            reviveAfterglowTimer =
                (reviveAfterglowTimer - dt).coerceAtLeast(0f)
            reviveAfterglowElapsed += dt

            // Keep the intro pose visible throughout the landing beat.
            animator.updateRevivePose(1f)
        }

        if (!reviveStrikeTriggered && t >= REVIVE_STRIKE_TIME) {
            camera.triggerReviveStrike()
            reviveStrikeTriggered = true
        }

        camera.update(dt)

        if (!reviveHasLanded) {
            // Pulled up by the chest, hang, then a sudden free fall.
            // Y coordinates grow downward in this world.
            var fallBlend = 0f
            val lift = when {
                t < REVIVE_LIFT_START -> 0f

                t < REVIVE_LIFT_APEX -> {
                    val p = ((t - REVIVE_LIFT_START) /
                            (REVIVE_LIFT_APEX - REVIVE_LIFT_START))
                        .coerceIn(0f, 1f)
                    val eased = p * p * (3f - 2f * p)
                    REVIVE_MAX_LIFT * eased
                }

                t < REVIVE_DROP_START -> {
                    val hp = ((t - REVIVE_LIFT_APEX) /
                            (REVIVE_DROP_START - REVIVE_LIFT_APEX)).coerceIn(0f, 1f)
                    REVIVE_MAX_LIFT + kotlin.math.sin(hp * 9f) * 3f * (1f - hp)
                }

                t < REVIVE_LANDING_TIME -> {
                    // Gravity-style drop: accelerates all the way to the ground.
                    val p = ((t - REVIVE_DROP_START) /
                            (REVIVE_LANDING_TIME - REVIVE_DROP_START))
                        .coerceIn(0f, 1f)
                    fallBlend = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    REVIVE_MAX_LIFT * (1f - p * p)
                }

                else -> 0f
            }

            player.x = Constants.PLAYER_X
            player.bottomY = Constants.GROUND_Y - lift
            camera.setReviveVerticalOffset(-lift * 0.80f)
            player.vy = 0f
            player.grounded = false
            player.crashed = false
            player.crashVx = 0f
            player.stopSlide()
            player.setIntroRotation(0f)

            animator.updateReviveHanging(t, fallBlend)

            if (t >= REVIVE_LANDING_TIME) {
                // Touch down in the exact intro pose used at the start of a run.
                reviveHasLanded = true
                player.bottomY = Constants.GROUND_Y
                player.vy = 0f
                player.grounded = true
                player.crashed = false
                player.crashVx = 0f
                player.updateHitboxes()
                camera.setReviveVerticalOffset(0f)

                animator.updateRevivePose(1f)

                // Protection (2.75 s) and bubble fade start at touchdown.
                invulnerabilityTimer = REVIVE_INVULNERABILITY_SECONDS
                reviveAfterglowTimer = REVIVE_AFTERGLOW_SECONDS
                reviveAfterglowElapsed = 0f
                reviveCameraReturnTimer = REVIVE_CAMERA_RETURN_SECONDS

                camera.setReviveFocusBlend(1f)
                camera.setReviveZoom(REVIVE_ZOOM_MAX)
                camera.triggerLanding(0.95f)
            }
        }

        player.updateHitboxes()

        if (t >= REVIVE_CINEMATIC_DURATION) {
            state = GameState.PLAYING
            // Afterglow timers remain active; updatePlaying() continues them.
        }
    }

    // ------------------------------------------------------------
    // POOLS
    // ------------------------------------------------------------

    fun acquireObstacle(): Obstacle? {

        for (i in 0 until obstacles.size) {

            if (!obstacles[i].active) {
                return obstacles[i]
            }
        }

        return null
    }
    fun acquireCoin(): Coin? {

        for (i in 0 until coins.size) {

            if (!coins[i].active) {
                return coins[i]
            }
        }

        return null
    }

    fun acquirePowerUp(): PowerUp? {

        for (i in 0 until powerUps.size) {

            if (!powerUps[i].active) {
                return powerUps[i]
            }
        }

        return null
    }

    fun acquireContainerPlatform(): ContainerPlatform? {
        return containerPlatforms.firstOrNull { !it.active }
    }

    fun isContainerNear(x: Float, margin: Float): Boolean {
        return containerSystem.isContainerNear(x, margin)
    }


    // ------------------------------------------------------------
    // UPDATE
    // ------------------------------------------------------------

    /** One simulation step. */
    @Synchronized
    fun update(dt: Float) {

        when (state) {

            GameState.INTRO ->
                updateIntro(dt)

            GameState.PLAYING ->
                updatePlaying(dt)

            GameState.GAME_OVER ->
                updateGameOver(dt)

            GameState.REVIVE_PENDING ->
                updateRevivePending(dt)

            GameState.REVIVING ->
                updateReviving(dt)

            else ->
                Unit
        }
    }

    //------------------------------------------------------------
    // INTRO UPDATE
    //------------------------------------------------------------

    private fun updateIntro(dt: Float) {

        val prevTimer = introTimer
        introTimer += dt

        // Touchdown event: light shake + dust, exactly once.
        if (
            prevTimer < Constants.INTRO_IMPACT_TIME &&
            introTimer >= Constants.INTRO_IMPACT_TIME
        ) {
            camera.triggerLanding(Constants.INTRO_LANDING_SHAKE)
            introImpactPending = true
        }

        camera.setIntroBlend(introCameraBlend(introTimer))
        camera.update(dt)

        animator.updateIntro(
            introTimer,
            dt
        )

        // World is still until the first push, then eases out to the normal
        // gameplay speed (zero acceleration at the hand-off).
        val pushRaw = ((introTimer - Constants.INTRO_SKATE_START) / (Constants.INTRO_DURATION - Constants.INTRO_SKATE_START)).coerceIn(0f, 1f)

        val inv = 1f - pushRaw
        val speedBlend = 1f - inv * inv

        worldSpeed = Constants.BASE_SPEED * speedMultiplier * speedBlend
        scrollX += worldSpeed * dt

        // Keep the intro pigeons moving with the scrolling building.
        pigeonSystem.update(
            dt = dt,
            worldSpeed = worldSpeed,
            playerX = player.x,
            visibleLeft = camera.visibleLeft,
            visibleRight = camera.visibleRight
        )

        player.updateHitboxes()

        // -------------------------------------------------------------
        // Hand-off (runs once: state leaves INTRO immediately)
        // -------------------------------------------------------------
        if (introTimer >= Constants.INTRO_DURATION) {
            player.x = Constants.PLAYER_X
            player.bottomY = Constants.GROUND_Y
            player.grounded = true
            player.crashed = false
            player.vy = 0f
            player.setIntroRotation(0f)

            // The animator is NOT reset: its skating cycle continues.
            camera.setIntroBlend(0f)
            state = GameState.PLAYING
        }
    }

    /** Push in toward the landing, hold through impact, then ease back to normal. */
    /** Tight push-in during the drop, slow push through the hero beat, long pull-out. */
    private fun introCameraBlend(t: Float): Float {
        return when {
            t < Constants.INTRO_IMPACT_TIME -> {
                val x = (t / Constants.INTRO_IMPACT_TIME).coerceIn(0f, 1f)
                val s = x * x * (3f - 2f * x)
                Constants.INTRO_CAMERA_START_BLEND +
                        (Constants.INTRO_CAMERA_IMPACT_BLEND -
                                Constants.INTRO_CAMERA_START_BLEND) * s
            }
            t < Constants.INTRO_CAMERA_RELEASE -> {
                // Slow push-in during the hero beat.
                val x = ((t - Constants.INTRO_IMPACT_TIME) /
                        (Constants.INTRO_CAMERA_RELEASE - Constants.INTRO_IMPACT_TIME))
                    .coerceIn(0f, 1f)
                val s = x * x * (3f - 2f * x)
                Constants.INTRO_CAMERA_IMPACT_BLEND +
                        (1f - Constants.INTRO_CAMERA_IMPACT_BLEND) * s
            }
            else -> {
                val x = ((t - Constants.INTRO_CAMERA_RELEASE) /
                        (Constants.INTRO_DURATION - Constants.INTRO_CAMERA_RELEASE))
                    .coerceIn(0f, 1f)
                1f - x * x * (3f - 2f * x)
            }
        }
    }

    // ------------------------------------------------------------
    // NORMAL GAMEPLAY
    // ------------------------------------------------------------

    private fun updatePlaying(
        dt: Float
    ) {

        // Camera return, bubble fade and invulnerability are real-time effects.
        if (reviveCameraReturnTimer > 0f) {
            reviveCameraReturnTimer =
                (reviveCameraReturnTimer - dt).coerceAtLeast(0f)
            val p = reviveCameraReturnTimer / REVIVE_CAMERA_RETURN_SECONDS
            val e = p * p * (3f - 2f * p)
            camera.setReviveFocusBlend(e)
            camera.setReviveZoom(1f + (REVIVE_ZOOM_MAX - 1f) * e)
        } else {
            camera.setReviveFocusBlend(0f)
            camera.setReviveZoom(1f)
        }

        camera.update(dt)

        if (invulnerabilityTimer > 0f) {
            invulnerabilityTimer =
                (invulnerabilityTimer - dt).coerceAtLeast(0f)
        }

        if (reviveAfterglowTimer > 0f) {
            reviveAfterglowTimer =
                (reviveAfterglowTimer - dt).coerceAtLeast(0f)
            reviveAfterglowElapsed += dt
        }

        // --------------------------------------------------------
        // SPEED BOOST
        // --------------------------------------------------------

        if (
            speedBoostTimer > 0f
        ) {

            speedBoostTimer =
                (
                        speedBoostTimer -
                                dt
                        )
                    .coerceAtLeast(0f)

            if (
                speedBoostTimer == 0f
            ) {

                camera.setSpeedBoost(false)
            }
        }

        // --------------------------------------------------------
// SPRINGBOARD CONTACT -> CONTAINER STUNT
// --------------------------------------------------------

        if (
            player.grounded &&
            !player.sliding &&
            !containerStunt.active
        ) {

            for (platform in containerPlatforms) {

                if (
                    CollisionSystem.playerTouchesSpringboard(
                        player,
                        platform
                    )
                ) {

                    if (platform.compressSpringboard()) {

                        if (
                            containerStunt.tryStart(
                                platform,
                                springboardAuthorized = true
                            )
                        ) {

                            camera.triggerJumpAnticipation()
                        }

                        break
                    }
                }
            }
        }

        // --------------------------------------------------------
        // HIT SLOW MOTION
        // --------------------------------------------------------

        if (
            slowMotionTimer > 0f
        ) {

            slowMotionTimer =
                (
                        slowMotionTimer -
                                dt
                        )
                    .coerceAtLeast(0f)

            timeScale =
                0.28f +
                        0.72f *
                        (
                                1f -
                                        slowMotionTimer /
                                        Constants.HIT_SLOW_MOTION_DURATION
                                )

        } else {

            timeScale =
                1f
        }

        val simDt =
            dt *
                    timeScale

        // --------------------------------------------------------
        // DIFFICULTY / WORLD SPEED
        // --------------------------------------------------------

        difficulty.update(
            simDt
        )

        val boostMultiplier =
            if (
                speedBoostTimer > 0f
            ) {
                Constants.SPEED_BOOST_MULTIPLIER
            } else {
                1f
            }

        worldSpeed =
            difficulty.speed *
                    speedMultiplier *
                    boostMultiplier

        scrollX +=
            worldSpeed *
                    simDt
        // Ambient roadside pigeon behaviour.
        pigeonSystem.update(
            dt = simDt,
            worldSpeed = worldSpeed,
            playerX = player.x,
            visibleLeft = camera.visibleLeft,
            visibleRight = camera.visibleRight
        )

        containerSystem.update(simDt, this)


        // --------------------------------------------------------
        // PLAYER
        // --------------------------------------------------------

        val wasGrounded = player.grounded
        val wasSliding = player.sliding
        val wasOnStreet = player.bottomY >= Constants.GROUND_Y - 1f

        // The stunt controller owns movement while a container stunt is active.
        // Otherwise, normal jump/slide physics run with container-roof support.
        val stuntWasActive = containerStunt.active

        if (stuntWasActive) {
            containerStunt.update(simDt)
        } else {
            controller.update(
                simDt,
                containerSystem.platformUnderPlayer(player.x)
            )
        }

        // Start the crouch animation before actual takeoff.
        if (controller.consumeJumpAnticipationStarted()) {
            animator.requestJumpAnticipation()
            camera.triggerJumpAnticipation()
        }

        // --------------------------------------------------------
        // CAMERA EVENTS
        // --------------------------------------------------------

        if (
            wasGrounded &&
            !player.grounded &&
            !player.sliding
        ) {
            // Camera effect happens only when the player actually takes off.
            camera.triggerJump()
        }

        if (
            !wasSliding &&
            player.sliding
        ) {

            camera.triggerSlide()
        }

        if (
            wasSliding &&
            !player.sliding
        ) {

            camera.endSlide()
        }

        if (
            player.hasLandedEvent()
        ) {

            camera.triggerLanding(
                1f
            )
        }

        // --------------------------------------------------------
        // PLAYER ANIMATION
        // --------------------------------------------------------

        animator.update(
            simDt,
            worldSpeed,
            speedBoostTimer > 0f
        )

        if (containerStunt.active) {
            containerStunt.applyPose()
        }

        // Jump camera follow: height above the surface the skater last stood on.
        if (player.grounded || containerStunt.active) {
            lastSupportY = player.bottomY
            camera.setAirHeight(0f)
        } else {
            camera.setAirHeight(lastSupportY - player.bottomY)
        }

        // Container stunt camera: goals every frame + one-shot punches (grab / landing).
        camera.setStuntTarget(containerStunt.cameraTarget)
        val stuntImpact = containerStunt.consumeCameraImpact()
        if (stuntImpact > 0f) camera.triggerStuntImpact(stuntImpact)

        player.updateHitboxes()

        // --------------------------------------------------------
        // SPAWN
        // --------------------------------------------------------

        spawner.update(
            simDt,
            this
        )

        // --------------------------------------------------------
        // OBSTACLES
        // --------------------------------------------------------

        for (
        i in 0 until obstacles.size
        ) {

            val o =
                obstacles[i]

            if (o.active) {

                o.update(
                    simDt,
                    worldSpeed
                )

                if (o.isOffScreenLeft(camera.visibleLeft)) {
                    o.active = false
                }
            }
        }

        // --------------------------------------------------------
        // COINS
        // --------------------------------------------------------

        for (
        i in 0 until coins.size
        ) {

            val c =
                coins[i]

            if (c.active) {

                c.update(
                    simDt,
                    worldSpeed
                )

                if (c.isOffScreenLeft(camera.visibleLeft)) {
                    c.active = false
                }
            }
        }

        // --------------------------------------------------------
        // POWER UPS
        // --------------------------------------------------------

        for (
        i in 0 until powerUps.size
        ) {

            val p =
                powerUps[i]

            if (p.active) {

                p.update(
                    simDt,
                    worldSpeed
                )

                if (p.isOffScreenLeft(camera.visibleLeft)) {
                    p.active = false
                }
            }
        }

        // --------------------------------------------------------
        // RUSH RUBY MOVEMENT AND PICKUP
        // --------------------------------------------------------

        if (rushRuby.active) {
            // Move the ruby toward the player with the scrolling world.
            rushRuby.update(simDt, worldSpeed)

            // Remove it after it passes the visible left edge.
            if (rushRuby.isOffScreenLeft(camera.visibleLeft)) {
                rushRuby.active = false
            } else if (
                CollisionSystem.playerTouchesCircle(
                    player,
                    rushRuby.centerX,
                    rushRuby.centerY,
                    Constants.COIN_PICKUP_RADIUS
                )
            ) {
                rushRuby.active = false
                runRubies++
                onRushRubyCollected()
            }
        }

        // --------------------------------------------------------
        // COIN PICKUPS
        // --------------------------------------------------------

        coinSystem.update(
            coins,
            player
        )

        // --------------------------------------------------------
        // POWER UP PICKUPS
        // --------------------------------------------------------

        for (
        i in 0 until powerUps.size
        ) {

            val p =
                powerUps[i]

            if (!p.active) {
                continue
            }
            if (
                p.type == com.voxcom.rollerrush.entities.PowerUpType.SPEED &&
                CollisionSystem.playerTouchesCircle(
                    player,
                    p.x + p.width * 0.5f,
                    p.y + p.height * 0.5f,
                    12f
                )
            ) {
                // Process pickup effects only once per booster.
                if (p.collect()) {
                    gotBooster()
                    speedBoostReady = true
                }
            }

        }
        // --------------------------------------------------------
        // RUSH RUBY PICKUP
        // --------------------------------------------------------

        if (
            rushRuby.active &&
            CollisionSystem.playerTouchesCircle(
                player,
                rushRuby.centerX,
                rushRuby.centerY,
                Constants.COIN_PICKUP_RADIUS
            )
        ) {
            rushRuby.active = false
            onRushRubyCollected()
        }

        // --------------------------------------------------------
        // SCORE
        // --------------------------------------------------------

        scoreSystem.update(
            simDt,
            worldSpeed,
            coinSystem.runCoins
        )

        // --------------------------------------------------------
        // OBSTACLE COLLISION
        // --------------------------------------------------------

        if (
            invulnerabilityTimer <= 0f &&
            (
                    CollisionSystem.playerHitsObstacle(player, obstacles) ||
                            CollisionSystem.playerHitsContainerSide(
                                player,
                                containerPlatforms
                            )
                    )
        ) {

            onObstacleHit()

            // Disable obstacle collisions without removing
            // their visual appearance from the crash scene.
            for (obstacle in obstacles) {
                if (obstacle.active) {
                    obstacle.collisionEnabled = false
                }
            }

            // Cancel booster effects.
            speedBoostTimer = 0f
            speedBoostReady = false
            camera.setSpeedBoost(false)

            // Cancel active container stunt without removing
            // containers from the crash scene.
            containerStunt.reset()

            // Trigger crash animation and cinematic effects.
            player.crash()
            camera.triggerCrash()

            slowMotionTimer = Constants.HIT_SLOW_MOTION_DURATION
            timeScale = Constants.HIT_SLOW_MOTION_SCALE

            state = GameState.GAME_OVER
            gameOverTimer = 0f
        }

        // --------------------------------------------------------
        // CLOSE CALL DETECTION
        // --------------------------------------------------------

        if (state == GameState.PLAYING) {
            checkCloseCalls()
        }

        updateCloseCallPopup(simDt)


        if (mysteryBubble.active) {
            mysteryBubble.update(simDt, worldSpeed)

            if (mysteryBubble.isOffScreenLeft(camera.visibleLeft)) {
                mysteryBubble.active = false
            } else if (
                CollisionSystem.playerTouchesCircle(
                    player,
                    mysteryBubble.centerX,
                    mysteryBubble.centerY,
                    Constants.COIN_PICKUP_RADIUS * 2f
                )
            ) {
                collectMysteryBubble()
            }
        }
    }

    // ------------------------------------------------------------
    // GAME OVER
    // ------------------------------------------------------------

    private fun updateGameOver(
        dt: Float
    ) {

        camera.update(dt)

        // --------------------------------------------------------
        // CRASH SLOW MOTION
        // --------------------------------------------------------

        val crashScale =
            if (
                slowMotionTimer > 0f
            ) {

                slowMotionTimer =
                    (
                            slowMotionTimer -
                                    dt
                            )
                        .coerceAtLeast(0f)

                Constants.HIT_SLOW_MOTION_SCALE

            } else {

                1f
            }

        controller.update(
            dt *
                    crashScale
        )

        // Let the crash animation finish at normal animation speed.
        animator.update(dt, 0f)

        player.updateHitboxes()

        // --------------------------------------------------------
        // GAME OVER TIMER
        // --------------------------------------------------------

        /*
         * Timer uses real time so the game-over screen is not
         * delayed by slow motion.
         */
        gameOverTimer +=
            dt

        if (gameOverTimer >= Constants.GAME_OVER_DELAY && !eventFired) {
            // The crash animation has completed. Offer the revive before
            // allowing the existing GameOver event to be consumed.
            state = GameState.REVIVE_PENDING
            reviveEventPending = true
            eventFired = true
        }
    }


    private fun updateRevivePending(dt: Float) {
        // Freeze distance, score, pickups, obstacles and all run progression
        // while the revive choice and rewarded-ad flow are visible.
        camera.update(dt)
        animator.update(dt, 0f)
        player.updateHitboxes()
    }

    private fun triggerCloseCall() {
        coinSystem.awardBonus(closeCallReward)

        closeCallPopupActive = true
        closeCallPopupTimer = closeCallPopupDuration
    }

    private fun updateCloseCallPopup(dt: Float) {
        if (!closeCallPopupActive) return

        closeCallPopupTimer -= dt

        if (closeCallPopupTimer <= 0f) {
            closeCallPopupTimer = 0f
            closeCallPopupActive = false
        }
    }

    private fun checkCloseCalls() {

        for (obstacle in obstacles) {

            if (!obstacle.active || obstacle.closeCallProcessed) continue

            // Only evaluate once the obstacle has passed the skater.
            if (obstacle.x + obstacle.width >= player.x) continue

            obstacle.markCloseCallProcessed()

            val playerLeft = minOf(
                player.bodyHitbox.left,
                player.feetHitbox.left
            )

            val playerRight = maxOf(
                player.bodyHitbox.right,
                player.feetHitbox.right
            )

            val playerTop = minOf(
                player.bodyHitbox.top,
                player.feetHitbox.top
            )

            val playerBottom = maxOf(
                player.bodyHitbox.bottom,
                player.feetHitbox.bottom
            )

            val obs = obstacle.hitbox

            val horizontalGap = when {
                obs.right < playerLeft -> playerLeft - obs.right
                obs.left > playerRight -> obs.left - playerRight
                else -> 0f
            }

            val verticalGap = when {
                obs.bottom < playerTop -> playerTop - obs.bottom
                obs.top > playerBottom -> obs.top - playerBottom
                else -> 0f
            }

            val closeEnough =
                (horizontalGap in 1f..38f && verticalGap == 0f) ||
                        (verticalGap in 1f..42f && horizontalGap == 0f)

            if (closeEnough && !player.crashed) {
                triggerCloseCall()
            }
        }
    }

    // ------------------------------------------------------------
    // PUBLIC GAME DATA
    // ------------------------------------------------------------

    val runCoins: Int
        get() = coinSystem.runCoins

    val score: Int
        get() = scoreSystem.score

    val distanceMeters: Int
        get() = scoreSystem.distanceMeters

    private companion object {
        // --- Revive timeline (seconds from the moment Revive is tapped) ---
        const val REVIVE_STRIKE_TIME = 0.30f      // red bolt reaches the skater
        const val REVIVE_LIFT_START = 0.50f       // pulled up by the chest
        const val REVIVE_LIFT_APEX = 1.55f        // reaches the top
        const val REVIVE_DROP_START = 2.40f       // beam cut -> free fall
        const val REVIVE_LANDING_TIME = 2.82f     // touches ground in intro pose
        const val REVIVE_CINEMATIC_DURATION = 3.20f // then skating resumes

        const val REVIVE_MAX_LIFT = 160f
        const val REVIVE_BUBBLE_GROW_START = 0.62f
        const val REVIVE_BUBBLE_GROW_DURATION = 0.95f

        // Progressive camera push-in while hanging at the top.
        const val REVIVE_ZOOM_START = 1.15f
        const val REVIVE_ZOOM_FULL = 2.30f
        const val REVIVE_ZOOM_MAX = 1.55f

        const val REVIVE_CAMERA_IN_DURATION = 0.34f
        const val REVIVE_CAMERA_RETURN_SECONDS = 0.72f

        // Cooldown after landing: invulnerable + bubble fading for exactly 2.75 s,
        // the last 0.28 s of which the bubble shrinks rapidly to nothing.
        const val REVIVE_INVULNERABILITY_SECONDS = 2.75f
        const val REVIVE_AFTERGLOW_SECONDS = 2.75f
        const val REVIVE_BUBBLE_SHRINK_SECONDS = 0.28f
    }
}