package com.dextral.recorder.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.dextral.recorder.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/** Interstitial cap: after every [everyN]th saved recording, never while recording, never when ads are removed. */
class InterstitialPolicy(private val everyN: Int = 3) {
    fun canShow(savedSinceAd: Int, recording: Boolean, adsRemoved: Boolean): Boolean =
        !recording && !adsRemoved && savedSinceAd >= everyN
}

/**
 * Consent (UMP), AdMob initialisation and the interstitial. Does nothing while ads are removed.
 *
 * Testing consent in the EU: put your device's hashed id (logcat prints "addTestDeviceHashedId(...)" when the
 * consent SDK runs) into [debugTestDeviceId] in a DEBUG build only. Debug builds use Google's test ad units.
 */
class AdsManager(
    context: Context,
    private val adsRemoved: () -> Boolean,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("ads", Context.MODE_PRIVATE)
    private val policy = InterstitialPolicy(3)
    private val initStarted = AtomicBoolean(false)
    private val consentInfo: ConsentInformation = UserMessagingPlatform.getConsentInformation(appContext)

    private val _ready = MutableStateFlow(false)

    /** True once consent allows ad requests and MobileAds is initialised. Banners wait for this. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)

    /** True when the user must be able to reopen the consent form (shown as a Settings row). */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private var interstitial: InterstitialAd? = null
    private var loading = false

    /** Debug-only: hashed id of a test device for forcing the consent form. Leave null in release. */
    private val debugTestDeviceId: String? = null

    /** Call from MainActivity.onCreate. Gathers consent, then initialises ads. Idempotent. */
    fun start(activity: Activity) {
        val params = ConsentRequestParameters.Builder().apply {
            val testId = debugTestDeviceId
            if (BuildConfig.DEBUG && testId != null) {
                setConsentDebugSettings(ConsentDebugSettings.Builder(appContext).addTestDeviceHashedId(testId).build())
            }
        }.build()
        consentInfo.requestConsentInfoUpdate(
            activity, params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                    if (error != null) Log.w(TAG, "consent form: ${error.message}")
                    onConsentResolved()
                }
            },
            { error ->
                Log.w(TAG, "consent update: ${error.message}")
                onConsentResolved()
            },
        )
        // Consent gathered in an earlier session allows immediate init.
        onConsentResolved()
    }

    private fun onConsentResolved() {
        _privacyOptionsRequired.value =
            consentInfo.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        if (consentInfo.canRequestAds()) initialize()
    }

    /** Reopens the consent / privacy-choices form (Settings). */
    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) Log.w(TAG, "privacy options: ${error.message}")
            onConsentResolved()
        }
    }

    private fun initialize() {
        if (!initStarted.compareAndSet(false, true)) return
        Thread {
            MobileAds.initialize(appContext) {
                _ready.value = true
                if (!adsRemoved()) loadInterstitial()
            }
        }.start()
    }

    private fun loadInterstitial() {
        if (!_ready.value || loading || interstitial != null || adsRemoved()) return
        loading = true
        InterstitialAd.load(
            appContext, BuildConfig.AD_INTERSTITIAL_ID, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    loading = false
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading = false
                    interstitial = null
                }
            },
        )
    }

    /** Counts one saved recording (called by the recorder service when a recording is finished). */
    fun countSavedRecording() {
        synchronized(prefs) { prefs.edit().putInt(KEY_SAVED, prefs.getInt(KEY_SAVED, 0) + 1).apply() }
    }

    /**
     * Call on the main thread while the app is on screen after a recording was saved. Shows an interstitial only if the
     * cap allows it and no recording is active; otherwise does nothing.
     */
    fun maybeShowInterstitial(activity: Activity, recordingActive: Boolean) {
        val saved = prefs.getInt(KEY_SAVED, 0)
        val ad = interstitial
        if (!policy.canShow(saved, recordingActive, adsRemoved())) {
            if (saved >= 3 && ad == null) loadInterstitial()
            return
        }
        if (ad == null) { loadInterstitial(); return }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = loadInterstitial()
            override fun onAdFailedToShowFullScreenContent(error: AdError) = loadInterstitial()
        }
        prefs.edit().putInt(KEY_SAVED, 0).apply()
        interstitial = null
        ad.show(activity)
    }

    private companion object {
        const val TAG = "AdsManager"
        const val KEY_SAVED = "saved_since_ad"
    }
}
