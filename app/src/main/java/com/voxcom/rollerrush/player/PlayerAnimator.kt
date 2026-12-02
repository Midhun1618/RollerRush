package com.voxcom.rollerrush.player

import com.voxcom.rollerrush.animation.AnimationState
import com.voxcom.rollerrush.animation.Pose
import com.voxcom.rollerrush.animation.SkatingAnimation
import com.voxcom.rollerrush.utils.Constants
import kotlin.math.max
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class PlayerAnimator(private val player: Player) {

    var state = AnimationState.SKATING
        private set

    private val skating = SkatingAnimation()

    private val skatePose = Pose()
    private val airPose = Pose()
    private val crashPose = Pose()
    private val slidePose = Pose()
    private val boostPose = Pose()
    private val tuckPose = Pose()
    private val reachPose = Pose()
    private val landPose = Pose()
    private val heroPose = Pose()
    private val reviveHangPose = Pose()

    // Jump key poses: takeoff stretch -> apex tuck -> landing reach.
    private val airRisePose = Pose()
    private val airApexPose = Pose()
    private val airFallPose = Pose()
    private var airTime = 0f

    private val jumpAnticipationPose = Pose()
    private val out = Pose()

    private var airBlend = 0f
    private var landDip = 0f
    private var crashTime = 0f

    // Powerhouse booster animation
    private var boostTime = 0f
    private var boostBlend = 0f

    private var jumpAnticipationTime = -1f

    init {
        // Intro key poses (built once, never reallocated). Skate angles are given as
        // ABSOLUTE angles (0 = wheels flat) and converted to the rig's relative angle.
        setBody(tuckPose, 38f, -18f, 0f, -2f)
        setLegs(tuckPose, -75f, 105f, 10f, -62f, 98f, 5f)
        setArms(tuckPose, -60f, -75f, -72f, -60f)

        setBody(reachPose, 14f, -8f, -1f, -4f)
        setLegs(reachPose, -26f, 38f, 6f, -6f, 26f, 0f)
        setArms(reachPose, 40f, -12f, -85f, -10f)

        // IMPACT: deep lunge, front (near) leg folded, rear (far) leg driven back,
        // both wheels flat on the ground (foot drops match), arms thrown out.
        setBody(landPose, 74f, -30f, 2f, 6f)
        setLegs(landPose, 62f, 3f, 0f, -80f, 125f, 0f)
        setArms(landPose, 55f, -30f, -85f, -30f)

        // HERO BEAT: slightly higher, head up, fist forward, other arm swept back.
        setBody(heroPose, 72f, -52f, 3f, 2f)
        setLegs(heroPose, 57f, 2f, 0f, -70f, 115f, 0f)
        setArms(heroPose, 72f, -20f, -102f, -25f)

        // JUMP: TAKEOFF STRETCH. Body extends, toes point, both arms drive up.
        setBody(airRisePose, 2f, -1f, 0f, -4f)
        setLegs(airRisePose, -26f, 28f, 28f, 14f, 22f, 42f)
        setArms(airRisePose, -118f, -22f, -138f, -26f)

        // JUMP: APEX TUCK. Knees pulled up (body lifted so the tuck reads), arms float out.
        setBody(airApexPose, 15f, -9f, 1f, -11f)
        setLegs(airApexPose, -82f, 102f, 4f, -54f, 96f, 14f)
        setArms(airApexPose, -52f, -28f, -98f, -34f)

        // JUMP: LANDING REACH. Legs unfold toward the ground, arms wide for balance.
        setBody(airFallPose, 9f, -7f, 0f, -4f)
        setLegs(airFallPose, -32f, 44f, 4f, -10f, 36f, 8f)
        setArms(airFallPose, 24f, -26f, -88f, -38f)
    }

    fun reset() {
        skating.reset()

        airBlend = 0f
        airTime = 0f
        landDip = 0f
        crashTime = 0f

        boostTime = 0f
        boostBlend = 0f

        jumpAnticipationTime = -1f

        player.setIntroRotation(0f)

        state = AnimationState.SKATING
    }

    fun requestJumpAnticipation() {
        jumpAnticipationTime = 0f
        airBlend = 0f
    }

    /**
     * Intro entrance. [time] = seconds since the run started. Phases (see Constants):
     * drop + half flip (tuck -> reach), impact squash, recovery, then push strokes that
     * blend into the live SKATING cycle. No allocation; all poses are preallocated.
     */
    fun updateIntro(
        time: Float,
        dt: Float
    ) {
        val t = time.coerceIn(0f, Constants.INTRO_DURATION)

        player.x = Constants.PLAYER_X
        player.crashed = false

        if (t < Constants.INTRO_IMPACT_TIME) {
            // ---------------- DROP + FLIP ----------------
            val fallT = t - Constants.INTRO_REVEAL
            val u = (fallT / Constants.INTRO_FALL_DURATION).coerceIn(0f, 1f)

            // Gravity-like ease-in, softened so the skater doesn't slam in.
            val e = u * u * 0.75f + u * 0.25f
            player.bottomY = lerp(Constants.INTRO_START_Y, Constants.GROUND_Y, e)
            player.grounded = false

            // Half flip: smooth in/out to upright by 85% of the rotation window,
            // then a small forward overshoot that settles to 0 at the end.
            val rx = (
                    (t - Constants.INTRO_ROTATION_START) /
                            Constants.INTRO_ROTATION_DURATION
                    ).coerceIn(0f, 1f)
            player.setIntroRotation(
                lerp(
                    Constants.INTRO_START_ROTATION,
                    Constants.INTRO_LANDING_ROTATION,
                    smooth(rx / 0.85f)
                ) + 7f * kotlin.math.sin(Math.PI.toFloat() * rx)
            )

            // Legs lead, torso follows, arms lag: staggered tuck -> reach.
            blendGroups(
                out, tuckPose, reachPose,
                smooth((u - 0.45f) / 0.40f),
                smooth((u - 0.40f) / 0.40f),
                smooth((u - 0.55f) / 0.40f)
            )
            apply(out)
            state = AnimationState.JUMPING
            return
        }

        // ---------------- GROUNDED ----------------
        player.bottomY = Constants.GROUND_Y
        player.grounded = true
        player.setIntroRotation(0f)

        // Skating cycle is frozen at phase 0 until the first push, then runs fast
        // and eases to the normal rate by the hand-off.
        val pushT = t - Constants.INTRO_SKATE_START
        if (pushT > 0f) {
            val span = Constants.INTRO_DURATION - Constants.INTRO_SKATE_START
            val rate = lerp(Constants.INTRO_STROKE_RATE, 1f, smooth(pushT / span))
            skating.update(dt, rate, skatePose)
        } else {
            skating.update(0f, 1f, skatePose)
        }

        val since = t - Constants.INTRO_IMPACT_TIME
        val rec = (
                (since - Constants.INTRO_LANDING_HOLD) /
                        Constants.INTRO_RECOVER_DURATION
                ).coerceIn(0f, 1f)

        if (rec <= 0f) {
            if (since < Constants.INTRO_COMPRESS_DURATION) {
                // Hard impact: snap into the deep lunge.
                out.lerp(
                    reachPose, landPose,
                    easeOut(since / Constants.INTRO_COMPRESS_DURATION)
                )
            } else {
                // Hero beat: settle, lift the head, hold the pose.
                val settle = (
                        (since - Constants.INTRO_COMPRESS_DURATION) /
                                (Constants.INTRO_LANDING_HOLD - Constants.INTRO_COMPRESS_DURATION)
                        ).coerceIn(0f, 1f)
                out.lerp(landPose, heroPose, smooth(settle))
            }
            state = AnimationState.LANDING
        } else {
            // Rise (slight overshoot) into the live skating pose.
            out.lerp(heroPose, skatePose, backOut(rec))
            state = if (rec < 1f) AnimationState.LANDING else AnimationState.SKATING
        }
        apply(out)
    }

    /**
     * Normal gameplay animation with a dedicated crash/ragdoll-style state.
     */

    fun update(
        dt: Float,
        worldSpeed: Float,
        speedBoostActive: Boolean = false
    ) {
        // -------------------------------------------------------------
        // CRASH
        // -------------------------------------------------------------
        if (player.crashed) {
            crashTime += dt

            val t = crashTime
            val damping = kotlin.math.exp(-2.8f * t)

            crashPose.torsoRotation =
                70f +
                        28f * (1f - kotlin.math.exp(-5f * t)) +
                        kotlin.math.sin(t * 10f) * 12f * damping

            crashPose.headRotation =
                -20f +
                        kotlin.math.sin(t * 13f) * 24f * damping

            crashPose.hipOffsetX =
                kotlin.math.sin(t * 8f) * 6f * damping

            crashPose.bodyOffsetY =
                12f +
                        18f * (1f - kotlin.math.exp(-4f * t)) +
                        kotlin.math.sin(t * 9f) * 5f * damping

            crashPose.leftThigh =
                -55f +
                        kotlin.math.sin(t * 10f + 0.4f) * 48f * damping

            crashPose.leftKnee =
                65f +
                        kotlin.math.sin(t * 14f) * 58f * damping

            crashPose.leftSkate =
                20f +
                        kotlin.math.sin(t * 16f + 1f) * 65f * damping

            crashPose.rightThigh =
                35f +
                        kotlin.math.sin(t * 9f + 1.8f) * 55f * damping

            crashPose.rightKnee =
                50f +
                        kotlin.math.sin(t * 12f + 0.8f) * 65f * damping

            crashPose.rightSkate =
                -20f +
                        kotlin.math.sin(t * 17f + 2f) * 70f * damping

            crashPose.leftArm =
                -100f +
                        kotlin.math.sin(t * 12f) * 75f * damping

            crashPose.leftForearm =
                -45f +
                        kotlin.math.sin(t * 17f + 1f) * 65f * damping

            crashPose.rightArm =
                95f +
                        kotlin.math.sin(t * 10f + 2f) * 70f * damping

            crashPose.rightForearm =
                35f +
                        kotlin.math.sin(t * 15f + 0.5f) * 75f * damping

            apply(crashPose)
            state = AnimationState.CRASHED
            return
        }

        // -------------------------------------------------------------
        // SKATING SPEED
        // -------------------------------------------------------------
        val normalSpeedFactor =
            (worldSpeed / Constants.BASE_SPEED)
                .coerceIn(0.8f, 1.6f)

        val boostTarget =
            speedBoostActive &&
                    player.grounded &&
                    !player.sliding

        val skatingSpeedFactor =
            if (boostTarget) {
                (normalSpeedFactor * 1.65f)
                    .coerceIn(1.5f, 2.6f)
            } else {
                normalSpeedFactor
            }

        skating.update(
            dt,
            skatingSpeedFactor,
            skatePose
        )

        // -------------------------------------------------------------
        // LANDING EVENT
        // -------------------------------------------------------------
        if (player.consumeLanded()) {
            landDip = 1f
        }

        landDip = max(
            0f,
            landDip - dt * LAND_RECOVER_RATE
        )

        // -------------------------------------------------------------
        // ANIMATION STATE
        // -------------------------------------------------------------
        state = when {
            player.sliding ->
                AnimationState.SLIDING

            !player.grounded -> {
                if (player.vy < 0f) {
                    AnimationState.JUMPING
                } else {
                    AnimationState.FALLING
                }
            }

            landDip > 0.02f ->
                AnimationState.LANDING

            else ->
                AnimationState.SKATING
        }

        // -------------------------------------------------------------
        // AIR POSE
        // -------------------------------------------------------------
        buildAirPose(airPose, dt)

        // -------------------------------------------------------------
        // JUMP ANTICIPATION + AIR TRANSITION
        // -------------------------------------------------------------
        if (jumpAnticipationTime >= 0f) {
            jumpAnticipationTime += dt

            val t = jumpAnticipationTime

            jumpAnticipationPose.lerp(
                skatePose,
                skatePose,
                0f
            )

            // Body compression
            jumpAnticipationPose.torsoRotation =
                skatePose.torsoRotation + 8f

            jumpAnticipationPose.headRotation =
                skatePose.headRotation - 5f

            jumpAnticipationPose.hipOffsetX =
                skatePose.hipOffsetX

            jumpAnticipationPose.bodyOffsetY =
                skatePose.bodyOffsetY + 12f

            // Legs: crouch
            jumpAnticipationPose.leftThigh = -8f
            jumpAnticipationPose.leftKnee = 82f
            jumpAnticipationPose.leftSkate = -74f

            jumpAnticipationPose.rightThigh = -8f
            jumpAnticipationPose.rightKnee = 82f
            jumpAnticipationPose.rightSkate = -74f

            // Arms: swing backward
            jumpAnticipationPose.leftArm = 65f
            jumpAnticipationPose.leftForearm = -65f

            jumpAnticipationPose.rightArm = 65f
            jumpAnticipationPose.rightForearm = -65f

            // Phase 1: crouch
            if (t < JUMP_CROUCH_DURATION) {

                val crouchProgress = smooth(
                    (t / JUMP_CROUCH_DURATION)
                        .coerceIn(0f, 1f)
                )

                out.lerp(
                    skatePose,
                    jumpAnticipationPose,
                    crouchProgress
                )
            }

            // Phase 2: extend into the jump
            else if (t < JUMP_TOTAL_TRANSITION) {

                val extensionProgress = smooth(
                    (
                            (t - JUMP_CROUCH_DURATION) /
                                    JUMP_EXTENSION_DURATION
                            ).coerceIn(0f, 1f)
                )

                out.lerp(
                    jumpAnticipationPose,
                    airPose,
                    extensionProgress
                )
            }

            // Phase 3: finish transition
            else {
                jumpAnticipationTime = -1f
                airBlend = 1f

                out.lerp(
                    airPose,
                    airPose,
                    0f
                )
            }

        } else {

            if (player.grounded) {
                jumpAnticipationTime = -1f
            }

            val airTarget =
                if (!player.grounded) 1f else 0f

            if (airBlend < airTarget) {
                airBlend = min(
                    airTarget,
                    airBlend + dt * AIR_TAKEOFF_BLEND_RATE
                )
            } else {
                airBlend = max(
                    airTarget,
                    airBlend - dt * AIR_LANDING_BLEND_RATE
                )
            }

            out.lerp(
                skatePose,
                airPose,
                smooth(airBlend)
            )
        }

        // -------------------------------------------------------------
        // SLIDE
        // -------------------------------------------------------------
        if (player.sliding && player.grounded) {
            slidePose.lerp(skatePose, skatePose, 0f)

            slidePose.torsoRotation = 82f
            slidePose.headRotation = -24f
            slidePose.hipOffsetX = 3f
            slidePose.bodyOffsetY = 8f

            slidePose.leftThigh = -78f
            slidePose.leftKnee = 22f
            slidePose.leftSkate = -8f

            slidePose.rightThigh = 58f
            slidePose.rightKnee = 34f
            slidePose.rightSkate = 8f

            slidePose.leftArm = -38f
            slidePose.leftForearm = -12f
            slidePose.rightArm = 26f
            slidePose.rightForearm = -34f

            out.lerp(out, slidePose, 0.95f)
        }

        // -------------------------------------------------------------
        // POWERHOUSE SPEED BOOST
        // -------------------------------------------------------------
        boostBlend = if (boostTarget) {
            min(1f, boostBlend + dt * 5.5f)
        } else {
            max(0f, boostBlend - dt * 4.5f)
        }

        if (boostTarget) {
            boostTime += dt
        } else if (boostBlend <= 0f) {
            boostTime = 0f
        }

        if (boostBlend > 0f) {
            val phase =
                boostTime * 2f * Math.PI.toFloat() * 2.15f

            boostPose.lerp(
                skatePose,
                skatePose,
                0f
            )

            boostPose.torsoRotation =
                84f + kotlin.math.sin(phase * 2f) * 2.5f

            boostPose.headRotation =
                -43f - kotlin.math.sin(phase * 2f) * 3f

            boostPose.hipOffsetX =
                9f + kotlin.math.sin(phase) * 1.8f

            boostPose.bodyOffsetY =
                5f + kotlin.math.sin(phase * 2f) * 2.5f

            out.lerp(
                out,
                boostPose,
                boostBlend
            )
        }

        // -------------------------------------------------------------
        // LANDING RECOVERY
        // -------------------------------------------------------------
        if (landDip > 0f) {
            val dKnee = 40f * landDip
            val dThigh = -10f * landDip

            out.leftKnee += dKnee
            out.leftThigh += dThigh
            out.leftSkate -= dKnee + dThigh

            out.rightKnee += dKnee
            out.rightThigh += dThigh
            out.rightSkate -= dKnee + dThigh

            out.torsoRotation += 8f * landDip
            out.headRotation -= 6f * landDip
            out.bodyOffsetY += 5f * landDip

            // Arms drop to absorb the impact.
            out.leftArm += 14f * landDip
            out.rightArm += 18f * landDip
        }

        apply(out)
    }


    /**
     * Jump pose driven by vertical speed: u = -1 at takeoff, 0 at the apex, +1 at landing.
     * Rise: stretch -> tuck. Fall: tuck -> reach for the ground. A small arm flutter
     * keeps the apex alive. While still on the ground it returns the takeoff stretch
     * (so the crouch extends into the jump) or, after touchdown, the landing reach.
     */
    private fun buildAirPose(dst: Pose, dt: Float) {
        val jumpSpeed = sqrt(2f * Constants.GRAVITY * Constants.JUMP_HEIGHT_BASE)

        val u = when {
            !player.grounded -> (player.vy / jumpSpeed).coerceIn(-1f, 1f)
            jumpAnticipationTime >= 0f -> -1f
            else -> 1f
        }

        airTime = if (player.grounded) 0f else airTime + dt

        if (u < 0f) {
            // Tuck starts right after leaving the ground, fully tucked at the apex.
            dst.lerp(airApexPose, airRisePose, smooth(-u * 1.25f - 0.12f))
        } else {
            // Unfold early enough to be ready before touchdown.
            dst.lerp(airApexPose, airFallPose, smooth(u * 1.45f))
        }

        val floaty = 1f - abs(u)
        val flutter = sin(airTime * 15f) * 5f * floaty
        dst.leftArm += flutter
        dst.rightArm -= flutter * 0.8f
        dst.leftForearm += flutter * 0.6f
        dst.torsoRotation += sin(airTime * 9f) * 1.2f * floaty
    }

    private fun apply(p: Pose) {

        val p0 = player

        p0.torso.rotation =
            p.torsoRotation

        p0.head.rotation =
            p.headRotation

        p0.leftThigh.rotation =
            p.leftThigh - p.torsoRotation

        p0.leftShin.rotation =
            p.leftKnee

        p0.leftSkate.rotation =
            p.leftSkate

        p0.rightThigh.rotation =
            p.rightThigh - p.torsoRotation

        p0.rightShin.rotation =
            p.rightKnee

        p0.rightSkate.rotation =
            p.rightSkate

        p0.leftUpperArm.rotation =
            p.leftArm

        p0.leftForearm.rotation =
            p.leftForearm

        p0.rightUpperArm.rotation =
            p.rightArm

        p0.rightForearm.rotation =
            p.rightForearm

        val dropL = SkatingAnimation.footDrop(
            p.leftThigh,
            p.leftKnee,
            p.leftSkate,
            Rig.THIGH_LEN,
            Rig.SHIN_LEN,
            Rig.SKATE_DROP,
            Rig.SKATE_REACH
        )

        val dropR = SkatingAnimation.footDrop(
            p.rightThigh,
            p.rightKnee,
            p.rightSkate,
            Rig.THIGH_LEN,
            Rig.SHIN_LEN,
            Rig.SKATE_DROP,
            Rig.SKATE_REACH
        )

        p0.torso.y =
            p0.bottomY - max(dropL, dropR) + p.bodyOffsetY

        p0.torso.x =
            p0.x + p.hipOffsetX
    }

    private fun setBody(p: Pose, torso: Float, head: Float, hipX: Float, bodyY: Float) {
        p.torsoRotation = torso; p.headRotation = head
        p.hipOffsetX = hipX; p.bodyOffsetY = bodyY
    }

    private fun setLegs(
        p: Pose,
        lThigh: Float, lKnee: Float, lSkateAbs: Float,
        rThigh: Float, rKnee: Float, rSkateAbs: Float
    ) {
        p.leftThigh = lThigh; p.leftKnee = lKnee
        p.leftSkate = lSkateAbs - lThigh - lKnee
        p.rightThigh = rThigh; p.rightKnee = rKnee
        p.rightSkate = rSkateAbs - rThigh - rKnee
    }

    private fun setArms(p: Pose, la: Float, lf: Float, ra: Float, rf: Float) {
        p.leftArm = la; p.leftForearm = lf
        p.rightArm = ra; p.rightForearm = rf
    }

    /** Per-group blend a -> b so legs, torso and arms move on different timings. */
    private fun blendGroups(o: Pose, a: Pose, b: Pose, legs: Float, torso: Float, arms: Float) {
        o.leftThigh = lerp(a.leftThigh, b.leftThigh, legs)
        o.leftKnee = lerp(a.leftKnee, b.leftKnee, legs)
        o.leftSkate = lerp(a.leftSkate, b.leftSkate, legs)
        o.rightThigh = lerp(a.rightThigh, b.rightThigh, legs)
        o.rightKnee = lerp(a.rightKnee, b.rightKnee, legs)
        o.rightSkate = lerp(a.rightSkate, b.rightSkate, legs)
        o.torsoRotation = lerp(a.torsoRotation, b.torsoRotation, torso)
        o.headRotation = lerp(a.headRotation, b.headRotation, torso)
        o.hipOffsetX = lerp(a.hipOffsetX, b.hipOffsetX, torso)
        o.bodyOffsetY = lerp(a.bodyOffsetY, b.bodyOffsetY, torso)
        o.leftArm = lerp(a.leftArm, b.leftArm, arms)
        o.leftForearm = lerp(a.leftForearm, b.leftForearm, arms)
        o.rightArm = lerp(a.rightArm, b.rightArm, arms)
        o.rightForearm = lerp(a.rightForearm, b.rightForearm, arms)
    }

    /**
     * Suspended revive pose for the actual player rig.
     * The limbs drift independently so the skater looks weightless rather than frozen.
     */
    /**
     * Clears the previous crash clock without resetting the live body-part rig.
     * The last crash pose remains available as the starting point for the revive blend.
     */
    fun prepareRevive() {
        crashTime = 0f
        airTime = 0f
        airBlend = 0f
        landDip = 0f
        jumpAnticipationTime = -1f
        boostTime = 0f
        boostBlend = 0f
    }

    /**
     * Limp "lifted by the chest" pose: chest pushed up, head thrown back,
     * arms and legs dangling loosely with a slow sway and a tiny electric tremble.
     * [toHero] (0..1) blends into the run-intro pose during the free fall so the
     * skater touches down exactly in the intro stance.
     */
    fun updateReviveHanging(time: Float, toHero: Float = 0f) {
        val sway = sin(time * 3.4f)
        val slowSway = sin(time * 2.1f + 0.8f)
        val flutter = sin(time * 6.5f)
        val tremble = sin(time * 33f)

        setBody(
            reviveHangPose,
            -13f + slowSway * 2.5f,
            -40f + flutter * 3f + tremble * 1.2f,
            -1f + sway * 1.5f,
            -5f + flutter * 1.0f
        )

        // Legs hang almost straight down, knees slightly soft, toes drooping.
        setLegs(
            reviveHangPose,
            5f + sway * 6f,
            14f + sin(time * 2.9f + 0.5f) * 6f,
            18f + sway * 5f,
            -3f - sway * 6f,
            20f + sin(time * 3.1f + 1.2f) * 6f,
            24f - sway * 5f
        )

        // Arms hang loose beside the body and drift independently.
        setArms(
            reviveHangPose,
            14f + sin(time * 2.6f + 0.3f) * 9f,
            16f + sin(time * 3.3f) * 8f,
            6f + sin(time * 2.9f + 1.0f) * 9f,
            20f - sin(time * 3.6f + 0.7f) * 8f
        )

        if (toHero > 0f) {
            out.lerp(reviveHangPose, heroPose, smooth(toHero))
        } else {
            // Crash pose -> limp pose while the strike hits and the lift begins.
            val blend = smooth((time - 0.30f) / 0.45f)
            out.lerp(crashPose, reviveHangPose, blend)
        }
        apply(out)
        state = AnimationState.JUMPING
    }

    fun updateRevivePose(progress: Float) {

        val eased = smooth(progress)

        out.lerp(
            airRisePose,
            heroPose,
            eased
        )

        apply(out)

        state = AnimationState.LANDING
    }

    private fun easeOut(x: Float): Float {
        val v = 1f - x.coerceIn(0f, 1f)
        return 1f - v * v
    }

    /** Ease-out with a small (~4%) overshoot; returns exactly 1 at x = 1. */
    private fun backOut(x: Float): Float {
        val v = x.coerceIn(0f, 1f) - 1f
        return 1f + 1.9f * v * v * v + 0.9f * v * v
    }

    private fun smooth(x: Float): Float {
        val v = x.coerceIn(0f, 1f)
        return v * v * (3f - 2f * v)
    }

    private fun lerp(
        a: Float,
        b: Float,
        t: Float
    ): Float {
        return a + (b - a) * t
    }

    private companion object {
        const val AIR_TAKEOFF_BLEND_RATE = 4.5f
        const val AIR_LANDING_BLEND_RATE = 7.5f

        const val JUMP_CROUCH_DURATION = 0.05f
        const val JUMP_EXTENSION_DURATION = 0.12f

        const val JUMP_TOTAL_TRANSITION = JUMP_CROUCH_DURATION + JUMP_EXTENSION_DURATION

        const val LAND_RECOVER_RATE = 5.2f
    }
}