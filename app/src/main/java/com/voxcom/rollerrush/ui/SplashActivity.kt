package com.voxcom.rollerrush.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.BounceInterpolator
import android.widget.ImageView
import android.widget.TextView
import com.voxcom.rollerrush.R

class SplashActivity : BaseActivity() {

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var splashDestroyed = false

    private var assetsLoaded = false
    private var animationFinished = false
    private var minimumTimeElapsed = false
    private var navigationStarted = false
    private lateinit var title1 : ImageView
    private lateinit var title2 : ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        title1 = findViewById(R.id.title1)
        title2 = findViewById(R.id.title2)

        // Hide the second title until the frame animation finishes.
        title2.visibility = View.INVISIBLE

        // Start the 60-frame animation first.
        playFrameAnimation(title1) {
            if (isFinishing || isDestroyed || splashDestroyed) {
                return@playFrameAnimation
            }

            // Restore the original title image.
            title1.setImageResource(R.drawable.title_roller)

            // Now play the existing title entrance animation.
            animateTitle {
                animationFinished = true
                checkSplashCompletion()
            }
        }

        // Preserve the minimum splash display time.
        handler.postDelayed({
            minimumTimeElapsed = true
            checkSplashCompletion()
        }, 1200L)

        // Load game assets in the background.
        val loadingLabel = findViewById<TextView>(R.id.loadingLabel)

        Thread {
            try {
                app.gameAssets.ensureLoaded()

                handler.post {
                    if (!isFinishing && !isDestroyed && !splashDestroyed) {
                        assetsLoaded = true
                        loadingLabel.text = "Ready!"
                        checkSplashCompletion()
                    }
                }

            } catch (e: Exception) {
                handler.post {
                    if (!isFinishing && !isDestroyed && !splashDestroyed) {
                        loadingLabel.text = "Unable to load game assets"
                    }
                }
            }
        }.start()
    }

    private fun playFrameAnimation(
        imageView: ImageView,
        onComplete: () -> Unit
    ) {
        val frames = (1..60).map { index ->
            resources.getIdentifier(
                "a$index",
                "drawable",
                packageName
            ).also { resourceId ->
                require(resourceId != 0) {
                    "Missing splash frame: a$index"
                }
            }
        }

        var currentFrame = 0

        val frameRunnable = object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed || splashDestroyed) {
                    return
                }

                imageView.setImageResource(frames[currentFrame])
                currentFrame++

                if (currentFrame < frames.size) {
                    handler.postDelayed(this, 10L)
                } else {
                    // Hold the final frame for 200ms.
                    handler.postDelayed({
                        if (!isFinishing && !isDestroyed && !splashDestroyed) {

                            // Show both title ImageViews.
                            title1.visibility = View.VISIBLE
                            title2.visibility = View.VISIBLE

                            // Restore the original title image.
                            title1.setImageResource(R.drawable.title_roller)

                            animateTitle {
                                animationFinished = true
                                checkSplashCompletion()
                            }
                        }
                    }, 200L)
                }
            }
        }

        handler.post(frameRunnable)
    }

    private fun animateTitle(onComplete: () -> Unit) {
        val title1 = findViewById<ImageView>(R.id.title1)
        val title2 = findViewById<ImageView>(R.id.title2)

        title1.post {
            if (isFinishing || isDestroyed || splashDestroyed) {
                return@post
            }

            val screenWidth =
                resources.displayMetrics.widthPixels.toFloat()

            title1.animate().cancel()
            title2.animate().cancel()

            title1.translationX = -screenWidth
            title2.translationX = -screenWidth

            title1.scaleX = 0.85f
            title1.scaleY = 0.85f
            title2.scaleX = 0.85f
            title2.scaleY = 0.85f

            title1.visibility = View.VISIBLE
            title2.visibility = View.VISIBLE

            title1.animate()
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(650L)
                .setInterpolator(BounceInterpolator())
                .start()

            title2.animate()
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(180L)
                .setDuration(700L)
                .setInterpolator(BounceInterpolator())
                .withEndAction {
                    if (!isFinishing && !isDestroyed && !splashDestroyed) {
                        onComplete()
                    }
                }
                .start()
        }
    }

    private fun checkSplashCompletion() {
        if (
            navigationStarted ||
            !assetsLoaded ||
            !animationFinished ||
            !minimumTimeElapsed ||
            isFinishing ||
            isDestroyed ||
            splashDestroyed
        ) {
            return
        }

        navigationStarted = true

        startActivity(Intent(this, MainMenuActivity::class.java))
        finish()
    }

    override fun onDestroy() {
        splashDestroyed = true

        handler.removeCallbacksAndMessages(null)

        findViewById<ImageView?>(R.id.title1)?.animate()?.cancel()
        findViewById<ImageView?>(R.id.title2)?.animate()?.cancel()

        super.onDestroy()
    }
}
