package com.roastbattle.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.roastbattle.app.R
import com.roastbattle.app.RoastBattleApplication
import com.roastbattle.app.i18n.Settings
import com.roastbattle.app.judge.MouthShape
import com.roastbattle.app.telemetry.Telemetry
import com.roastbattle.app.ui.components.JudgePanel
import com.roastbattle.app.ui.theme.Panel

/** First launch (and Settings > House rules): the rules, the player's name and battle language. */
@Composable
fun RulesScreen(onDone: () -> Unit, showSetup: Boolean = true) {
    val settings = (LocalContext.current.applicationContext as RoastBattleApplication).settings
    var name by remember { mutableStateOf(settings.myName) }
    var language by remember { mutableStateOf(settings.battleLanguage) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        JudgePanel(mouth = MouthShape.OPEN, sizeFraction = 0.45f)
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.tagline), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Panel)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.rules_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Rule(Icons.Filled.CheckCircle, stringResource(R.string.rules_1), MaterialTheme.colorScheme.secondary)
            Rule(Icons.Filled.Block, stringResource(R.string.rules_2), MaterialTheme.colorScheme.error)
            Rule(Icons.Filled.Block, stringResource(R.string.rules_3), MaterialTheme.colorScheme.error)
            Rule(Icons.Filled.Info, stringResource(R.string.rules_4), MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (showSetup) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(Settings.MAX_NAME) },
                label = { Text(stringResource(R.string.your_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.battle_language), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
            BattleLanguagePicker(language, onPick = { language = it })
        }

        Button(
            onClick = {
                if (showSetup) {
                    settings.myName = name
                    settings.battleLanguage = language
                    settings.rulesAccepted = true
                    Telemetry.event("rules_accepted", "lang" to language.code)
                }
                onDone()
            },
            enabled = !showSetup || Settings.cleanName(name).isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (showSetup) R.string.rules_accept else R.string.back), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Rule(icon: ImageVector, text: String, tint: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp).padding(top = 2.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp))
    }
}
