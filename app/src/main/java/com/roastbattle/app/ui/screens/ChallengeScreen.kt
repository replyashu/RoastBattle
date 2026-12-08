package com.roastbattle.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roastbattle.app.R
import com.roastbattle.app.RoastBattleApplication
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.BattleRepository
import com.roastbattle.app.battle.LocalBattles
import com.roastbattle.app.battle.Links
import com.roastbattle.app.battle.Mode
import com.roastbattle.app.battle.Roast
import com.roastbattle.app.battle.Side
import com.roastbattle.app.i18n.Settings
import com.roastbattle.app.judge.MouthShape
import com.roastbattle.app.share.Sharer
import com.roastbattle.app.telemetry.Telemetry
import com.roastbattle.app.ui.components.ErrorBox
import com.roastbattle.app.ui.components.JudgePanel
import com.roastbattle.app.ui.components.RoastInput
import com.roastbattle.app.ui.components.TopBar
import com.roastbattle.app.ui.theme.Gold
import com.roastbattle.app.ui.theme.Panel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Send a challenge: name the friend, roast first, get a link/code to share. */
@Composable
fun ChallengeScreen(rematchName: String?, onBack: () -> Unit, onDone: (String) -> Unit) {
    val context = LocalContext.current
    val settings = (context.applicationContext as RoastBattleApplication).settings
    val scope = rememberCoroutineScope()
    var friend by remember { mutableStateOf(rematchName.orEmpty()) }
    var language by remember { mutableStateOf(settings.battleLanguage) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // Keep the created challenge across rotation: its code is saved, the battle is reloaded from history.
    var createdId by rememberSaveable { mutableStateOf<String?>(null) }
    var autoShared by rememberSaveable { mutableStateOf(false) }
    var created by remember { mutableStateOf(createdId?.let { LocalBattles.find(context, it) }) }
    val errOffline = stringResource(R.string.err_offline)
    val gate = com.roastbattle.app.ui.components.rememberBattleGate()

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.challenge_title), onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val done = created
            if (done == null) {
                OutlinedTextField(
                    value = friend,
                    onValueChange = { friend = it.take(Settings.MAX_NAME) },
                    label = { Text(stringResource(R.string.friend_name)) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                BattleLanguagePicker(language, onPick = { language = it; settings.battleLanguage = it })
                val target = Settings.cleanName(friend).ifBlank { stringResource(R.string.a_friend) }
                RoastInput(
                    language = language,
                    label = stringResource(R.string.your_roast_at, target),
                    busy = busy,
                    ideas = com.roastbattle.app.ui.components.IdeaRequest(opponent = target),
                    onSubmit = { text -> gate.start(context) {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                val battle = Battle(
                                    id = "",
                                    mode = Mode.CHALLENGE,
                                    language = language,
                                    nameA = settings.myName.ifBlank { "?" },
                                    nameB = Settings.cleanName(friend),
                                    roasts = listOf(Roast(Side.A, text, 1)),
                                )
                                created = BattleRepository.createChallenge(context, battle).also { createdId = it.id }
                                Telemetry.event("challenge_created", "lang" to language.code)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Telemetry.recordError(e)
                                error = errOffline
                            } finally {
                                busy = false
                            }
                        }
                    } },
                )
                error?.let { ErrorBox(it) }
            } else {
                // Open WhatsApp right away: sending is the whole point. The button below sends again.
                LaunchedEffect(done.id) {
                    if (!autoShared) {
                        autoShared = true
                        shareChallenge(context, done)
                    }
                }
                JudgePanel(mouth = MouthShape.WIDE, caption = stringResource(R.string.challenge_ready), sizeFraction = 0.45f)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Panel)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.challenge_code_label), style = MaterialTheme.typography.labelLarge)
                    Text(done.id, fontSize = 40.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp, color = Gold)
                }
                Button(
                    onClick = { shareChallenge(context, done) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366), contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.send_whatsapp), fontWeight = FontWeight.Bold)
                }
                Text(
                    stringResource(R.string.waiting_body, done.nameB.ifBlank { stringResource(R.string.a_friend) }),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { onDone(done.id) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) }
            }
        }
    }
}

fun shareChallenge(context: android.content.Context, battle: Battle) {
    val message = context.getString(R.string.challenge_message, battle.nameA, Links.challenge(battle.id), battle.id)
    Sharer.shareText(context, message)
    Telemetry.event("challenge_shared")
}
