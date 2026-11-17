package com.dextral.recorder.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dextral.recorder.AppContainer
import com.dextral.recorder.BuildConfig
import com.dextral.recorder.MainActivity

@Composable
fun SettingsScreen(c: AppContainer, activity: MainActivity) {
    val removed by c.billing.adsRemoved.collectAsState()
    val price by c.billing.price.collectAsState()
    val privacyRequired by c.ads.privacyOptionsRequired.collectAsState()

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Header("Ads")
        if (removed) Text("Ads removed. Thank you!") else ClickRow(if (price != null) "Remove ads ($price)" else "Remove ads") { c.billing.purchase(activity) }
        ClickRow("Restore purchase") { c.billing.start() }
        if (privacyRequired) ClickRow("Privacy and ad choices") { c.ads.showPrivacyOptions(activity) }

        Header("Reliable recording")
        Text(
            "Some phones (Oppo, Xiaomi, Huawei, Vivo...) stop background apps aggressively. If a recording ever stops with the screen off, " +
                "exclude this app from battery optimisation and allow auto-start / background activity.",
            style = MaterialTheme.typography.bodySmall,
        )
        ClickRow("Open battery optimisation settings") {
            runCatching { activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        Text("Unfinished recordings are recovered automatically the next time the app opens.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))

        Header("About")
        ClickRow("Privacy policy") { runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_POLICY_URL))) } }
        Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        Text("Recordings are stored only on this device.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Header(t: String) =
    Text(t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))

@Composable
private fun ClickRow(label: String, onClick: () -> Unit) {
    Text(label, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp))
    HorizontalDivider()
}
