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

    val reviveSpirit = Player(sprites)

    val reviveSpiritAnimator =
        PlayerAnimator(reviveSpirit)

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

    private var reviveMerged = false

    val reviveCinematicActive: Boolean
        get() = state == GameState.REVIVING

    val reviveCinematicProgress: Float
        get() = (
                reviveCinematicTimer / REVIVE_CINEMATIC_DURATION
                ).coerceIn(0f, 1f)

    val reviveSpiritAlpha: Int
        get() {
            val fadeIn = (
                    (reviveCinematicTimer - 0.18f) / 0.18f
                    ).coerceIn(0f, 1f)

            val fadeOut = 1f - (
                    (reviveCinematicTimer - 1.62f) / 0.40f
                    ).coerceIn(0f, 1f)

            return (220f * minOf(fadeIn, fadeOut)).toInt()
        }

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

        // The auxiliary spirit rig is only used during a revive cinematic.
        reviveSpirit.reset()
        reviveSpiritAnimator.reset()
        reviveCinematicTimer = 0f
        reviveMerged = false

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

        // Preserve the crashed body.
        // Create a second visual character for the spirit.

        reviveSpirit.reset()

        reviveSpirit.x = player.x
        reviveSpirit.bottomY = player.bottomY
        reviveSpirit.grounded = true
        reviveSpirit.crashed = false

        reviveSpiritAnimator.reset()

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
        reviveMerged = false

        invulnerabilityTimer = REVIVE_INVULNERABILITY_SECONDS

        revivesUsedThisRun++

        // Do NOT reset the crashed player yet.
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

        camera.update(dt)

        val t = reviveCinematicTimer

        // Spirit rises from the body.
        val lift = when {

            t < 0.25f -> 0f

            t < 1.05f -> {
                val p = ((t - 0.25f) / 0.8f).coerceIn(0f, 1f)
                val eased = p * p * (3f - 2f * p)

                110f * eased
            }

            t < 1.42f -> 110f

            t < 1.95f -> {
                val p = ((t - 1.42f) / 0.53f).coerceIn(0f, 1f)
                val eased = p * p * (3f - 2f * p)

                110f * (1f - eased)
            }

            else -> 0f
        }

        reviveSpirit.x = player.x
        reviveSpirit.bottomY = player.bottomY - lift
        reviveSpirit.grounded = true

        val poseProgress = (
                (t - 0.20f) / 1.55f
                ).coerceIn(0f, 1f)

        reviveSpiritAnimator.updateRevivePose(poseProgress)

        // Spirit returns to the original body.
        if (t >= 1.95f && !reviveMerged) {

            reviveMerged = true

            player.reset()
            controller.reset()
            animator.reset()

            player.x = Constants.PLAYER_X
            player.bottomY = Constants.GROUND_Y
            player.vy = 0f
            player.grounded = true
            player.crashed = false
            player.crashVx = 0f

            player.stopSlide()
            player.setIntroRotation(0f)
            player.updateHitboxes()

            // Hold the existing heroic pose.
            animator.updateRevivePose(1f)

            camera.triggerLanding(0.85f)
        }

        // Only now does actual gameplay resume.
        if (t >= REVIVE_CINEMATIC_DURATION) {

            state = GameState.PLAYING

            reviveCinematicTimer = 0f
            reviveMerged = false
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

        // Camera effects run in real time.
        camera.update(dt)

        if (invulnerabilityTimer > 0f) {
            invulnerabilityTimer =
                (invulnerabilityTimer - dt).coerceAtLeast(0f)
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
        const val REVIVE_INVULNERABILITY_SECONDS = 2.5f
        const val REVIVE_CINEMATIC_DURATION = 2.65f
    }
}
