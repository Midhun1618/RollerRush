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
import android.util.TypedValue
import android.view.animation.DecelerateInterpolator
import androidx.core.widget.TextViewCompat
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
import android.view.animation.OvershootInterpolator
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import com.voxcom.rollerrush.data.CubePrizeType
import com.voxcom.rollerrush.data.RUSH_CUBE_PRIZES
import android.widget.ScrollView
import androidx.core.content.res.ResourcesCompat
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
    private var rushCubeIntroDialog: Dialog? = null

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

        coinsLabel.text = NumberFormat.getNumberInstance(Locale.US)
            .format(app.playerData.coins)
        rushRubiesLabel.text = NumberFormat.getNumberInstance(Locale.US)
            .format(app.playerData.rushRubies)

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
                if (pending > 0) View.VISIBLE
                else View.GONE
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

        rushCubeIntroDialog?.dismiss()
        rushCubeIntroDialog = null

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
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)

        val title = content.findViewById<TextView>(R.id.tvDailyBonusTitle)
        val subtitle = content.findViewById<TextView>(R.id.tvDailyBonusSubtitle)
        val streakLabel = content.findViewById<TextView>(R.id.tvDailyBonusStreak)
        val resultLabel = content.findViewById<TextView>(R.id.tvDailyBonusResult)
        val claimButton = content.findViewById<TextView>(R.id.btnClaimDailyBonus)

        // Keep the dialog claim-only; hide its close button.
        content.findViewById<View>(R.id.btnCloseDailyBonus).visibility = View.GONE

        // Days 1-6 have coin rewards. Day 7 is the Rush Cube.
        val coinRewards = intArrayOf(50, 100, 150, 200, 250, 300)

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
        subtitle.text = "Day 7 = RUSH CUBE! Tap it to see what's inside."
        streakLabel.text = "STREAK: ${status.daysClaimed}/7"

        resultLabel.text = if (status.nextDay == 7) {
            "YOUR RUSH CUBE IS WAITING!"
        } else {
            "CLAIM YOUR DAY ${status.nextDay} REWARD!"
        }

        // Render all seven reward cards.
        dayCards.forEachIndexed { index, card ->
            val day = index + 1

            val dayLabel = card.findViewById<TextView>(R.id.tvDayLabel)
            val rewardIcon = card.findViewById<ImageView>(R.id.ivDayReward)
            val rewardText = card.findViewById<TextView>(R.id.tvDayReward)
            val stateText = card.findViewById<TextView>(R.id.tvDayState)

            dayLabel.text = "DAY $day"

            val isRushCubeDay = day == 7
            rewardIcon.setImageResource(
                if (isRushCubeDay) R.drawable.rush_cube
                else R.drawable.rush_coin
            )

            rewardText.text = if (isRushCubeDay) {
                "RUSH CUBE"
            } else {
                "${coinRewards[day - 1]} COINS"
            }

            if (isRushCubeDay) {
                card.setOnClickListener { showRushCubeIntroDialog() }
            }

            when {
                day <= status.daysClaimed -> {
                    card.setBackgroundResource(
                        R.drawable.bg_daily_bonus_day_claimed
                    )
                    stateText.text = "CLAIMED"
                    stateText.setTextColor(Color.rgb(66, 221, 181))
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
                    stateText.setTextColor(Color.rgb(170, 182, 200))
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
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.82f)
            setLayout(
                dialogWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setGravity(Gravity.CENTER)
        }

        // Introduce the Rush Cube once, the first time the daily dialog appears.
        if (!app.prefs.getBoolean("rush_cube_intro_seen", false)) {
            app.prefs.putBoolean("rush_cube_intro_seen", true)
            content.postDelayed({ showRushCubeIntroDialog() }, 600L)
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
            .setInterpolator(AccelerateDecelerateInterpolator())
            .start()

        claimButton.setOnClickListener {
            if (!claimButton.isEnabled) return@setOnClickListener

            claimButton.isEnabled = false
            claimButton.text = "CLAIMING..."

            // The manager selects and credits the reward here.
            val reward = dailyBonusManager.claim()

            if (reward == null) {
                dialog.dismiss()
                dailyBonusDialog = null
                return@setOnClickListener
            }

            // Rush Cube: wallet refreshes after the reveal (no spoilers).
            if (reward.isRushCubeReward) {
                dialog.dismiss()
                dailyBonusDialog = null
                showRushCubeSpinDialog(reward)
                return@setOnClickListener
            }

            coinsLabel.text = NumberFormat.getNumberInstance(Locale.US)
                .format(app.playerData.coins)
            rushRubiesLabel.text = NumberFormat.getNumberInstance(Locale.US)
                .format(app.playerData.rushRubies)

            val currentCard = dayCards[reward.day - 1]
            val rewardIcon = currentCard.findViewById<ImageView>(R.id.ivDayReward)
            val stateText = currentCard.findViewById<TextView>(R.id.tvDayState)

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

            AnimatorSet().apply {
                playTogether(animators)
                duration = 900L
                interpolator = OvershootInterpolator(1.2f)

                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        val targetAmount = when {
                            reward.coins > 0 -> reward.coins
                            reward.rubies > 0 -> reward.rubies
                            else -> 0
                        }

                        val counter = ValueAnimator.ofInt(0, targetAmount).apply {
                            duration = 850L

                            addUpdateListener {
                                val value = it.animatedValue as Int
                                resultLabel.text = when {
                                    reward.coins > 0 -> "+$value COINS"
                                    reward.rubies > 0 -> "+$value RUSH RUBIES"
                                    else -> "REWARD COLLECTED"
                                }
                            }
                        }

                        counter.addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                currentCard.setBackgroundResource(
                                    R.drawable.bg_daily_bonus_day_claimed
                                )

                                stateText.text = "CLAIMED"
                                stateText.setTextColor(Color.rgb(66, 221, 181))

                                resultLabel.text = when {
                                    reward.coins > 0 ->
                                        "+${NumberFormat.getNumberInstance(Locale.US).format(reward.coins)} COINS COLLECTED!"
                                    reward.rubies > 0 ->
                                        "+${reward.rubies} RUSH RUBIES COLLECTED!"
                                    else -> "REWARD COLLECTED!"
                                }

                                // Close only after the claim animation finishes.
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
                        })

                        counter.start()
                    }
                })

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
        val scroll = content.findViewById<HorizontalScrollView>(
            R.id.hsvRushCubeReel
        )
        val track = content.findViewById<LinearLayout>(
            R.id.llRushCubeReel
        )
        val result = content.findViewById<TextView>(R.id.tvRushCubeResult)
        val collect = content.findViewById<TextView>(
            R.id.btnRushCubeCollect
        )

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

        // Actual uploaded game illustrations.
        val icons = listOf(
            R.drawable.bubble_coin1,
            R.drawable.bubble_ruby1,
            R.drawable.bubble_coin3,
            R.drawable.bubble_ruby2,
            R.drawable.bubble_coin2,
            R.drawable.bubble_ruby3,
            R.drawable.bubble_coin4,
            R.drawable.bubble_coin1,
            R.drawable.bubble_coin2,
            R.drawable.bubble_skate_redline
        )

        val slotWidth = dp(112)
        val cardHeight = dp(104)
        val margin = dp(5)

        fun makeSlot(index: Int): View {
            val isMythic = index == 9

            val slot = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER

                setPadding(
                    dp(5),
                    dp(4),
                    dp(5),
                    dp(4)
                )

                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()

                    setColor(
                        if (isMythic) {
                            Color.rgb(48, 12, 20)
                        } else {
                            Color.rgb(24, 34, 51)
                        }
                    )

                    setStroke(
                        dp(if (isMythic) 2 else 1),
                        if (isMythic) {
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
                    setMargins(
                        margin,
                        dp(4),
                        margin,
                        dp(4)
                    )
                }
            }

            val icon = ImageView(this).apply {
                setImageResource(icons[index])

                scaleType = ImageView.ScaleType.FIT_CENTER

                layoutParams = LinearLayout.LayoutParams(
                    dp(70),
                    dp(70)
                )
            }

            val label = TextView(this).apply {
                text = labels[index]
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 1

                setTextColor(
                    if (isMythic) {
                        Color.rgb(255, 95, 110)
                    } else {
                        Color.WHITE
                    }
                )

                setPadding(
                    0,
                    dp(2),
                    0,
                    0
                )
            }

            slot.addView(icon)
            slot.addView(label)

            return slot
        }

        // Prepare two passes of the reward reel.
        // The second pass contains the actual winning reward.
        val reelSlots = mutableListOf<View>()

        repeat(2) {
            labels.indices.forEach { index ->
                reelSlots.add(makeSlot(index))
            }
        }

        val dialogWidth =
            (resources.displayMetrics.widthPixels * 0.94f).toInt()

        android.util.Log.d(
            "RUSH_DEBUG",
            "RUSH CUBE CLAIMED ON DAY ${reward.day}; NEXT DAY ${status.nextDay}"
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

        // Wait until the scroll container has its actual measured width.
        scroll.post scrollReady@{

            if (!dialog.isShowing || isFinishing || isDestroyed) {
                return@scrollReady
            }

            track.removeAllViews()

            /*
             * IMPORTANT:
             * Add equal empty spaces at both ends.
             *
             * This allows even the first and last reward cards
             * to reach the exact centre of the viewport.
             */
            val edgeSpace = (
                    (scroll.width - (slotWidth + 2 * margin)) / 2
                    ).coerceAtLeast(0)

            fun addEdgeSpacer() {
                track.addView(
                    View(this),
                    LinearLayout.LayoutParams(
                        edgeSpace,
                        1
                    )
                )
            }

            addEdgeSpacer()

            reelSlots.forEach { slot ->
                track.addView(slot)
            }

            addEdgeSpacer()

            track.post trackReady@{

                if (!dialog.isShowing) return@trackReady

                val targetIndex =
                    10 + reward.cubeSlot.coerceIn(0, 9)

                // +1 because the first child is the leading spacer.
                val targetView = track.getChildAt(
                    targetIndex + 1
                ) ?: return@trackReady

                scroll.scrollTo(0, 0)

                /*
                 * Calculate the actual centre of the selected card
                 * relative to the complete reel.
                 */
                val targetCenterX =
                    targetView.left + targetView.width / 2

                val viewportCenterX = scroll.width / 2

                val maxScrollX = (
                        track.width - scroll.width
                        ).coerceAtLeast(0)

                val targetX = (
                        targetCenterX - viewportCenterX
                        ).coerceIn(0, maxScrollX)

                android.util.Log.d(
                    "RUSH_DEBUG",
                    "Winning slot: ${reward.cubeSlot}, targetX: $targetX"
                )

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

                            if (!dialog.isShowing) return

                            // Lock the reel to the exact calculated position.
                            scroll.scrollTo(targetX, 0)

                            targetView.animate()
                                .scaleX(1.13f)
                                .scaleY(1.13f)
                                .setDuration(220L)
                                .withEndAction {

                                    if (!dialog.isShowing) return@withEndAction

                                    when {

                                        reward.skateId == "skate_nexora" -> {
                                            result.text =
                                                "MYTHIC UNLOCKED: NEXORA"

                                            result.setTextColor(
                                                Color.rgb(255, 75, 95)
                                            )

                                            collect.text = "CLAIM MYTHIC SKATE"
                                        }

                                        reward.coins > 0 -> {
                                            result.text =
                                                "+${NumberFormat.getNumberInstance(Locale.US).format(reward.coins)} COINS!"

                                            result.setTextColor(
                                                Color.rgb(255, 211, 75)
                                            )

                                            collect.text = "COLLECT REWARD"
                                        }

                                        reward.rubies > 0 -> {
                                            result.text =
                                                "+${reward.rubies} RUSH RUBIES!"

                                            result.setTextColor(
                                                Color.rgb(90, 220, 255)
                                            )

                                            collect.text = "COLLECT REWARD"
                                        }

                                        else -> {
                                            result.text = "REWARD COLLECTED"
                                            collect.text = "CONTINUE"
                                        }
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
        }

        collect.setOnClickListener {

            if (!collect.isEnabled) return@setOnClickListener

            collect.isEnabled = false

            // Unlock the exclusive skate after its reveal.
            if (reward.skateId != null) {
                InventoryData(app.prefs).unlock(reward.skateId)
            }

            // Refresh wallet values.
            coinsLabel.text =
                NumberFormat.getNumberInstance(Locale.US)
                    .format(app.playerData.coins)

            rushRubiesLabel.text =
                NumberFormat.getNumberInstance(Locale.US)
                    .format(app.playerData.rushRubies)

            dialog.dismiss()
            dailyBonusDialog = null

            RollerRushNotification.show(
                this,
                getDailyBonusNotification(reward),
                RollerRushNotification.Type.SUCCESS
            )
        }
    }

    private fun prizeIconRes(type: CubePrizeType): Int = when (type) {
        CubePrizeType.COINS -> R.drawable.rush_coin
        CubePrizeType.RUBIES -> R.drawable.rush_ruby
        CubePrizeType.SKATE -> R.drawable.skate_mystic_redline
    }



    // ============================================================
// Redesigned Rush Cube intro dialog - drop-in for MainMenuActivity
//
// 1) Add these imports:
//      import android.util.TypedValue
//      import android.view.animation.DecelerateInterpolator
//      import androidx.core.widget.TextViewCompat
//
// 2) Add this field next to `dailyBonusDialog`:
//      private var rushCubeIntroDialog: Dialog? = null
//
// 3) In onDestroy(), before super.onDestroy():
//      rushCubeIntroDialog?.dismiss()
//      rushCubeIntroDialog = null
//
// 4) DELETE the old showRushCubeIntroDialog() and paste everything
//    below (data class + 3 functions) into the class instead.
// ============================================================

    private data class IntroPrize(
        val iconRes: Int,
        val amount: String,
        val unit: String,
        val accent: Int
    )

    private fun showRushCubeIntroDialog() {
        if (isFinishing || isDestroyed) return

        // Never stack two intro dialogs.
        if (rushCubeIntroDialog?.isShowing == true) return

        val dialog = Dialog(this)
        rushCubeIntroDialog = dialog

        val font = ResourcesCompat.getFont(this, R.font.new_font)
            ?: Typeface.DEFAULT_BOLD

        val metrics = resources.displayMetrics
        val isLandscape = metrics.widthPixels > metrics.heightPixels

        // Landscape: wide dialog, 5 columns, Mythic is the 10th grid card.
        // Portrait: 3 columns, Mythic gets its own hero row on top.
        val columns = if (isLandscape) 5 else 3
        val dialogWidth = (metrics.widthPixels * if (isLandscape) 0.80f else 0.92f)
            .toInt()
            .coerceAtMost(dp(640))
        val dialogMaxHeight = (metrics.heightPixels * 0.92f).toInt()

        val gold = Color.rgb(255, 205, 75)
        val cyan = Color.rgb(90, 220, 255)
        val pink = Color.rgb(255, 85, 105)

        // Same icons as the spin reel, so the preview matches what you win.
        val coinPrizes = listOf(
            IntroPrize(R.drawable.bubble_coin1, "10", "COINS", gold),
            IntroPrize(R.drawable.bubble_coin1, "50", "COINS", gold),
            IntroPrize(R.drawable.bubble_coin3, "100", "COINS", gold),
            IntroPrize(R.drawable.bubble_coin2, "500", "COINS", gold),
            IntroPrize(R.drawable.bubble_coin2, "1,000", "COINS", gold),
            IntroPrize(R.drawable.bubble_coin4, "10,000", "COINS", gold)
        )
        val rubyPrizes = listOf(
            IntroPrize(R.drawable.bubble_ruby1, "5", "RUBIES", cyan),
            IntroPrize(R.drawable.bubble_ruby2, "10", "RUBIES", cyan),
            IntroPrize(R.drawable.bubble_ruby3, "15", "RUBIES", cyan)
        )
        val mythicPrize = IntroPrize(
            R.drawable.bubble_skate_redline, "MYSTIC REDLINE", "MYTHIC SKATE", pink
        )

        val animatedViews = mutableListOf<View>()

        // ---------------- ROOT ----------------
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
            setBackgroundResource(R.drawable.bg_daily_bonus_dialog)
        }

        // ---------------- HEADER ----------------
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val headerCube = ImageView(this).apply {
            setImageResource(R.drawable.rush_cube)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        }

        val headerText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ).apply { marginStart = dp(12) }
        }

        headerText.addView(TextView(this).apply {
            text = "WHAT'S IN THE RUSH CUBE?"
            textSize = 16f
            typeface = font
            setTextColor(pink)
            maxLines = 2
        })
        headerText.addView(TextView(this).apply {
            text = "10 possible rewards. One lucky spin."
            textSize = 11f
            typeface = font
            setTextColor(Color.rgb(200, 216, 237))
            setPadding(0, dp(2), 0, 0)
        })

        header.addView(headerCube)
        header.addView(headerText)
        root.addView(header)

        root.addView(TextView(this).apply {
            text = "Reach Day 7 of your daily streak to unlock it!"
            textSize = 10f
            typeface = font
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(183, 202, 225))
            setPadding(0, dp(8), 0, dp(8))
        })

        // ---------------- BODY (scrolls if the screen is too short) ----------------
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            addView(body)
        }

        // Portrait only: Mythic hero row on top.
        if (!isLandscape) {
            val hero = buildIntroMythicHero(mythicPrize, font)
            body.addView(hero)
            animatedViews.add(hero)
        }

        val cards = mutableListOf<View>()
        (coinPrizes + rubyPrizes).forEach {
            cards.add(buildIntroPrizeCard(it, font, mythic = false))
        }
        if (isLandscape) {
            cards.add(buildIntroPrizeCard(mythicPrize, font, mythic = true))
        }
        animatedViews.addAll(cards)

        cards.chunked(columns).forEach { rowCards ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )

            rowCards.forEach { row.addView(it) }

            // Invisible fillers keep the last row aligned to the grid.
            repeat(columns - rowCards.size) {
                val filler = View(this)
                filler.layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                row.addView(filler)
            }

            body.addView(row)
        }

        root.addView(scroll)

        // ---------------- BUTTON (always visible, outside the scroll area) ----------------
        val gotIt = TextView(this).apply {
            text = "GOT IT!"
            textSize = 15f
            typeface = font
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(32, 42, 59))
            isClickable = true
            isFocusable = true
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(255, 235, 151), Color.rgb(255, 190, 55))
            ).apply { cornerRadius = dp(16).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
            ).apply { topMargin = dp(12) }
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(gotIt)

        // ---------------- DIALOG ----------------
        dialog.setContentView(root)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        // Start hidden so the first frame doesn't flash the finished layout.
        animatedViews.forEach {
            it.alpha = 0f
            it.scaleX = 0.85f
            it.scaleY = 0.85f
        }

        val cubeFloat = ObjectAnimator.ofFloat(
            headerCube, View.TRANSLATION_Y, 0f, -dp(3).toFloat()
        ).apply {
            duration = 1100L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }

        // One dismiss listener only (a second one would silently replace the first).
        dialog.setOnDismissListener {
            cubeFloat.cancel()
            animatedViews.forEach { it.animate().cancel() }
            if (rushCubeIntroDialog === dialog) rushCubeIntroDialog = null
        }

        dialog.show()

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.86f)
            setGravity(Gravity.CENTER)
            setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        // Safety net: if content is still taller than the screen, pin the height
        // so the ScrollView takes the slack and the button stays on screen.
        root.post {
            if (dialog.isShowing && root.height > dialogMaxHeight) {
                dialog.window?.setLayout(dialogWidth, dialogMaxHeight)
            }
        }

        cubeFloat.start()

        // Staggered entrance.
        animatedViews.forEachIndexed { index, view ->
            view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(60L + index * 35L)
                .setDuration(240L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    /** Standard reward card: icon, amount, unit. Fills one grid column. */
    private fun buildIntroPrizeCard(
        prize: IntroPrize,
        font: Typeface,
        mythic: Boolean
    ): View {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER
        card.setPadding(dp(4), dp(6), dp(4), dp(6))
        card.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (mythic) Color.rgb(48, 12, 20) else Color.rgb(24, 34, 51))
            setStroke(
                dp(if (mythic) 2 else 1),
                if (mythic) Color.rgb(255, 55, 75) else Color.rgb(61, 80, 106)
            )
        }
        card.layoutParams = LinearLayout.LayoutParams(0, dp(92), 1f).apply {
            setMargins(dp(3), dp(3), dp(3), dp(3))
        }

        val icon = ImageView(this)
        icon.setImageResource(prize.iconRes)
        icon.scaleType = ImageView.ScaleType.FIT_CENTER
        icon.contentDescription = "${prize.amount} ${prize.unit}"
        icon.layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))

        // Auto-sizing text means "10,000" or "NEXORA" can never be clipped.
        val amount = TextView(this)
        amount.text = prize.amount
        amount.typeface = font
        amount.gravity = Gravity.CENTER
        amount.maxLines = 1
        amount.setTextColor(prize.accent)
        amount.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(20)
        ).apply { topMargin = dp(2) }
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
            amount, 9, 15, 1, TypedValue.COMPLEX_UNIT_SP
        )

        val unit = TextView(this)
        unit.text = prize.unit
        unit.textSize = 8f
        unit.typeface = font
        unit.gravity = Gravity.CENTER
        unit.maxLines = 1
        unit.setTextColor(Color.rgb(170, 186, 208))
        unit.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        card.addView(icon)
        card.addView(amount)
        card.addView(unit)
        return card
    }

    /** Full-width highlighted row for the Mythic prize (portrait layout). */
    private fun buildIntroMythicHero(prize: IntroPrize, font: Typeface): View {
        val hero = LinearLayout(this)
        hero.orientation = LinearLayout.HORIZONTAL
        hero.gravity = Gravity.CENTER_VERTICAL
        hero.setPadding(dp(12), dp(8), dp(12), dp(8))
        hero.background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(Color.rgb(48, 12, 20))
            setStroke(dp(2), Color.rgb(255, 55, 75))
        }
        hero.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(3), dp(3), dp(3), dp(6)) }

        val icon = ImageView(this)
        icon.setImageResource(prize.iconRes)
        icon.scaleType = ImageView.ScaleType.FIT_CENTER
        icon.contentDescription = prize.amount
        icon.layoutParams = LinearLayout.LayoutParams(dp(60), dp(60))

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.layoutParams = LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ).apply { marginStart = dp(12) }

        val badge = TextView(this)
        badge.text = "MYTHIC PRIZE"
        badge.textSize = 9f
        badge.typeface = font
        badge.setTextColor(prize.accent)

        val name = TextView(this)
        name.text = prize.amount
        name.textSize = 20f
        name.typeface = font
        name.maxLines = 1
        name.setTextColor(Color.WHITE)

        val sub = TextView(this)
        sub.text = "An exclusive skate you can only win here."
        sub.textSize = 10f
        sub.typeface = font
        sub.setTextColor(Color.rgb(200, 216, 237))

        texts.addView(badge)
        texts.addView(name)
        texts.addView(sub)

        hero.addView(icon)
        hero.addView(texts)
        return hero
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
                    playerNameLabel.text = "${service.displayName ?: "RUSHER"}"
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
        val targetHeight = dp(
            if (expanding) {
                56 + entriesHeight()
            } else {
                56
            }
        )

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
