package com.voxcom.rollerrush.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import com.voxcom.rollerrush.R
import com.voxcom.rollerrush.data.MissionSystem
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.voxcom.rollerrush.data.LeaderboardEntry
import java.text.NumberFormat
import java.util.Locale
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import com.voxcom.rollerrush.data.DailyBonusClaimResult
import com.voxcom.rollerrush.data.DailyBonusManager
import com.voxcom.rollerrush.data.DailyBonusStatus
import android.view.animation.OvershootInterpolator
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.HorizontalScrollView
import com.voxcom.rollerrush.data.InventoryData

class MainMenuActivity : BaseActivity() {

    private lateinit var coinsLabel: TextView
    private lateinit var rushRubiesLabel: TextView
    private lateinit var highScoreLabel: TextView
    private lateinit var playButton: ImageView
    private lateinit var missionButton: ImageView
    private lateinit var shopButton: ImageView
    private lateinit var rushTitle: ImageView
    private lateinit var settingsButton: ImageView
    private lateinit var levelLabel: TextView
    private lateinit var missionBadge: TextView
    private lateinit var playerNameLabel: TextView
    private var profileLoadRequested = false

    private var playPulseAnimator: AnimatorSet? = null

    private lateinit var leaderboardPanel: LinearLayout
    private lateinit var leaderboardLeaderName: TextView
    private lateinit var leaderboardLeaderDistance: TextView
    private lateinit var leaderboardRows: LinearLayout
    private lateinit var rubyLayout: LinearLayout
    private lateinit var coinLayout: LinearLayout
    private lateinit var leaderboardExpandIcon: TextView

    private lateinit var dailyBonusManager: DailyBonusManager
    private var dailyBonusCheckStarted = false
    private var dailyBonusDialog: Dialog? = null

    private var leaderboardExpanded = false
    private var leaderboardAnimation: AnimatorSet? = null



    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_menu)

        dailyBonusManager = DailyBonusManager(
            app.prefs,
            app.playerData
        )

        coinsLabel = findViewById(R.id.coinsLabel)
        rushRubiesLabel = findViewById(R.id.rubiesLabel)
        highScoreLabel = findViewById(R.id.scoreLabel)
        levelLabel = findViewById(R.id.levelLabel)
        playButton = findViewById(R.id.playButton)
        missionButton = findViewById(R.id.characterButton)
        shopButton = findViewById(R.id.shopButton)
        rushTitle = findViewById(R.id.rushTitle)
        settingsButton = findViewById(R.id.settingsButton)
        missionBadge = findViewById(R.id.missionBadge)
        playerNameLabel = findViewById(R.id.playerNameLabel)
        leaderboardPanel = findViewById(R.id.leaderboardPanel)
        leaderboardLeaderName = findViewById(R.id.leaderboardLeaderName)
        leaderboardLeaderDistance = findViewById(R.id.leaderboardLeaderDistance)
        leaderboardRows = findViewById(R.id.leaderboardRows)
        leaderboardExpandIcon = findViewById(R.id.leaderboardExpandIcon)
        coinLayout = findViewById(R.id.coinLayout)
        rubyLayout = findViewById(R.id.rubyLayout)

        leaderboardPanel.setOnClickListener {
            toggleLeaderboard()
        }

        playerNameLabel.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        playButton.setOnClickListener {
            startActivity(Intent(this, GameActivity::class.java))
        }

        missionButton.setOnClickListener {
            startActivity(Intent(this, MissionActivity::class.java))
        }

        shopButton.setOnClickListener {
            startActivity(Intent(this, ShopActivity::class.java))
        }

        settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        coinLayout.setOnClickListener {
            showRewardShop()
        }

        rubyLayout.setOnClickListener {
            showRewardShop()
        }

        startPlayButtonPulse()
    }

    private fun startPlayButtonPulse() {
        playPulseAnimator?.cancel()

        val zoomInX = ObjectAnimator.ofFloat(
            playButton, "scaleX", 1f, 1.05f
        ).apply {
            duration = 650L
            repeatCount = 1
            repeatMode = ValueAnimator.REVERSE
        }

        val zoomInY = ObjectAnimator.ofFloat(
            playButton, "scaleY", 1f, 1.05f
        ).apply {
            duration = 650L
            repeatCount = 1
            repeatMode = ValueAnimator.REVERSE
        }

        playPulseAnimator = AnimatorSet().apply {
            playTogether(zoomInX, zoomInY)
            interpolator = AccelerateDecelerateInterpolator()

            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (!isFinishing && !isDestroyed) {
                        playButton.postDelayed({
                            if (!isFinishing && !isDestroyed) {
                                startPlayButtonPulse()
                            }
                        }, 250L)
                    }
                }
            })

            start()
        }
    }


    private fun startTitlePulseAgain() {
        if (isFinishing || isDestroyed) return

        rushTitle.animate()
            .scaleX(1.01f)
            .scaleY(1.01f)
            .setDuration(650L)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction {
                if (!isFinishing && !isDestroyed) {
                    rushTitle.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(650L)
                        .setInterpolator(AccelerateDecelerateInterpolator())
                        .withEndAction {
                            startTitlePulseAgain()
                        }
                        .start()
                }
            }
            .start()
    }

    override fun onResume() {
        super.onResume()
        refreshPlayerName()
        refreshLeaderboard()
        app.firebaseGameService.syncPendingRuns()

        coinsLabel.text = NumberFormat.getNumberInstance(Locale.US).format(app.playerData.coins)
        rushRubiesLabel.text = NumberFormat.getNumberInstance(Locale.US).format(app.playerData.rushRubies)

        highScoreLabel.text = "${app.playerData.highScore}"
        levelLabel.text = "LEVEL ${app.playerData.level}"

        if (::missionBadge.isInitialized) {
            val pending = MissionSystem(
                app.prefs,
                app.playerData
            ).getPendingClaimCount()

            missionBadge.text =
                if (pending > 99) "99+" else pending.toString()

            missionBadge.visibility =
                if (pending > 0) android.view.View.VISIBLE
                else android.view.View.GONE
        }

        checkDailyBonusOnFirstOpen()
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onDestroy() {

        dailyBonusDialog?.dismiss()
        dailyBonusDialog = null

        playPulseAnimator?.cancel()
        playPulseAnimator = null

        rushTitle.animate().cancel()
        playButton.animate().cancel()
        leaderboardAnimation?.cancel()

        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()

        app.rewardedAdManager.preload()

        android.util.Log.d(
            "RollerRushBGM",
            "MainMenuActivity onStart"
        )

        app.bgmManager.playLobby()
    }


    private fun checkDailyBonusOnFirstOpen() {
        if (dailyBonusCheckStarted) return

        dailyBonusCheckStarted = true

        val status = dailyBonusManager.getStatus()

        if (status.claimedToday) return

        window.decorView.postDelayed({
            if (!isFinishing && !isDestroyed) {
                showDailyBonusClaimDialog()
            }
        }, 500L)
    }



    private fun showDailyBonusClaimDialog() {
        if (isFinishing || isDestroyed) return

        val status = dailyBonusManager.getStatus()
        if (status.claimedToday) return

        val dialog = Dialog(this)
        dailyBonusDialog = dialog

        val content = layoutInflater.inflate(
            R.layout.dialog_daily_bonus,
            null
        )

        dialog.setContentView(content)

        // The dialog cannot be dismissed by tapping outside or pressing Back.
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)

        val title = content.findViewById<TextView>(
            R.id.tvDailyBonusTitle
        )

        val subtitle = content.findViewById<TextView>(
            R.id.tvDailyBonusSubtitle
        )

        val streakLabel = content.findViewById<TextView>(
            R.id.tvDailyBonusStreak
        )

        val resultLabel = content.findViewById<TextView>(
            R.id.tvDailyBonusResult
        )

        val claimButton = content.findViewById<TextView>(
            R.id.btnClaimDailyBonus
        )

        // Hide only the X button. Keep CLAIM REWARD visible.
        content.findViewById<View>(
            R.id.btnCloseDailyBonus
        ).visibility = View.GONE

        val coinRewards = intArrayOf(
            50, 100, 150, 200, 250, 300
        )

        val dayCards = listOf(
            content.findViewById<View>(R.id.day1Card),
            content.findViewById<View>(R.id.day2Card),
            content.findViewById<View>(R.id.day3Card),
            content.findViewById<View>(R.id.day4Card),
            content.findViewById<View>(R.id.day5Card),
            content.findViewById<View>(R.id.day6Card),
            content.findViewById<View>(R.id.day7Card)
        )

        title.text = "DAILY RUSH!"
        subtitle.text = "Your daily reward is ready!"

        streakLabel.text =
            "STREAK: ${status.daysClaimed}/7"

        resultLabel.text = if (status.nextDay == 7) {
            "YOUR RUSH CUBE IS WAITING!"
        } else {
            "CLAIM YOUR DAY ${status.nextDay} REWARD!"
        }

        // Render all seven cards.
        dayCards.forEachIndexed { index, card ->
            val day = index + 1

            val dayLabel = card.findViewById<TextView>(
                R.id.tvDayLabel
            )

            val rewardIcon = card.findViewById<ImageView>(
                R.id.ivDayReward
            )

            val rewardText = card.findViewById<TextView>(
                R.id.tvDayReward
            )

            val stateText = card.findViewById<TextView>(
                R.id.tvDayState
            )

            dayLabel.text = "DAY $day"

            rewardIcon.setImageResource(
                if (day == 7) R.drawable.rush_cube
                else R.drawable.rush_coin
            )

            rewardText.text = if (day == 7) {
                "RUSH CUBE"
            } else {
                "${coinRewards[index]} COINS"
            }

            when {
                day <= status.daysClaimed -> {
                    card.setBackgroundResource(
                        R.drawable.bg_daily_bonus_day_claimed
                    )
                    stateText.text = "CLAIMED"
                    stateText.setTextColor(
                        Color.rgb(66, 221, 181)
                    )
                }

                day == status.nextDay -> {
                    card.setBackgroundResource(
                        R.drawable.bg_daily_bonus_day_available
                    )
                    stateText.text = "AVAILABLE"
                    stateText.setTextColor(Color.WHITE)
                }

                else -> {
                    card.setBackgroundResource(
                        R.drawable.bg_daily_bonus_day_locked
                    )
                    stateText.text = "LOCKED"
                    stateText.setTextColor(
                        Color.rgb(170, 182, 200)
                    )
                }
            }
        }

        claimButton.visibility = View.VISIBLE
        claimButton.isEnabled = true
        claimButton.alpha = 1f

        claimButton.text = if (status.nextDay == 7) {
            "OPEN RUSH CUBE"
        } else {
            "CLAIM REWARD"
        }

        val dialogWidth =
            (resources.displayMetrics.widthPixels * 0.92f).toInt()

        dialog.show()

        dialog.window?.apply {
            setBackgroundDrawable(
                ColorDrawable(Color.TRANSPARENT)
            )

            setDimAmount(0.82f)

            setLayout(
                dialogWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )

            setGravity(Gravity.CENTER)
        }

        // Dialog entrance animation.
        content.alpha = 0f
        content.scaleX = 0.88f
        content.scaleY = 0.88f

        content.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(350L)
            .setInterpolator(
                AccelerateDecelerateInterpolator()
            )
            .start()

        // Only claim when the player clicks the button.
        claimButton.setOnClickListener {

            if (!claimButton.isEnabled) return@setOnClickListener

            claimButton.isEnabled = false
            claimButton.text = "CLAIMING..."

            // The actual reward is credited and saved here.
            val reward = dailyBonusManager.claim()

            if (reward == null) {
                dialog.dismiss()
                dailyBonusDialog = null
                return@setOnClickListener
            }

            // Refresh wallet values.
            coinsLabel.text = NumberFormat
                .getNumberInstance(Locale.US)
                .format(app.playerData.coins)

            rushRubiesLabel.text = NumberFormat
                .getNumberInstance(Locale.US)
                .format(app.playerData.rushRubies)

            // Day 7 uses the dedicated Rush Cube reel.
            if (reward.day == 7) {
                dialog.dismiss()
                dailyBonusDialog = null

                showRushCubeSpinDialog(reward)
                return@setOnClickListener
            }

            val currentCard = dayCards[reward.day - 1]

            val rewardIcon = currentCard.findViewById<ImageView>(
                R.id.ivDayReward
            )

            val stateText = currentCard.findViewById<TextView>(
                R.id.tvDayState
            )

            // Reward pop animation.
            val animators = mutableListOf<android.animation.Animator>()

            animators.add(
                ObjectAnimator.ofFloat(
                    currentCard, "scaleX",
                    1f, 1.13f, 1f
                )
            )

            animators.add(
                ObjectAnimator.ofFloat(
                    currentCard, "scaleY",
                    1f, 1.13f, 1f
                )
            )

            animators.add(
                ObjectAnimator.ofFloat(
                    rewardIcon, "translationY",
                    0f, -dp(12).toFloat(), 0f
                )
            )

            animators.add(
                ObjectAnimator.ofFloat(
                    rewardIcon, "scaleX",
                    1f, 1.35f, 1f
                )
            )

            animators.add(
                ObjectAnimator.ofFloat(
                    rewardIcon, "scaleY",
                    1f, 1.35f, 1f
                )
            )

            if (reward.day == 7) {
                animators.add(
                    ObjectAnimator.ofFloat(
                        rewardIcon, "rotation",
                        0f, 360f
                    )
                )
            }

            AnimatorSet().apply {
                playTogether(animators)
                duration = 900L
                interpolator = OvershootInterpolator(1.2f)

                addListener(
                    object : AnimatorListenerAdapter() {

                        override fun onAnimationEnd(animation: Animator) {

                            val targetAmount = when {
                                reward.coins > 0 -> reward.coins
                                reward.rubies > 0 -> reward.rubies
                                else -> 0
                            }

                            val counter = ValueAnimator.ofInt(
                                0,
                                targetAmount
                            ).apply {
                                duration = 850L

                                addUpdateListener {
                                    val value =
                                        it.animatedValue as Int

                                    resultLabel.text =
                                        if (reward.coins > 0) {
                                            "+$value COINS"
                                        } else {
                                            "+$value RUSH RUBIES"
                                        }
                                }
                            }

                            counter.addListener(
                                object : AnimatorListenerAdapter() {

                                    override fun onAnimationEnd(animation: Animator) {
                                        currentCard.setBackgroundResource(
                                            R.drawable.bg_daily_bonus_day_claimed
                                        )

                                        stateText.text = "CLAIMED"
                                        stateText.setTextColor(
                                            Color.rgb(66, 221, 181)
                                        )

                                        resultLabel.text =
                                            if (reward.day == 7) {
                                                "RUSH CUBE OPENED!"
                                            } else {
                                                "+${reward.coins} COINS COLLECTED!"
                                            }

                                        // Close only after the claim animation
                                        // that was started by the Claim button.
                                        content.postDelayed({

                                            content.animate()
                                                .alpha(0f)
                                                .scaleX(0.92f)
                                                .scaleY(0.92f)
                                                .setDuration(350L)
                                                .withEndAction {

                                                    dialog.dismiss()
                                                    dailyBonusDialog = null

                                                    window.decorView.postDelayed({
                                                        if (!isFinishing && !isDestroyed) {
                                                            RollerRushNotification.show(
                                                                this@MainMenuActivity,
                                                                getDailyBonusNotification(reward),
                                                                RollerRushNotification.Type.SUCCESS
                                                            )
                                                        }
                                                    }, 250L)
                                                }
                                                .start()

                                        }, 700L)
                                    }
                                }
                            )

                            counter.start()
                        }
                    }
                )

                start()
            }
        }
    }

    private fun showRushCubeSpinDialog(reward: DailyBonusClaimResult) {
        if (isFinishing || isDestroyed) return

        val dialog = Dialog(this)
        dailyBonusDialog = dialog

        val status = dailyBonusManager.getStatus()

        val content = layoutInflater.inflate(
            R.layout.dialog_rush_cube_spin,
            null
        )

        dialog.setContentView(content)
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)

        val title = content.findViewById<TextView>(R.id.tvRushCubeTitle)
        val subtitle = content.findViewById<TextView>(R.id.tvRushCubeSubtitle)
        val scroll = content.findViewById<HorizontalScrollView>(R.id.hsvRushCubeReel)
        val track = content.findViewById<LinearLayout>(R.id.llRushCubeReel)
        val result = content.findViewById<TextView>(R.id.tvRushCubeResult)
        val collect = content.findViewById<TextView>(R.id.btnRushCubeCollect)

        title.text = "RUSH CUBE"
        subtitle.text = "ONE SPIN. ONE REWARD. GOOD LUCK."
        result.text = "THE REEL IS LOCKED. LET'S SEE WHAT YOU GET!"
        collect.visibility = View.GONE

        val labels = listOf(
            "10 COINS",
            "5 RUBIES",
            "100 COINS",
            "10 RUBIES",
            "1,000 COINS",
            "15 RUBIES",
            "10,000 COINS",
            "50 COINS",
            "500 COINS",
            "NEXORA"
        )

        val icons = listOf(
            "🪙", "💎", "🪙", "💎", "🪙",
            "💎", "🪙", "🪙", "🪙", "🛼"
        )

        val slotWidth = dp(112)
        val cardHeight = dp(104)
        val margin = dp(5)

        fun makeSlot(index: Int): View {
            val slot = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(5), dp(8), dp(5), dp(8))

                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()

                    setColor(
                        if (index == 9) {
                            Color.rgb(48, 12, 20)
                        } else {
                            Color.rgb(24, 34, 51)
                        }
                    )

                    setStroke(
                        dp(if (index == 9) 2 else 1),
                        if (index == 9) {
                            Color.rgb(255, 55, 75)
                        } else {
                            Color.rgb(77, 96, 121)
                        }
                    )
                }

                layoutParams = LinearLayout.LayoutParams(
                    slotWidth,
                    cardHeight
                ).apply {
                    setMargins(margin, dp(4), margin, dp(4))
                }
            }

            val icon = TextView(this).apply {
                text = icons[index]
                textSize = if (index == 9) 30f else 26f
                gravity = Gravity.CENTER
            }

            val label = TextView(this).apply {
                text = labels[index]
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER

                setTextColor(
                    if (index == 9) {
                        Color.rgb(255, 95, 110)
                    } else {
                        Color.WHITE
                    }
                )

                setPadding(0, dp(5), 0, 0)
            }

            slot.addView(icon)
            slot.addView(label)

            return slot
        }

        // Two passes: one complete spin, then the selected reward.
        repeat(2) {
            labels.indices.forEach { index ->
                track.addView(makeSlot(index))
            }
        }

        val dialogWidth =
            (resources.displayMetrics.widthPixels * 0.94f).toInt()

        android.util.Log.e(
            "RUSH_DEBUG",
            "DIALOG DISPLAYING DAY ${status.nextDay}"
        )
        dialog.show()

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.86f)
            setLayout(
                dialogWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setGravity(Gravity.CENTER)
        }

        content.alpha = 0f
        content.scaleX = 0.94f
        content.scaleY = 0.94f

        content.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(260L)
            .start()

        scroll.post {
            // The selected item is in the second pass.
            val targetIndex = 10 + reward.cubeSlot.coerceIn(0, 9)
            val targetView = track.getChildAt(targetIndex)
                ?: return@post

            val targetX = (
                    targetView.left -
                            (scroll.width - targetView.width) / 2
                    ).coerceAtLeast(0)

            scroll.scrollTo(0, 0)

            ValueAnimator.ofInt(0, targetX).apply {
                duration = 5600L

                interpolator =
                    android.view.animation.DecelerateInterpolator(2.5f)

                addUpdateListener { animator ->
                    scroll.scrollTo(
                        animator.animatedValue as Int,
                        0
                    )
                }

                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {

                        targetView.animate()
                            .scaleX(1.13f)
                            .scaleY(1.13f)
                            .setDuration(220L)
                            .withEndAction {

                                if (reward.skateId == "skate_nexora") {
                                    result.text = "MYTHIC UNLOCKED: NEXORA"
                                    result.setTextColor(
                                        Color.rgb(255, 75, 95)
                                    )
                                    collect.text = "CLAIM MYTHIC SKATE"
                                } else if (reward.coins > 0) {
                                    result.text =
                                        "+${NumberFormat.getNumberInstance(Locale.US).format(reward.coins)} COINS!"

                                    result.setTextColor(
                                        Color.rgb(255, 211, 75)
                                    )
                                    collect.text = "COLLECT REWARD"
                                } else {
                                    result.text =
                                        "+${reward.rubies} RUSH RUBIES!"

                                    result.setTextColor(
                                        Color.rgb(90, 220, 255)
                                    )
                                    collect.text = "COLLECT REWARD"
                                }

                                collect.visibility = View.VISIBLE
                                collect.alpha = 0f

                                collect.animate()
                                    .alpha(1f)
                                    .setDuration(250L)
                                    .start()
                            }
                            .start()
                    }
                })

                start()
            }
        }

        collect.setOnClickListener {
            // Unlock the exclusive skate after the reveal.
            if (reward.skateId != null) {
                InventoryData(app.prefs).unlock(reward.skateId)
            }

            dialog.dismiss()
            dailyBonusDialog = null

            RollerRushNotification.show(
                this,
                getDailyBonusNotification(reward),
                RollerRushNotification.Type.SUCCESS
            )
        }
    }


    private fun getDailyBonusNotification(
        reward: DailyBonusClaimResult
    ): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US)

        return when {
            reward.skateId == "skate_mystic_redline" ->
                "MYSTIC REDLINE unlocked! Check the Mythic shop category."

            reward.coins > 0 ->
                "Claimed ${formatter.format(reward.coins)} coins from daily reward!"

            reward.rubies > 0 ->
                "Claimed ${formatter.format(reward.rubies)} Rush Rubies from daily reward!"

            else ->
                "Daily reward collected!"
        }
    }


    private fun refreshPlayerName() {
        val service = app.firebaseGameService
        val currentName = service.displayName

        if (!currentName.isNullOrBlank()) {
            playerNameLabel.text = "$currentName"
            profileLoadRequested = false
            return
        }

        playerNameLabel.text = "CONNECTING..."

        if (profileLoadRequested) return

        profileLoadRequested = true

        service.initialize { success, error ->
            runOnUiThread {
                profileLoadRequested = false

                if (isFinishing || isDestroyed) return@runOnUiThread

                if (success) {
                    playerNameLabel.text =
                        "${service.displayName ?: "RUSHER"}"
                } else {
                    playerNameLabel.text = "OFFLINE"

                    android.util.Log.w(
                        "RollerRushFirebase",
                        "Could not load menu username: $error"
                    )
                }
            }
        }
    }

    private fun refreshLeaderboard() {
        app.firebaseGameService.fetchTopLeaderboard { entries, error ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread

                if (entries.isEmpty()) {
                    leaderboardLeaderName.text =
                        if (error != null) "LEADERBOARD OFFLINE" else "NO RUSHERS YET"

                    leaderboardLeaderDistance.text =
                        if (error != null) "TAP TO RETRY" else "BE THE FIRST TO SET A RECORD"

                    leaderboardRows.removeAllViews()
                    return@runOnUiThread
                }

                val leader = entries.first()

                leaderboardLeaderName.text = leader.displayName
                leaderboardLeaderDistance.text =
                    "${formatLeaderboardDistance(leader.bestDistance)}  •  BEST DISTANCE"

                renderLeaderboardRows(entries)
            }
        }
    }

    private fun renderLeaderboardRows(entries: List<LeaderboardEntry>) {
        leaderboardRows.removeAllViews()

        entries.drop(1).take(4).forEachIndexed { index, entry ->
            val rank = index + 2

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(43)
                )
            }

            val rankView = TextView(this).apply {
                text = "#$rank"
                textSize = 14f
                setTextColor(Color.rgb(255, 211, 75))
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(35))
            }

            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    1f
                )
            }

            val isCurrentPlayer =
                entry.uid == app.firebaseGameService.currentUid

            val name = TextView(this).apply {
                text = if (isCurrentPlayer) {
                    "${entry.displayName} (you)"
                } else {
                    entry.displayName
                }

                textSize = 13f
                maxLines = 1
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }

            val skate = TextView(this).apply {
                text = formatSkateName(entry.bestSkateId)
                textSize = 9f
                maxLines = 1
                setTextColor(Color.LTGRAY)
            }

            details.addView(name)
            details.addView(skate)

            val distance = TextView(this).apply {
                text = formatLeaderboardDistance(entry.bestDistance)
                textSize = 12f
                setTextColor(Color.rgb(255, 211, 75))
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }

            row.addView(rankView)
            row.addView(details)
            row.addView(distance)

            leaderboardRows.addView(row)
        }
    }

    private fun toggleLeaderboard() {
        val expanding = !leaderboardExpanded
        leaderboardExpanded = expanding

        leaderboardAnimation?.cancel()

        val startWidth = leaderboardPanel.width
        val startHeight = leaderboardPanel.height

        val targetWidth = dp(if (expanding) 430 else 300)
        val targetHeight = dp(if (expanding) {
            56 + (entriesHeight())
        } else {
            56
        })

        if (expanding) {
            leaderboardRows.visibility = View.VISIBLE
            leaderboardRows.alpha = 0f
            leaderboardRows.animate()
                .alpha(1f)
                .setDuration(250)
                .start()
        } else {
            leaderboardRows.animate()
                .alpha(0f)
                .setDuration(150)
                .start()
        }

        leaderboardExpandIcon.text = if (expanding) "⌃" else "⌄"

        val widthAnimator = ValueAnimator.ofInt(startWidth, targetWidth)
        val heightAnimator = ValueAnimator.ofInt(startHeight, targetHeight)

        widthAnimator.addUpdateListener {
            leaderboardPanel.layoutParams.width = it.animatedValue as Int
            leaderboardPanel.requestLayout()
        }

        heightAnimator.addUpdateListener {
            leaderboardPanel.layoutParams.height = it.animatedValue as Int
            leaderboardPanel.requestLayout()
        }

        leaderboardAnimation = AnimatorSet().apply {
            playTogether(widthAnimator, heightAnimator)
            duration = 350L
            interpolator = AccelerateDecelerateInterpolator()

            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (!leaderboardExpanded) {
                        leaderboardRows.visibility = View.GONE
                        leaderboardRows.alpha = 1f
                    }
                }
            })

            start()
        }
    }

    private fun entriesHeight(): Int {
        val count = leaderboardRows.childCount.coerceAtMost(4)
        return 16 + (count * 43) + 8
    }

    private fun formatLeaderboardDistance(distance: Long): String {
        return "${NumberFormat.getIntegerInstance(Locale.getDefault()).format(distance)} m"
    }

    private fun formatSkateName(skateId: String): String {
        return skateId.removePrefix("skate_")
            .replace("_", " ")
            .uppercase(Locale.ROOT)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun showRewardShop() {
        RewardShopDialog(this, app.playerData) {
            coinsLabel.text = "${app.playerData.coins}"
            rushRubiesLabel.text = "${app.playerData.rushRubies}"
        }.show()
    }

}
