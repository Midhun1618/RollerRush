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

enum class CubePrizeType { COINS, RUBIES, SKATE }

/** Single source of truth for the Rush Cube: index == cubeSlot, chance in %. */
data class RushCubePrize(val label: String, val type: CubePrizeType, val chance: Int)

val RUSH_CUBE_PRIZES = listOf(
    RushCubePrize("10 COINS", CubePrizeType.COINS, 25),
    RushCubePrize("5 RUBIES", CubePrizeType.RUBIES, 7),
    RushCubePrize("100 COINS", CubePrizeType.COINS, 17),
    RushCubePrize("10 RUBIES", CubePrizeType.RUBIES, 5),
    RushCubePrize("1,000 COINS", CubePrizeType.COINS, 8),
    RushCubePrize("15 RUBIES", CubePrizeType.RUBIES, 3),
    RushCubePrize("10,000 COINS", CubePrizeType.COINS, 2),
    RushCubePrize("50 COINS", CubePrizeType.COINS, 20),
    RushCubePrize("500 COINS", CubePrizeType.COINS, 12),
    RushCubePrize("NEXORA", CubePrizeType.SKATE, 1)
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

        // Days 1-6 award coins. Day 7 is the Rush Cube.
        val reward = when (day) {
            in 1..6 -> DailyBonusClaimResult(
                day = day,
                coins = DAILY_COINS[day - 1],
                rubies = 0
            )
            7 -> rollRushCube(day)
            else -> return null
        }

        if (reward.coins > 0) {
            playerData.addCoins(reward.coins)
        }

        if (reward.rubies > 0) {
            playerData.addRushRubies(reward.rubies)
        }

        // Unlock the skate immediately so a closed app can't lose the prize.
        reward.skateId?.let { InventoryData(prefs).unlock(it) }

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

        // Coin rewards for Days 1 through 6 (Day 7 = Rush Cube).
        val DAILY_COINS = intArrayOf(50, 100, 150, 200, 250, 300)
    }
}