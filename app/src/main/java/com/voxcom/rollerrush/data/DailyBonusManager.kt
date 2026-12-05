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

        val reward = if (day == 1) {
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
        // The reward is selected before the animation starts.
        // The reel only reveals the result; it does not decide it.
        val roll = Random.nextInt(100)

        return when (roll) {
            in 0..24 -> DailyBonusClaimResult(
                7, 10, 0, cubeSlot = 0
            )

            in 25..31 -> DailyBonusClaimResult(
                7, 0, 5, cubeSlot = 1
            )

            in 32..48 -> DailyBonusClaimResult(
                7, 100, 0, cubeSlot = 2
            )

            in 49..53 -> DailyBonusClaimResult(
                7, 0, 10, cubeSlot = 3
            )

            in 54..61 -> DailyBonusClaimResult(
                7, 1000, 0, cubeSlot = 4
            )

            in 62..64 -> DailyBonusClaimResult(
                7, 0, 15, cubeSlot = 5
            )

            in 65..66 -> DailyBonusClaimResult(
                7, 10000, 0, cubeSlot = 6
            )

            in 67..86 -> DailyBonusClaimResult(
                7, 50, 0, cubeSlot = 7
            )

            in 87..98 -> DailyBonusClaimResult(
                7, 500, 0, cubeSlot = 8
            )

            else -> DailyBonusClaimResult(
                7,
                0,
                0,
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

        val DAILY_COINS = intArrayOf(50, 100, 150, 200, 250, 300)
    }
}
