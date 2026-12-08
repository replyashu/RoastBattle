package com.roastbattle.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FirebaseFirestoreException
import com.roastbattle.app.R
import com.roastbattle.app.RoastBattleApplication
import com.roastbattle.app.ai.AiResult
import com.roastbattle.app.ai.RoastAi
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.BattleRepository
import com.roastbattle.app.battle.LocalBattles
import com.roastbattle.app.battle.Roast
import com.roastbattle.app.battle.Side
import com.roastbattle.app.i18n.Settings
import com.roastbattle.app.judge.JudgeVoice
import com.roastbattle.app.judge.MouthShape
import com.roastbattle.app.safety.Blocked
import com.roastbattle.app.safety.Reports
import com.roastbattle.app.telemetry.Telemetry
import com.roastbattle.app.ui.components.ErrorBox
import com.roastbattle.app.ui.components.JudgePanel
import com.roastbattle.app.ui.components.ReportDialog
import com.roastbattle.app.ui.components.RoastCard
import com.roastbattle.app.ui.components.RoastInput
import com.roastbattle.app.ui.components.TopBar
import com.roastbattle.app.ui.components.VerdictView
import com.roastbattle.app.ui.components.aiErrorText
import com.roastbattle.app.ui.components.shareVerdict
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface Load {
    data object Loading : Load
    data object NotFound : Load
    data object Failed : Load
    data class Ready(val battle: Battle) : Load
}

/**
 * A challenge by code. Depending on who opens it:
 * - the sender, before the reply: waiting, with "send again"
 * - anyone else, before the reply: the roast to answer, then the AI judges and the verdict is saved for both
 * - after the reply: the verdict
 */
@Composable
fun BattleScreen(code: String, onBack: () -> Unit, onRematch: (String) -> Unit) {
    val context = LocalContext.current
    val settings = (context.applicationContext as RoastBattleApplication).settings
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<Load>(Load.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    var reportIncoming by remember { mutableStateOf(false) }

    LaunchedEffect(code, reload) {
        state = Load.Loading
        state = try {
            val b = BattleRepository.load(code)
            if (b == null) Load.NotFound else {
                if (b.isJudged || BattleRepository.mySide(b) != null) LocalBattles.save(context, b)
                Load.Ready(b)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Offline or timed out: show the copy on this phone if there is one.
            LocalBattles.find(context, code)?.let { Load.Ready(it) } ?: Load.Failed
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.app_name), onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val s = state) {
                Load.Loading -> {
                    JudgePanel(mouth = MouthShape.REST, caption = stringResource(R.string.battle_loading), busy = true)
                }
                Load.NotFound -> ErrorBox(stringResource(R.string.battle_not_found))
                Load.Failed -> ErrorBox(stringResource(R.string.err_offline), onRetry = { reload++ })
                is Load.Ready -> {
                    val b = s.battle
                    val mySide = BattleRepository.mySide(b)
                    when {
                        b.isJudged -> VerdictView(
                            battle = b,
                            onShare = { scope.launch { shareVerdict(context, b) } },
                            onRematch = {
                                val opponent = when (mySide) {
                                    Side.A -> b.nameB
                                    Side.B -> b.nameA
                                    null -> ""
                                }
                                onRematch(opponent)
                            },
                            // In the battle: report the other player. Just viewing someone else's battle: either.
                            reportPlayers = mySide?.let { listOf(it.other) } ?: listOf(Side.A, Side.B),
                        )
                        mySide == Side.A -> Waiting(b)
                        Blocked.isBlocked(context, b.uidA) -> ErrorBox(stringResource(R.string.blocked_battle))
                        else -> Answer(
                            battle = b,
                            myName = settings.myName,
                            onReport = { reportIncoming = true },
                            onAnswered = { state = Load.Ready(it) },
                            onTaken = { reload++ },
                        )
                    }
                }
            }
        }
    }

    if (reportIncoming) {
        ReportDialog(
            onDismiss = { reportIncoming = false },
            onReport = { reason ->
                reportIncoming = false
                val b = (state as? Load.Ready)?.battle ?: return@ReportDialog
                // Reporting the challenger also blocks them; the report is sent even after we leave.
                Reports.send(context, b, Side.A.name, reason, b.roasts.first().text)
                onBack()
            },
        )
    }
}

@Composable
private fun Waiting(b: Battle) {
    val context = LocalContext.current
    JudgePanel(mouth = MouthShape.REST, caption = stringResource(R.string.history_waiting, b.nameB.ifBlank { stringResource(R.string.a_friend) }))
    RoastCard(name = b.nameA, text = b.roasts.first().text)
    Text(
        stringResource(R.string.waiting_body, b.nameB.ifBlank { stringResource(R.string.a_friend) }),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(onClick = { shareChallenge(context, b) }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.send_whatsapp))
    }
}

/** The friend's side: hear the roast, roast back, and the judge decides. */
@Composable
private fun Answer(battle: Battle, myName: String, onReport: () -> Unit, onAnswered: (Battle) -> Unit, onTaken: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voice = remember { JudgeVoice(context) }
    DisposableEffect(Unit) { onDispose { voice.release() } }
    var name by remember { mutableStateOf(myName) }
    var judging by remember { mutableStateOf(false) }
    var errorResult by remember { mutableStateOf<AiResult<*>?>(null) }
    var takenOrOffline by remember { mutableStateOf<String?>(null) }
    val taken = stringResource(R.string.already_answered)
    val offline = stringResource(R.string.err_offline)
    val settings = (context.applicationContext as RoastBattleApplication).settings
    val roastA = battle.roasts.first()
    val intro = stringResource(R.string.judge_reads, battle.nameA)

    LaunchedEffect(battle.id) { voice.say("$intro ${roastA.text}", battle.language) }

    JudgePanel(
        mouth = voice.mouth,
        caption = if (judging) stringResource(R.string.judging) else stringResource(R.string.incoming_title, battle.nameA),
        busy = judging,
    )
    RoastCard(name = battle.nameA, text = roastA.text, highlight = true)
    Row2(
        onHear = { scope.launch { voice.say(roastA.text, battle.language) } },
        hearEnabled = !voice.speaking,
        onReport = onReport,
    )
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(Settings.MAX_NAME) },
        label = { Text(stringResource(R.string.your_name)) },
        singleLine = true,
        enabled = !judging,
        modifier = Modifier.fillMaxWidth(),
    )
    RoastInput(
        language = battle.language,
        label = stringResource(R.string.your_comeback),
        busy = judging,
        ideas = com.roastbattle.app.ui.components.IdeaRequest(opponent = battle.nameA, theirLastRoast = roastA.text),
        onSubmit = { text ->
            val nameB = Settings.cleanName(name).ifBlank { "?" }
            if (settings.myName.isBlank()) settings.myName = nameB
            judging = true
            errorResult = null
            takenOrOffline = null
            scope.launch {
                val roastB = Roast(Side.B, text, 1)
                val draft = battle.copy(nameB = nameB, roasts = battle.roasts + roastB)
                try {
                    when (val result = RoastAi.judge(context, draft)) {
                        is AiResult.Ok -> try {
                            val saved = BattleRepository.answer(context, battle, nameB, roastB, result.value)
                            Telemetry.event("challenge_answered", "lang" to battle.language.code, "foul" to result.value.foul.name)
                            onAnswered(saved)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: FirebaseFirestoreException) {
                            // Refused: usually someone answered first. Reload to find out (shows their verdict if so).
                            val fresh = runCatching { BattleRepository.load(battle.id) }.getOrNull()
                            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && fresh?.isJudged == true) {
                                takenOrOffline = taken
                                onTaken()
                            } else {
                                Telemetry.recordError(e)
                                takenOrOffline = offline
                            }
                        } catch (e: Exception) {
                            Telemetry.recordError(e)
                            takenOrOffline = offline
                        }
                        else -> errorResult = result
                    }
                } finally {
                    judging = false
                }
            }
        },
    )
    errorResult?.let { ErrorBox(aiErrorText(it)) }
    takenOrOffline?.let { ErrorBox(it) }
    if (judging) CircularProgressIndicator()
}

@Composable
private fun Row2(onHear: () -> Unit, hearEnabled: Boolean, onReport: () -> Unit) {
    androidx.compose.foundation.layout.Row {
        TextButton(onClick = onHear, enabled = hearEnabled) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.hear_it))
        }
        TextButton(onClick = onReport) {
            Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.report), fontWeight = FontWeight.Normal)
        }
    }
}
