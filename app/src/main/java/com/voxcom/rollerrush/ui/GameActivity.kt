package com.voxcom.rollerrush.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import com.voxcom.rollerrush.R
import com.voxcom.rollerrush.data.MissionSystem
import com.voxcom.rollerrush.game.GameState
import com.voxcom.rollerrush.game.GameView
import com.voxcom.rollerrush.utils.Constants
import com.voxcom.rollerrush.data.CompletedRun
import java.util.UUID
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import android.view.animation.LinearInterpolator
import android.widget.ProgressBar

@Suppress("DEPRECATION")
class GameActivity : BaseActivity(), GameView.Listener {

    private lateinit var gameView: GameView
    private lateinit var root: FrameLayout
    private var runSkateId: String = "skate_basic"

    private lateinit var boosterAlert: ImageView
    private lateinit var boosterBurst: ImageView

    private var pauseScreenOpen = false
    private var gameOverHandled = false
    private var boosterIsAvailable = false

    private var boosterAlertAnimator: AnimatorSet? = null
    private var mysteryAnimator: AnimatorSet? = null

    private var reviveDialog: Dialog? = null
    private var reviveBalanceView: TextView? = null
    private var reviveActionButton: Button? = null
    private var reviveAdButton: Button? = null
    private var reviveCountdownView: TextView? = null
    private var reviveCountdownTimer: CountDownTimer? = null
    private var reviveCountdownEndAt = 0L
    private var reviveCountdownRemaining = REVIVE_COUNTDOWN_DURATION

    private var reviveCost = 1
    private var reviveAdLoading = false

    private var reviveCostView: TextView? = null
    private var reviveCountdownProgress: ProgressBar? = null

    private lateinit var reviveDarkOverlay: ImageView
    private var reviveDarkOverlayAnimator: ValueAnimator? = null

    private val reviveRewardedAdUnitId = "ca-app-pub-5608962073439724/8749680876"

    // Activity creation and overlay setup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        app.bgmManager.pause()

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        app.gameAssets.ensureLoaded()

        root = FrameLayout(this)
        runSkateId = app.playerData.equippedSkateId

        // The game remains the background layer.
        gameView = GameView(this).also {
            it.listener = this
        }

        // Full-screen dark overlay behind the revive dialog.
        reviveDarkOverlay = ImageView(this).apply {
            setImageResource(R.drawable.gameover_darkscreen)
            scaleType = ImageView.ScaleType.FIT_XY

            alpha = 0f
            visibility = View.GONE

            isClickable = false
            isFocusable = false

            importantForAccessibility =
                View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        root.addView(
            reviveDarkOverlay,
            fullScreenParams()
        )

        // Booster burst overlay.
        boosterBurst = createOverlay(
            R.drawable.booster_alert_burst
        ).apply {
            visibility = View.GONE
            alpha = 0f
        }

        root.addView(
            boosterBurst,
            fullScreenParams()
        )

        // Double-tap activation alert.
        boosterAlert = createOverlay(
            R.drawable.booster_tap_alert
        ).apply {
            visibility = View.GONE
            alpha = 0f
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
        }

        val alertWidth = (
                resources.displayMetrics.widthPixels * 0.3f
                ).toInt().coerceAtLeast(260)

        val alertParams = FrameLayout.LayoutParams(
            alertWidth,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply {
            topMargin = (
                    resources.displayMetrics.heightPixels * 0.06f
                    ).toInt()
        }

        root.addView(
            boosterAlert,
            alertParams
        )

        setContentView(root)
    }

    private fun createOverlay(resourceId: Int): ImageView {
        return ImageView(this).apply {
            setImageResource(resourceId)
            scaleType = ImageView.ScaleType.FIT_XY
            isClickable = false
            isFocusable = false

            importantForAccessibility =
                View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    private fun fullScreenParams(): FrameLayout.LayoutParams {
        return FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
    }

    // -------------------------------------------------------------------------
    // Booster alert
    // -------------------------------------------------------------------------

    override fun onBoosterAvailabilityChanged(
        available: Boolean
    ) {
        runOnUiThread {
            boosterIsAvailable = available

            if (
                available &&
                gameView.state == GameState.PLAYING
            ) {
                showBoosterAlert()
            } else {
                hideBoosterAlert()
            }
        }
    }

    override fun onReviveAvailable(cost: Int, rubyBalance: Int) {
        runOnUiThread {
            showReviveDialog(cost, rubyBalance)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun showReviveDialog(cost: Int, balance: Int) {
        if (isFinishing || isDestroyed || reviveDialog?.isShowing == true) return

        cancelReviveCountdown(reset = true)
        reviveCost = cost
        reviveAdLoading = false
        hideBoosterAlert()

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(22), dp(26), dp(22))
            background = GradientDrawable().apply {
                setColor(Color.rgb(22, 27, 45))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(2), Color.rgb(245, 181, 55))
            }
        }

        val title = TextView(this).apply {
            text = "ONE MORE RUSH!"
            textSize = 25f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        val description = TextView(this).apply {
            text = "Spend Rush Rubies to get back in the race."
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(12))
        }

        val balanceView = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.rgb(255, 207, 91))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(8))
        }
        reviveBalanceView = balanceView

        val reviveButton = Button(this).apply {
            textSize = 15f
            setOnClickListener { purchaseRevive() }
        }
        reviveActionButton = reviveButton

        val adButton = Button(this).apply {
            textSize = 14f
            setOnClickListener { loadReviveRewardedAd() }
        }
        reviveAdButton = adButton

        val countdownView = TextView(this).apply {
            text = "GAME OVER IN 8s"
            textSize = 14f
            setTextColor(Color.rgb(255, 95, 95))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        reviveCountdownView = countdownView

        fun addAction(view: View) {
            panel.addView(
                view,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(48)
                ).apply { topMargin = dp(7) }
            )
        }

        panel.addView(title)
        panel.addView(description)
        panel.addView(balanceView)
        addAction(reviveButton)
        addAction(adButton)
        addAction(countdownView)

        reviveDialog = Dialog(this).apply {
            setContentView(panel)
            setCancelable(false)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            show()
            window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.56f).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        refreshReviveDialog()
        startReviveCountdown()
    }

    private fun refreshReviveDialog() {
        val balance = app.playerData.rushRubies
        val rubyWord = if (reviveCost == 1) "RUBY" else "RUBIES"

        reviveBalanceView?.text = "YOUR RUSH RUBIES: $balance"
        reviveActionButton?.apply {
            text = "REVIVE • $reviveCost $rubyWord"
            isEnabled = balance >= reviveCost
        }
        reviveAdButton?.apply {
            text = if (reviveAdLoading) "LOADING REWARDED AD..."
            else "WATCH AD • +3 RUSH RUBIES"
            isEnabled = !reviveAdLoading
        }
    }

    // Revive countdown

    private fun startReviveCountdown(
        durationMillis: Long = REVIVE_COUNTDOWN_DURATION
    ) {
        cancelReviveCountdown()

        if (
            reviveDialog?.isShowing != true ||
            reviveAdLoading ||
            isFinishing ||
            isDestroyed
        ) {
            return
        }

        reviveCountdownRemaining =
            durationMillis.coerceAtLeast(0L)

        updateReviveCountdownUi(reviveCountdownRemaining)

        if (reviveCountdownRemaining <= 0L) {
            declineReviveAndEndRun()
            return
        }

        // Start darkening the screen over the same duration.
        animateReviveDarkOverlay(reviveCountdownRemaining)

        reviveCountdownEndAt =
            SystemClock.elapsedRealtime() +
                    reviveCountdownRemaining

        reviveCountdownTimer = object : CountDownTimer(
            reviveCountdownRemaining,
            100L
        ) {

            override fun onTick(millisUntilFinished: Long) {
                reviveCountdownRemaining = millisUntilFinished

                updateReviveCountdownUi(
                    millisUntilFinished
                )
            }

            override fun onFinish() {
                reviveCountdownTimer = null
                reviveCountdownEndAt = 0L
                reviveCountdownRemaining = 0L

                updateReviveCountdownUi(0L)

                if (
                    reviveDialog?.isShowing == true &&
                    !reviveAdLoading &&
                    !isFinishing &&
                    !isDestroyed
                ) {
                    declineReviveAndEndRun()
                }
            }
        }.start()
    }

    private fun restartReviveCountdown() {
        cancelReviveCountdown()

        reviveCountdownRemaining =
            REVIVE_COUNTDOWN_DURATION

        // Reset the image to fully transparent.
        resetReviveDarkOverlay()

        // Reset progress bar to full.
        updateReviveCountdownUi(
            REVIVE_COUNTDOWN_DURATION
        )

        // Start again from 8 seconds and alpha 0.
        startReviveCountdown(
            REVIVE_COUNTDOWN_DURATION
        )
    }

    /**
     * Stops the countdown while preserving the time remaining.
     * Used while a rewarded ad is loading or being displayed.
     */
    private fun pauseReviveCountdown() {
        val timer = reviveCountdownTimer ?: return

        reviveCountdownRemaining = (
                reviveCountdownEndAt -
                        SystemClock.elapsedRealtime()
                ).coerceAtLeast(0L)

        timer.cancel()

        reviveCountdownTimer = null
        reviveCountdownEndAt = 0L

        updateReviveCountdownUi(
            reviveCountdownRemaining
        )

        // Freeze background opacity at its current value.
        pauseReviveDarkOverlay()
    }

    private fun resumeReviveCountdown() {
        if (
            reviveDialog?.isShowing != true ||
            reviveAdLoading ||
            isFinishing ||
            isDestroyed
        ) {
            return
        }

        if (reviveCountdownRemaining <= 0L) {
            declineReviveAndEndRun()
        } else {
            startReviveCountdown(reviveCountdownRemaining)
        }
    }

    private fun cancelReviveCountdown(reset: Boolean = false) {
        reviveCountdownTimer?.cancel()
        reviveCountdownTimer = null
        reviveCountdownEndAt = 0L

        if (reset) {
            reviveCountdownRemaining = REVIVE_COUNTDOWN_DURATION
        }
    }

    private fun purchaseRevive() {
        // Payment runs inside GameWorld's synchronized revive operation.
        // No Ruby is spent if the revive state is no longer valid or the
        // player's balance is insufficient.
        val revived = gameView.revive { cost ->
            app.playerData.spendRushRubies(cost)
        }

        if (!revived) {
            refreshReviveDialog()
            return
        }

        hideReviveDarkOverlay()

        cancelReviveCountdown(reset = true)
        reviveDialog?.dismiss()
        reviveDialog = null
        reviveBalanceView = null
        reviveActionButton = null
        reviveAdButton = null
        reviveCountdownView = null
    }

    private fun declineReviveAndEndRun() {
        hideReviveDarkOverlay()

        reviveDialog?.dismiss()
        reviveDialog = null
        reviveBalanceView = null
        reviveActionButton = null
        reviveAdButton = null
        reviveCountdownView = null

        gameView.declineRevive()
    }

    private fun loadReviveRewardedAd() {
        if (reviveAdLoading || reviveDialog?.isShowing != true) return

        // Do not let the revive timeout expire while the ad is loading
        // or while the user is watching the rewarded ad.
        pauseReviveCountdown()

        reviveAdLoading = true
        refreshReviveDialog()

        RewardedAd.load(
            this,
            reviveRewardedAdUnitId,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    if (isFinishing || isDestroyed || reviveDialog?.isShowing != true) {
                        reviveAdLoading = false
                        return
                    }

                    var rewardGranted = false

                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdDismissedFullScreenContent() {
                            reviveAdLoading = false

                            runOnUiThread {
                                refreshReviveDialog()

                                // Returning from the ad starts a fresh revive opportunity.
                                restartReviveCountdown()
                            }
                        }

                        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                            reviveAdLoading = false
                            runOnUiThread {
                                refreshReviveDialog()
                                resumeReviveCountdown()

                                if (!isFinishing && !isDestroyed) {
                                    RollerRushNotification.show(
                                        this@GameActivity,
                                        "Unable to show ad. Try again.",
                                        RollerRushNotification.Type.WARNING
                                    )
                                }
                            }
                        }
                    }

                    ad.show(this@GameActivity) {
                        // Google invokes this only after the user earns the reward.
                        if (rewardGranted) return@show
                        rewardGranted = true
                        app.playerData.addRushRubies(3)

                        runOnUiThread {
                            refreshReviveDialog()
                            if (!isFinishing && !isDestroyed) {
                                RollerRushNotification.show(
                                    this@GameActivity,
                                    "+3 Rush Rubies earned!",
                                    RollerRushNotification.Type.SUCCESS
                                )
                            }
                        }
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    reviveAdLoading = false
                    runOnUiThread {
                        refreshReviveDialog()
                        resumeReviveCountdown()

                        if (!isFinishing && !isDestroyed) {
                            RollerRushNotification.show(
                                this@GameActivity,
                                "Ad unavailable. Please try again.",
                                RollerRushNotification.Type.WARNING
                            )
                        }
                    }
                }
            }
        )
    }


    private fun showBoosterAlert() {
        boosterAlertAnimator?.cancel()
        boosterAlert.animate().cancel()
        boosterBurst.animate().cancel()

        // Full-screen burst image.
        boosterBurst.scaleType = ImageView.ScaleType.FIT_XY
        boosterBurst.visibility = View.VISIBLE
        boosterBurst.alpha = 0.8f
        boosterBurst.scaleX = 1f
        boosterBurst.scaleY = 1f
        boosterBurst.translationX = 0f
        boosterBurst.translationY = 0f

        val burstParams =
            boosterBurst.layoutParams as FrameLayout.LayoutParams

        burstParams.width = FrameLayout.LayoutParams.MATCH_PARENT
        burstParams.height = FrameLayout.LayoutParams.MATCH_PARENT
        burstParams.gravity = Gravity.TOP or Gravity.START
        burstParams.leftMargin = 0
        burstParams.topMargin = 0
        boosterBurst.layoutParams = burstParams

        boosterBurst.bringToFront()
        boosterAlert.bringToFront()

        // Zoom pulse: the image starts full-screen and grows beyond
        // the screen edges, then returns to full-screen scale.
        val burstZoomX = ObjectAnimator.ofFloat(
            boosterBurst,
            View.SCALE_X,
            1f,
            1.18f,
            1f
        ).apply {
            duration = 850L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
        }

        val burstZoomY = ObjectAnimator.ofFloat(
            boosterBurst,
            View.SCALE_Y,
            1f,
            1.18f,
            1f
        ).apply {
            duration = 850L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
        }

        val burstAlpha = ObjectAnimator.ofFloat(
            boosterBurst,
            View.ALPHA,
            0.65f,
            1f,
            0.65f
        ).apply {
            duration = 850L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
        }

        // Pulsing double-tap prompt.
        boosterAlert.visibility = View.VISIBLE
        boosterAlert.alpha = 1f
        boosterAlert.scaleX = 1f
        boosterAlert.scaleY = 1f
        boosterAlert.translationX = 0f
        boosterAlert.translationY = 0f

        val alertPulse = ObjectAnimator.ofFloat(
            boosterAlert,
            View.ALPHA,
            1f,
            0.6f,
            1f
        ).apply {
            duration = 450L
            repeatCount = ValueAnimator.INFINITE
        }

        boosterAlertAnimator = AnimatorSet().apply {
            playTogether(
                burstZoomX,
                burstZoomY,
                burstAlpha,
                alertPulse
            )
            start()
        }
    }

    private fun hideBoosterAlert() {
        boosterAlertAnimator?.cancel()
        boosterAlertAnimator = null

        boosterAlert.animate().cancel()
        boosterBurst.animate().cancel()

        boosterAlert.visibility = View.GONE
        boosterAlert.alpha = 0f
        boosterAlert.scaleX = 1f
        boosterAlert.scaleY = 1f
        boosterAlert.translationX = 0f
        boosterAlert.translationY = 0f

        boosterBurst.visibility = View.GONE
        boosterBurst.alpha = 0f
        boosterBurst.scaleX = 1f
        boosterBurst.scaleY = 1f
        boosterBurst.translationX = 0f
        boosterBurst.translationY = 0f
    }

    override fun onBoosterActivated() {
        runOnUiThread {
            boosterIsAvailable = false
            hideBoosterAlert()
        }
    }

    // -------------------------------------------------------------------------
    // Mystery reward cinematic
    // -------------------------------------------------------------------------


    override fun onMysteryRewardCollected() {
        runOnUiThread {
            hideBoosterAlert()
        }
    }



    // -------------------------------------------------------------------------
    // Activity lifecycle
    // -------------------------------------------------------------------------

    override fun onPause() {
        super.onPause()

        if (::gameView.isInitialized) {
            gameView.pauseGame()
        }

        boosterAlertAnimator?.pause()
        mysteryAnimator?.pause()
    }

    override fun onResume() {
        super.onResume()

        if (
            ::gameView.isInitialized &&
            gameView.state == GameState.PAUSED &&
            !pauseScreenOpen
        ) {
            openPauseScreen()
        }

        if (
            boosterIsAvailable &&
            ::gameView.isInitialized &&
            gameView.state == GameState.PLAYING
        ) {
            showBoosterAlert()
        }
    }

    override fun onDestroy() {
        cancelReviveCountdown(reset = true)
        hideReviveDarkOverlay()

        boosterAlertAnimator?.cancel()
        boosterAlertAnimator = null

        mysteryAnimator?.cancel()
        mysteryAnimator = null

        if (::gameView.isInitialized) {
            gameView.release()
        }

        super.onDestroy()
        reviveDialog?.dismiss()
        reviveDialog = null
    }

    // -------------------------------------------------------------------------
    // GameView.Listener
    // -------------------------------------------------------------------------

    override fun onPauseRequested() = runOnUiThread {
        gameView.pauseGame()

        if (!pauseScreenOpen) {
            openPauseScreen()
        }
    }

    override fun onGameOver(
        score: Int,
        distanceMeters: Int,
        coins: Int,
        mysteryCollected: Boolean,
        mysteryType: String,
        mysteryAmount: Int
    ) = runOnUiThread {
        if (gameOverHandled) return@runOnUiThread

        gameOverHandled = true

        hideReviveDarkOverlay()
        cancelReviveCountdown(reset = true)
        reviveDialog?.dismiss()
        reviveDialog = null
        reviveBalanceView = null
        reviveActionButton = null
        reviveAdButton = null
        reviveCountdownView = null

        app.firebaseGameService.submitCompletedRun(
            CompletedRun(
                runId = UUID.randomUUID().toString(),
                score = score,
                distanceMeters = distanceMeters,
                coins = coins,
                skateId = runSkateId,
                completedAtMillis = System.currentTimeMillis()
            )
        )
        // Submit this completed run to the global Roller Rush system.

        boosterIsAvailable = false
        hideBoosterAlert()

        val pd = app.playerData

        // Capture progression before and after this run's XP.
        val previousCareerScore = pd.careerScore
        val previousLevel = pd.level

        pd.addCareerScore(score)

        val newCareerScore = pd.careerScore
        val newLevel = pd.level

        // Bank ordinary run coins exactly once.
        pd.addCoins(coins)

        // Grant the mystery reward exactly once.
        if (mysteryCollected) {
            when (mysteryType) {
                "coins" -> pd.addCoins(mysteryAmount)
                "rubies" -> pd.addRushRubies(mysteryAmount)
            }
        }

        // Record mission progress. Rewards remain manually claimable.
        val newlyCompletedMissionIds =
            MissionSystem(app.prefs, pd).recordCompletedRun(
                score = score,
                distanceMeters = distanceMeters,
                coins = coins
            )

        if (score > pd.highScore) {
            pd.highScore = score
        }

        startActivity(
            Intent(this, GameOverActivity::class.java)
                .putExtra(Constants.EXTRA_SCORE, score)
                .putExtra(Constants.EXTRA_DISTANCE, distanceMeters)
                .putExtra(Constants.EXTRA_COINS, coins)
                .putExtra(Constants.EXTRA_HIGH_SCORE, pd.highScore)
                .putExtra("previous_career_score", previousCareerScore)
                .putExtra("new_career_score", newCareerScore)
                .putExtra("previous_level", previousLevel)
                .putExtra("new_level", newLevel)
                .putExtra("mystery_collected", mysteryCollected)
                .putExtra("mystery_type", mysteryType)
                .putExtra("mystery_amount", mysteryAmount)
                .putStringArrayListExtra(
                    "missions_completed_this_run",
                    ArrayList(newlyCompletedMissionIds)
                )
        )

        finish()
    }

    // -------------------------------------------------------------------------
    // Pause menu and navigation
    // -------------------------------------------------------------------------

    private fun openPauseScreen() {
        pauseScreenOpen = true

        startActivityForResult(
            Intent(this, PauseActivity::class.java),
            REQ_PAUSE
        )
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(
            requestCode,
            resultCode,
            data
        )

        if (requestCode != REQ_PAUSE) return

        pauseScreenOpen = false

        when (resultCode) {
            PauseActivity.RESULT_HOME -> {
                goHome()
            }

            PauseActivity.RESULT_RESTART -> {
                gameOverHandled = false
                boosterIsAvailable = false

                hideBoosterAlert()

                mysteryAnimator?.cancel()
                mysteryAnimator = null


                gameView.restartGame()
            }

            else -> {
                gameView.resumeGame()
            }
        }
    }

    override fun onBackPressed() {
        gameView.pauseGame()
        if (reviveDialog?.isShowing == true) {
            declineReviveAndEndRun()
            return
        }

        if (!pauseScreenOpen) {
            openPauseScreen()
        }
    }

    private fun goHome() {
        startActivity(
            Intent(
                this,
                MainMenuActivity::class.java
            ).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )

        finish()
    }

    private fun showReviveDarkOverlay() {
        reviveDarkOverlayAnimator?.cancel()
        reviveDarkOverlayAnimator = null

        reviveDarkOverlay.alpha = 0f
        reviveDarkOverlay.visibility = View.VISIBLE

        // Keep it above gameplay but below the Dialog window.
        reviveDarkOverlay.bringToFront()
    }

    private fun animateReviveDarkOverlay(durationMillis: Long) {
        if (reviveDarkOverlay.visibility != View.VISIBLE) return

        reviveDarkOverlayAnimator?.cancel()

        val startAlpha = reviveDarkOverlay.alpha
            .coerceIn(0f, REVIVE_DARK_OVERLAY_MAX_ALPHA)

        val remaining = durationMillis.coerceAtLeast(0L)

        if (remaining == 0L) {
            reviveDarkOverlay.alpha =
                REVIVE_DARK_OVERLAY_MAX_ALPHA
            return
        }

        reviveDarkOverlayAnimator = ValueAnimator.ofFloat(
            startAlpha,
            REVIVE_DARK_OVERLAY_MAX_ALPHA
        ).apply {

            duration = remaining
            interpolator = LinearInterpolator()

            addUpdateListener { animator ->
                reviveDarkOverlay.alpha =
                    animator.animatedValue as Float
            }

            start()
        }
    }

    private fun pauseReviveDarkOverlay() {
        reviveDarkOverlayAnimator?.cancel()
        reviveDarkOverlayAnimator = null
    }

    private fun resetReviveDarkOverlay() {
        pauseReviveDarkOverlay()

        if (::reviveDarkOverlay.isInitialized) {
            reviveDarkOverlay.alpha = 0f
        }
    }

    private fun hideReviveDarkOverlay() {
        resetReviveDarkOverlay()

        if (::reviveDarkOverlay.isInitialized) {
            reviveDarkOverlay.visibility = View.GONE
        }
    }

    private fun updateReviveCountdownUi(
        millisRemaining: Long
    ) {
        val remaining = millisRemaining.coerceIn(
            0L,
            REVIVE_COUNTDOWN_DURATION
        )

        val seconds = (
                (remaining + 999L) / 1000L
                ).toInt()

        reviveCountdownView?.text = "${seconds}s"

        reviveCountdownProgress?.apply {
            max = 1000

            progress = (
                    remaining * 1000L /
                            REVIVE_COUNTDOWN_DURATION
                    ).toInt().coerceIn(0, 1000)
        }
    }
    private companion object {
        const val REQ_PAUSE = 1
        const val REVIVE_COUNTDOWN_DURATION = 8_000L
        const val REVIVE_DARK_OVERLAY_MAX_ALPHA = 0.90f
    }
}