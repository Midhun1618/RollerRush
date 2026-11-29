
package com.voxcom.rollerrush.systems

import com.voxcom.rollerrush.entities.Coin
import com.voxcom.rollerrush.player.Player
import com.voxcom.rollerrush.utils.Constants
import com.voxcom.rollerrush.audio.CoinSoundManager

/**
 * Tracks the coins collected THIS run and handles pickup.
 * Banking into PlayerData happens at game over.
 */
class CoinSystem(
    private val coinSoundManager: CoinSoundManager
) {
    var runCoins = 0
        private set

    fun reset() {
        runCoins = 0
    }

    fun awardBonus(amount: Int) {
        if (amount <= 0) return

        runCoins += amount
        coinSoundManager.playCoin()
    }

    fun update(coins: List<Coin>, player: Player) {
        for (i in 0 until coins.size) {
            val c = coins[i]

            if (!c.active) continue

            if (
                CollisionSystem.playerTouchesCircle(
                    player,
                    c.centerX,
                    c.centerY,
                    Constants.COIN_PICKUP_RADIUS
                )
            ) {
                c.active = false
                runCoins++

                coinSoundManager.playCoin()
            }
        }
    }
}
