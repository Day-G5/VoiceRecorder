package com.dextral.recorder.ads

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterstitialPolicyTest {
    private val policy = InterstitialPolicy(3)

    @Test fun onlyAfterThirdSavedRecording() {
        assertFalse(policy.canShow(2, recording = false, adsRemoved = false))
        assertTrue(policy.canShow(3, recording = false, adsRemoved = false))
    }

    @Test fun neverWhileRecordingOrWhenAdsRemoved() {
        assertFalse(policy.canShow(9, recording = true, adsRemoved = false))
        assertFalse(policy.canShow(9, recording = false, adsRemoved = true))
    }
}
