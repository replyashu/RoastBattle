package com.roastbattle.app.ui.screens

import com.roastbattle.app.ui.components.findActivity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.roastbattle.app.BuildConfig
import com.roastbattle.app.R
import com.roastbattle.app.RoastBattleApplication
import com.roastbattle.app.i18n.AppLanguage
import com.roastbattle.app.i18n.Settings
import com.roastbattle.app.i18n.UiLanguage
import com.roastbattle.app.safety.Blocked
import com.roastbattle.app.telemetry.Telemetry
import com.roastbattle.app.ui.components.TopBar

@Composable
fun SettingsScreen(onBack: () -> Unit, onRules: () -> Unit) {
    val context = LocalContext.current
    val settings = (context.applicationContext as RoastBattleApplication).settings
    val uiLanguage = remember { UiLanguage.current() }
    var name by remember { mutableStateOf(settings.myName) }
    var battleLanguage by remember { mutableStateOf(settings.battleLanguage) }
    var telemetryOn by remember { mutableStateOf(Telemetry.isEnabled(context)) }
    var blocked by remember { mutableIntStateOf(Blocked.count(context)) }
    var showPro by remember { mutableStateOf(false) }
    if (showPro) com.roastbattle.app.ui.components.ProDialog(onDismiss = { showPro = false })

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.settings), onBack)
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(Settings.MAX_NAME)
                        settings.myName = name
                    },
                    label = { Text(stringResource(R.string.your_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            item { Header(stringResource(R.string.settings_battle_language)) }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    BattleLanguagePicker(battleLanguage, onPick = {
                        battleLanguage = it
                        settings.battleLanguage = it
                    })
                }
            }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
            item { LinkRow(stringResource(R.string.pro_name)) { showPro = true } }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
            item { Header(stringResource(R.string.settings_app_language)) }
            item { LanguageRow(stringResource(R.string.language_system), uiLanguage == null) { UiLanguage.set(null) } }
            items(AppLanguage.entries) { lang -> LanguageRow(lang.autonym, uiLanguage == lang) { UiLanguage.set(lang) } }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
            item { Header(stringResource(R.string.settings_privacy)) }
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = telemetryOn, role = Role.Switch) {
                            telemetryOn = it
                            Telemetry.setEnabled(context, it)
                        }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_analytics), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.settings_analytics_hint), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = telemetryOn, onCheckedChange = null)
                }
            }
            if (com.roastbattle.app.ads.RewardedAds.privacyOptionsRequired(context)) {
                item {
                    LinkRow(stringResource(R.string.privacy_ad_choices)) {
                        context.findActivity()?.let { com.roastbattle.app.ads.RewardedAds.showPrivacyOptions(it) }
                    }
                }
            }
            item { LinkRow(stringResource(R.string.settings_rules), onRules) }
            if (BuildConfig.PRIVACY_URL.isNotBlank()) {
                item {
                    LinkRow(stringResource(R.string.settings_privacy_policy)) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL))) }
                    }
                }
            }
            if (blocked > 0) {
                item {
                    LinkRow(stringResource(R.string.settings_unblock, blocked)) {
                        Blocked.clear(context)
                        blocked = 0
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun LinkRow(title: String, onClick: () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    )
}

@Composable
private fun LanguageRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
    }
}
