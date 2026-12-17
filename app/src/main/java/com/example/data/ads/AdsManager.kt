package com.example.data.ads

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * AdMob wrapper: user consent (UMP), preloading and showing ads.
 *
 * Safe by design: nothing here ever blocks the user. If the SDK is not initialised (no consent,
 * offline, unit tests) or no ad is loaded, callers simply skip the ad.
 */
class AdsManager(
    private val application: Application,
    private val policy: AdPolicy = AdPolicy()
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var consentInformation: ConsentInformation? = null
    private var sdkStarted = false

    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
    private var rewarded: RewardedAd? = null
    private var loadingRewarded = false

    private val _privacyOptionsRequired = MutableStateFlow(false)

    /** True when the user is in a region where a "Privacy options" entry must be offered (e.g. EEA/UK). */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired

    /** Call once from the main activity. Asks for consent if required, then starts AdMob. */
    fun initialize(activity: Activity) {
        // Never start consent or ad SDKs inside Robolectric unit tests.
        if (android.os.Build.FINGERPRINT == "robolectric") return
        runCatching {
            val info = UserMessagingPlatform.getConsentInformation(activity)
            consentInformation = info
            info.requestConsentInfoUpdate(
                activity,
                ConsentRequestParameters.Builder().build(),
                {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                        onConsentResolved(info)
                    }
                },
                { onConsentResolved(info) }
            )
            // Consent from an earlier session may already allow ads: do not wait for the network.
            if (info.canRequestAds()) startSdk()
        }
    }

    private fun onConsentResolved(info: ConsentInformation) {
        _privacyOptionsRequired.value =
            info.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        if (info.canRequestAds()) startSdk()
    }

    private fun startSdk() {
        synchronized(this) {
            if (sdkStarted) return
            sdkStarted = true
        }
        // Initialise off the main thread to avoid start-up jank, then preload on the main thread.
        ioScope.launch {
            runCatching {
                MobileAds.initialize(application) {
                    mainHandler.post {
                        loadInterstitial()
                        loadRewarded()
                    }
                }
            }.onFailure { synchronized(this@AdsManager) { sdkStarted = false } }
        }
    }

    fun showPrivacyOptionsForm(activity: Activity) {
        runCatching {
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { /* nothing to do on close */ }
        }
    }

    // ---------------------------------------------------------------- interstitial pop-ups

    private fun loadInterstitial() {
        if (!sdkStarted || loadingInterstitial || interstitial != null) return
        loadingInterstitial = true
        runCatching {
            InterstitialAd.load(
                application,
                BuildConfig.ADMOB_INTERSTITIAL_ID,
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitial = ad
                        loadingInterstitial = false
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        interstitial = null
                        loadingInterstitial = false
                    }
                }
            )
        }.onFailure { loadingInterstitial = false }
    }

    /**
     * Shows a pop-up ad if one is ready and the frequency rules allow it.
     * Call only at natural breaks (a screen change), never while the camera or a task is active.
     */
    fun maybeShowInterstitial(activity: Activity): Boolean {
        val ad = interstitial ?: run { loadInterstitial(); return false }
        if (!policy.canShowInterstitial()) return false
        interstitial = null
        policy.markAdShown()
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = loadInterstitial()
            override fun onAdFailedToShowFullScreenContent(error: AdError) = loadInterstitial()
        }
        return runCatching { ad.show(activity); true }.getOrDefault(false)
    }

    // ---------------------------------------------------------------- rewarded video (bulk QR)

    private fun loadRewarded() {
        if (!sdkStarted || loadingRewarded || rewarded != null) return
        loadingRewarded = true
        runCatching {
            RewardedAd.load(
                application,
                BuildConfig.ADMOB_REWARDED_ID,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewarded = ad
                        loadingRewarded = false
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        rewarded = null
                        loadingRewarded = false
                    }
                }
            )
        }.onFailure { loadingRewarded = false }
    }

    /**
     * Runs [onProceed] once the user has earned the reward (watched the full video).
     *
     * - A reward earned in the last 10 minutes still counts, so repeated bulk runs are not nagged.
     * - If no ad is available (offline, no fill, consent declined) the action proceeds anyway:
     *   a missing ad must never block the user.
     * - If the user closes the video early, [onNotCompleted] runs and the action does not.
     */
    fun runWithRewardedAd(activity: Activity, onProceed: () -> Unit, onNotCompleted: () -> Unit) {
        if (policy.isRewardActive()) {
            onProceed()
            return
        }
        val ad = rewarded
        if (ad == null) {
            loadRewarded()
            onProceed()
            return
        }
        rewarded = null
        policy.markAdShown()
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                loadRewarded()
                if (earned) {
                    policy.grantReward()
                    onProceed()
                } else {
                    onNotCompleted()
                }
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                loadRewarded()
                onProceed()
            }
        }
        val shown = runCatching { ad.show(activity) { earned = true } }.isSuccess
        if (!shown) onProceed()
    }
}

/** Finds the hosting Activity of a Compose/Context chain, or null (for example in unit tests). */
tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
