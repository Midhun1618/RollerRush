package com.voxcom.rollerrush.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.random.Random

data class DailyBonusStatus(
    val nextDay: Int,
    val daysClaimed: Int,
    val claimedToday: Boolean
)

data class DailyBonusClaimResult(
    val day: Int,
    val coins: Int,
    val rubies: Int,
    val skateId: String? = null,
    val cubeSlot: Int = -1
) {
    /** True only for a result rolled by the Rush Cube. */
    val isRushCubeReward: Boolean
        get() = cubeSlot in 0..9
}

class DailyBonusManager(
    private val prefs: GamePreferences,
    private val playerData: PlayerData
) {

    fun getStatus(now: Date = Date()): DailyBonusStatus {
        val today = dateKey(now)
        val yesterday = yesterdayKey(now)

        val lastDate = prefs.getString(KEY_LAST_CLAIM_DATE, "")
        val lastDay = prefs.getInt(KEY_LAST_CLAIM_DAY, 0)

        // A claim has already been made today.
        if (lastDate == today && lastDay in 1..7) {
            return DailyBonusStatus(
                nextDay = lastDay,
                daysClaimed = lastDay,
                claimedToday = true
            )
        }

        // Continue the streak only when the previous calendar day was claimed.
        // Day 7 completes the cycle, so the next cycle starts at Day 1.
        if (lastDate == yesterday && lastDay in 1..6) {
            return DailyBonusStatus(
                nextDay = lastDay + 1,
                daysClaimed = lastDay,
                claimedToday = false
            )
        }

        // First claim, a broken streak, or a completed 7-day cycle.
        return DailyBonusStatus(
            nextDay = 1,
            daysClaimed = 0,
            claimedToday = false
        )
    }

    fun claim(now: Date = Date()): DailyBonusClaimResult? {
        val status = getStatus(now)

        // Prevent multiple claims on the same calendar day.
        if (status.claimedToday) return null

        val day = status.nextDay

        // Day 1 is always the Rush Cube. Days 2-7 award coins.
        val reward = when (day) {
            1 -> rollRushCube(day)
            in 2..7 -> DailyBonusClaimResult(
                day = day,
                coins = DAILY_COINS[day - 2],
                rubies = 0
            )
            else -> return null
        }

        if (reward.coins > 0) {
            playerData.addCoins(reward.coins)
        }

        if (reward.rubies > 0) {
            playerData.addRushRubies(reward.rubies)
        }

        // Save the actual streak day, not the prize type returned by the cube.
        prefs.putString(KEY_LAST_CLAIM_DATE, dateKey(now))
        prefs.putInt(KEY_LAST_CLAIM_DAY, day)

        return reward
    }

    private fun rollRushCube(day: Int): DailyBonusClaimResult {
        // The reward is selected before the animation starts.
        // The reel only reveals the result; it does not decide it.
        val roll = Random.nextInt(100)

        return when (roll) {
            in 0..24 -> DailyBonusClaimResult(
                day = day,
                coins = 10,
                rubies = 0,
                cubeSlot = 0
            )

            in 25..31 -> DailyBonusClaimResult(
                day = day,
                coins = 0,
                rubies = 5,
                cubeSlot = 1
            )

            in 32..48 -> DailyBonusClaimResult(
                day = day,
                coins = 100,
                rubies = 0,
                cubeSlot = 2
            )

            in 49..53 -> DailyBonusClaimResult(
                day = day,
                coins = 0,
                rubies = 10,
                cubeSlot = 3
            )

            in 54..61 -> DailyBonusClaimResult(
                day = day,
                coins = 1000,
                rubies = 0,
                cubeSlot = 4
            )

            in 62..64 -> DailyBonusClaimResult(
                day = day,
                coins = 0,
                rubies = 15,
                cubeSlot = 5
            )

            in 65..66 -> DailyBonusClaimResult(
                day = day,
                coins = 10000,
                rubies = 0,
                cubeSlot = 6
            )

            in 67..86 -> DailyBonusClaimResult(
                day = day,
                coins = 50,
                rubies = 0,
                cubeSlot = 7
            )

            in 87..98 -> DailyBonusClaimResult(
                day = day,
                coins = 500,
                rubies = 0,
                cubeSlot = 8
            )

            else -> DailyBonusClaimResult(
                day = day,
                coins = 0,
                rubies = 0,
                skateId = "skate_nexora",
                cubeSlot = 9
            )
        }
    }

    private fun dateKey(date: Date): String {
        return SimpleDateFormat("yyyyMMdd", Locale.US).format(date)
    }

    private fun yesterdayKey(date: Date): String {
        val calendar = Calendar.getInstance().apply {
            time = date
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return dateKey(calendar.time)
    }

    private companion object {
        const val KEY_LAST_CLAIM_DATE = "daily_bonus_last_claim_date"
        const val KEY_LAST_CLAIM_DAY = "daily_bonus_last_claim_day"

        // Six coin rewards for Days 2 through 7.
        val DAILY_COINS = intArrayOf(50, 100, 150, 200, 250, 300)
    }
}
