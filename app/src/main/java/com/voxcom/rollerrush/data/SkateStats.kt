package com.voxcom.rollerrush.data

import com.voxcom.rollerrush.utils.Constants
import kotlin.math.roundToInt

data class SkateStats(
    val speedRating: Int = 36,
    val jumpRating: Int = 40,
    val controlRating: Int = 40
) {

    // Speed: 36 = original speed, 94 = maximum current rating.
    val speedMultiplier: Float
        get() {
            val progress =
                (speedRating.coerceIn(36, 94) - 36) / 58f

            return 1f + progress * 0.32f
        }

    // Jump rating directly changes actual jump height.
    // 40 = original height.
    // Every rating point adds 0.6% jump height.
    val jumpHeight: Float
        get() {
            val adjustment =
                (jumpRating.coerceIn(0, 94) - 40) * 0.006f

            return Constants.JUMP_HEIGHT_BASE *
                    (1f + adjustment).coerceIn(0.75f, 1.40f)
        }

    // Higher control gives a more forgiving jump input window.
    val jumpBufferTime: Float
        get() {
            val progress =
                (controlRating.coerceIn(40, 92) - 40) / 52f

            return 0.10f + progress * 0.06f
        }

    // Overall rating out of 100.
    val overallRating: Int
        get() = (
                speedRating + jumpRating + controlRating
                ).div(3f).roundToInt()

    companion object {

        fun forSkate(skateId: String): SkateStats =
            when (skateId) {

                // STARTER SERIES
                "skate_basic" ->
                    SkateStats(36, 40, 40)

                "skate_ice" ->
                    SkateStats(48, 42, 44)

                "skate_sunset_rush" ->
                    SkateStats(52, 64, 44)

                "skate_pixel_pop" ->
                    SkateStats(54, 62, 62)

                "skate_night_shift" ->
                    SkateStats(64, 42, 44)

                // PRO SERIES
                "skate_aero" ->
                    SkateStats(62, 44, 62)

                "skate_nitro_edge" ->
                    SkateStats(66, 64, 64)

                "skate_sonic_wave" ->
                    SkateStats(82, 44, 66)

                "skate_gold_standard" ->
                    SkateStats(66, 66, 88)

                "skate_drift_king" ->
                    SkateStats(66, 88, 64)

                "skate_cross_rider" ->
                    SkateStats(68, 64, 66)

                // APEX SERIES
                "skate_volt" ->
                    SkateStats(80, 66, 64)

                "skate_street_tox" ->
                    SkateStats(82, 66, 64)

                "skate_inferno" ->
                    SkateStats(82, 66, 42)

                "skate_thunderbolt" ->
                    SkateStats(84, 66, 66)

                "skate_titanium_x" ->
                    SkateStats(84, 88, 68)

                "skate_neon_phantom" ->
                    SkateStats(84, 68, 88)

                // MYTHIC SERIES
                "skate_skull_ride" ->
                    SkateStats(92, 68, 88)

                "skate_cosmic_drift" ->
                    SkateStats(94, 66, 68)

                "skate_solar_flare" ->
                    SkateStats(86, 90, 90)

                "skate_void_reaper" ->
                    SkateStats(94, 88, 70)

                "skate_infinity" ->
                    SkateStats(94, 92, 92)

                // LEGACY ID
                "skate_speed" ->
                    SkateStats(48, 42, 44)
                "skate_mystic_redline" -> SkateStats(75, 79, 77)

                else -> SkateStats()
            }
    }
}
