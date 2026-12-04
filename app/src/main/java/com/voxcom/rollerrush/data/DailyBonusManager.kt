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
    val rubies: Int
)

class DailyBonusManager(
    private val prefs: GamePreferences,
    private val playerData: PlayerData
) {

    fun getStatus(now: Date = Date()): DailyBonusStatus {
        val today = dateKey(now)
        val yesterday = yesterdayKey(now)

        val lastDate = prefs.getString(KEY_LAST_CLAIM_DATE, "")
        val lastDay = prefs.getInt(KEY_LAST_CLAIM_DAY, 0)

        if (lastDate == today && lastDay in 1..7) {
            return DailyBonusStatus(
                nextDay = lastDay,
                daysClaimed = lastDay,
                claimedToday = true
            )
        }

        // Continue the streak only when the previous calendar day was claimed.
        if (lastDate == yesterday && lastDay in 1..6) {
            return DailyBonusStatus(
                nextDay = lastDay + 1,
                daysClaimed = lastDay,
                claimedToday = false
            )
        }

        // First claim, or a broken streak, or a completed 7-day cycle.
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

        val reward = if (day == 7) {
            rollRushCube()
        } else {
            DailyBonusClaimResult(
                day = day,
                coins = DAILY_COINS[day - 1],
                rubies = 0
            )
        }

        if (reward.coins > 0) {
            playerData.addCoins(reward.coins)
        }

        if (reward.rubies > 0) {
            playerData.addRushRubies(reward.rubies)
        }

        // Save the claim after awarding the reward.
        prefs.putString(KEY_LAST_CLAIM_DATE, dateKey(now))
        prefs.putInt(KEY_LAST_CLAIM_DAY, day)

        return reward
    }

    private fun rollRushCube(): DailyBonusClaimResult {
        val roll = Random.nextInt(100)

        return when (roll) {
            in 0..54 -> DailyBonusClaimResult(7, coins = 500, rubies = 0)
            in 55..79 -> DailyBonusClaimResult(7, coins = 750, rubies = 0)
            in 80..91 -> DailyBonusClaimResult(7, coins = 1000, rubies = 0)
            in 92..97 -> DailyBonusClaimResult(7, coins = 0, rubies = 2)
            else -> DailyBonusClaimResult(7, coins = 0, rubies = 5)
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

        val DAILY_COINS = intArrayOf(50, 100, 150, 200, 250, 300)
    }
}
