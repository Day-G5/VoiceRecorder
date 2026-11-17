package com.dextral.recorder

import android.app.Application
import android.content.Context
import com.dextral.recorder.ads.AdsManager
import com.dextral.recorder.billing.BillingManager
import com.dextral.recorder.data.Prefs
import com.dextral.recorder.data.RecordingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual DI container: everything is created lazily, once. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val prefs: Prefs by lazy { Prefs(appContext) }
    val repo: RecordingsRepository by lazy { RecordingsRepository(appContext, prefs) }
    val billing: BillingManager by lazy { BillingManager(appContext) }
    val ads: AdsManager by lazy { AdsManager(appContext) { billing.adsRemoved.value } }
}

class RecorderApp : Application() {
    lateinit var container: AppContainer
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // A fresh process has no live recording, so leftover ".part" files are interrupted ones. Part files the service is
        // writing right now are registered in the repository and skipped.
        scope.launch {
            container.repo.recover()
            container.repo.refresh()
        }
    }
}
