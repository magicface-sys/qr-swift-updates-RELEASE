package com.example

import com.example.data.ads.AdPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdPolicyTest {

    private class FakeClock(var now: Long = 0L) {
        val read: () -> Long = { now }
    }

    private val minute = 60_000L

    @Test
    fun interstitial_neverInFirstMinuteAfterLaunch() {
        val clock = FakeClock()
        val policy = AdPolicy(clock = clock.read)
        assertFalse(policy.canShowInterstitial())
        clock.now = 59_999L
        assertFalse(policy.canShowInterstitial())
        clock.now = minute
        assertTrue(policy.canShowInterstitial())
    }

    @Test
    fun interstitial_atMostOnceEveryTwoMinutes() {
        val clock = FakeClock()
        val policy = AdPolicy(clock = clock.read)
        clock.now = 5 * minute
        assertTrue(policy.canShowInterstitial())
        policy.markAdShown()
        clock.now += minute
        assertFalse(policy.canShowInterstitial())
        clock.now += minute - 1
        assertFalse(policy.canShowInterstitial())
        clock.now += 1
        assertTrue(policy.canShowInterstitial())
    }

    @Test
    fun rewardedVideo_resetsInterstitialTimer_soAdsNeverStack() {
        val clock = FakeClock()
        val policy = AdPolicy(clock = clock.read)
        clock.now = 10 * minute
        policy.markAdShown() // rewarded video was just shown
        assertFalse(policy.canShowInterstitial())
    }

    @Test
    fun reward_unlocksBulkForTenMinutesOnly() {
        val clock = FakeClock()
        val policy = AdPolicy(clock = clock.read)
        assertFalse(policy.isRewardActive())
        clock.now = 3 * minute
        policy.grantReward()
        assertTrue(policy.isRewardActive())
        clock.now += 10 * minute - 1
        assertTrue(policy.isRewardActive())
        clock.now += 1
        assertFalse(policy.isRewardActive())
    }
}
