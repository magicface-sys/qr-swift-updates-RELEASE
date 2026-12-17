package com.example.data.ads

import android.os.SystemClock

/**
 * Pure timing rules for ads, kept free of the AdMob SDK so they are easy to unit test.
 *
 * - Interstitial pop-ups: at most one every [interstitialIntervalMs] (default 2 minutes), never in the
 *   first [firstAdDelayMs] after launch (default 60 seconds), so an ad never greets the user on app open.
 * - Rewarded video: one watched video unlocks bulk generation for [rewardGraceMs] (default 10 minutes).
 * - Any full-screen ad that was shown (interstitial or rewarded) resets the interstitial timer, so two
 *   ads never appear back to back.
 */
class AdPolicy(
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val interstitialIntervalMs: Long = 2 * 60_000L,
    private val firstAdDelayMs: Long = 60_000L,
    private val rewardGraceMs: Long = 10 * 60_000L
) {
    private val startedAt: Long = clock()
    private var lastAdShownAt: Long? = null
    private var rewardUnlockedAt: Long? = null

    @Synchronized
    fun canShowInterstitial(): Boolean {
        val now = clock()
        if (now - startedAt < firstAdDelayMs) return false
        val last = lastAdShownAt ?: return true
        return now - last >= interstitialIntervalMs
    }

    @Synchronized
    fun markAdShown() {
        lastAdShownAt = clock()
    }

    @Synchronized
    fun grantReward() {
        rewardUnlockedAt = clock()
    }

    @Synchronized
    fun isRewardActive(): Boolean {
        val unlocked = rewardUnlockedAt ?: return false
        return clock() - unlocked < rewardGraceMs
    }
}
