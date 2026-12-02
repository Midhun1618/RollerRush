
package com.voxcom.rollerrush.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

class RewardedAdManager(context: Context) {

    private val appContext = context.applicationContext

    private var cachedAd: RewardedAd? = null
    private var isLoading = false
    private var isShowing = false
    private var sdkReady = false
    private var loadedAt = 0L

    private data class ShowRequest(
        val activity: Activity,
        val canShow: () -> Boolean,
        val onReward: () -> Unit,
        val onDismissed: () -> Unit,
        val onUnavailable: (String) -> Unit
    )

    private var pendingShow: ShowRequest? = null

    fun onSdkInitialized() {
        sdkReady = true
        preload()
    }

    private fun isRequestValid(request: ShowRequest): Boolean {
        return try {
            !request.activity.isFinishing &&
                    !request.activity.isDestroyed &&
                    request.canShow()
        } catch (_: Exception) {
            false
        }
    }

    private fun discardExpiredAd() {
        if (
            cachedAd != null &&
            SystemClock.elapsedRealtime() - loadedAt >= MAX_CACHE_AGE_MS
        ) {
            cachedAd = null
            loadedAt = 0L
        }
    }

    /**
     * Preloads one rewarded ad and keeps it ready for either Activity.
     */
    fun preload() {
        if (!sdkReady || isLoading || isShowing) return

        discardExpiredAd()

        if (cachedAd != null) return

        isLoading = true

        Log.d(TAG, "Loading rewarded ad...")

        RewardedAd.load(
            appContext,
            REWARDED_AD_UNIT_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {

                override fun onAdLoaded(ad: RewardedAd) {
                    isLoading = false

                    cachedAd = ad
                    loadedAt = SystemClock.elapsedRealtime()

                    Log.d(TAG, "Rewarded ad ready!")

                    val request = pendingShow

                    if (request != null) {
                        pendingShow = null

                        if (isRequestValid(request)) {
                            cachedAd = null
                            loadedAt = 0L

                            showLoadedAd(ad, request)
                        }
                    }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    isLoading = false

                    Log.e(TAG, "Rewarded ad failed: ${error.message}")

                    val request = pendingShow
                    pendingShow = null

                    if (
                        request != null &&
                        isRequestValid(request)
                    ) {
                        request.onUnavailable(error.message)
                    }
                }
            }
        )
    }

    /**
     * Uses the cached ad immediately.
     * If loading is still in progress, waits for the current request.
     */
    fun show(
        activity: Activity,
        canShow: () -> Boolean = { true },
        onReward: () -> Unit,
        onDismissed: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        val request = ShowRequest(
            activity,
            canShow,
            onReward,
            onDismissed,
            onUnavailable
        )

        if (!isRequestValid(request)) return

        if (isShowing) {
            onUnavailable("A rewarded ad is already showing.")
            return
        }

        // Remove an obsolete pending request if its dialog was closed.
        pendingShow?.let {
            if (!isRequestValid(it)) {
                pendingShow = null
            }
        }

        if (pendingShow != null) {
            onUnavailable("A rewarded ad is already being prepared.")
            return
        }

        discardExpiredAd()

        val ad = cachedAd

        if (ad != null) {
            cachedAd = null
            loadedAt = 0L

            showLoadedAd(ad, request)
        } else {
            pendingShow = request
            preload()
        }
    }

    private fun showLoadedAd(
        ad: RewardedAd,
        request: ShowRequest
    ) {
        if (!isRequestValid(request)) {
            cachedAd = ad
            loadedAt = SystemClock.elapsedRealtime()
            return
        }

        isShowing = true

        ad.fullScreenContentCallback =
            object : FullScreenContentCallback() {

                override fun onAdDismissedFullScreenContent() {
                    isShowing = false

                    if (isRequestValid(request)) {
                        request.onDismissed()
                    }

                    // Prepare the next ad automatically.
                    preload()
                }

                override fun onAdFailedToShowFullScreenContent(
                    error: AdError
                ) {
                    isShowing = false

                    if (isRequestValid(request)) {
                        request.onUnavailable(error.message)
                    }

                    preload()
                }
            }

        try {
            ad.show(request.activity) {
                // Google confirms the reward here.
                request.onReward()
            }
        } catch (error: Exception) {
            isShowing = false

            if (isRequestValid(request)) {
                request.onUnavailable(
                    error.message ?: "Unable to show rewarded ad."
                )
            }

            preload()
        }
    }

    companion object {
        private const val TAG = "RollerRushAds"

        private const val REWARDED_AD_UNIT_ID =
            "ca-app-pub-5608962073439724/8749680876"

        // Refresh cached ads before Google's one-hour expiry.
        private const val MAX_CACHE_AGE_MS =
            55 * 60 * 1000L
    }
}
