package com.roastbattle.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.roastbattle.app.R
import com.roastbattle.app.RoastBattleApplication
import com.roastbattle.app.ai.AiResult
import com.roastbattle.app.ai.RoastAi
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.LocalBattles
import com.roastbattle.app.battle.Mode
import com.roastbattle.app.battle.Roast
import com.roastbattle.app.battle.RoastbotLevel
import com.roastbattle.app.battle.Side
import com.roastbattle.app.i18n.Settings
import com.roastbattle.app.judge.JudgeVoice
import com.roastbattle.app.judge.MouthShape
import com.roastbattle.app.telemetry.Telemetry
import com.roastbattle.app.ui.components.ErrorBox
import com.roastbattle.app.ui.components.ReportButton
import com.roastbattle.app.ui.components.ReportDialog
import com.roastbattle.app.safety.Reports
import com.roastbattle.app.ui.components.JudgePanel
import com.roastbattle.app.ui.components.RoastCard
import com.roastbattle.app.ui.components.RoastInput
import com.roastbattle.app.ui.components.TopBar
import com.roastbattle.app.ui.components.VerdictView
import com.roastbattle.app.ui.components.aiErrorText
import com.roastbattle.app.ui.components.BattlesLeft
import com.roastbattle.app.ui.components.rememberBattleGate
import com.roastbattle.app.ui.components.shareVerdict
import kotlinx.coroutines.launch

/** Pass-the-phone: two names, 1 to 3 rounds, players take turns on one phone, then the verdict. */
@Composable
fun PassPhoneScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = (context.applicationContext as RoastBattleApplication).settings
    val scope = rememberCoroutineScope()

    var nameA by remember { mutableStateOf(settings.myName) }
    var nameB by remember { mutableStateOf("") }
    var rounds by remember { mutableIntStateOf(2) }
    var language by remember { mutableStateOf(settings.battleLanguage) }
    var started by remember { mutableStateOf(false) }
    var roasts by remember { mutableStateOf(listOf<Roast>()) }
    var handedOver by remember { mutableStateOf(true) } // first player already has the phone
    var judging by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AiResult<*>?>(null) }
    var result by remember { mutableStateOf<Battle?>(null) }
    var appealing by remember { mutableStateOf(false) }
    val gate = rememberBattleGate()

    val player1 = stringResource(R.string.player1)
    val player2 = stringResource(R.string.player2)
    val turns = rounds * 2
    val turn = roasts.size
    val side = if (turn % 2 == 0) Side.A else Side.B
    val round = turn / 2 + 1

    fun battle() = Battle(
        id = "P${System.currentTimeMillis()}",
        mode = Mode.PASS_PHONE,
        language = language,
        nameA = Settings.cleanName(nameA).ifBlank { player1 },
        nameB = Settings.cleanName(nameB).ifBlank { player2 },
        roasts = roasts,
    )

    fun judge() {
        judging = true
        error = null
        scope.launch {
            val draft = battle()
            when (val r = RoastAi.judge(context, draft)) {
                is AiResult.Ok -> {
                    val done = draft.copy(verdict = r.value)
                    LocalBattles.save(context, done)
                    Telemetry.event("pass_phone_judged", "rounds" to rounds, "lang" to language.code)
                    result = done
                }
                else -> error = r
            }
            judging = false
        }
    }

    // The loser asks Judge Masala to look again (after an ad).
    fun appeal(done: Battle) {
        val loser = done.verdict?.winner?.other ?: return
        appealing = true
        scope.launch {
            when (val r = RoastAi.judge(context, done, appeal = loser)) {
                is AiResult.Ok -> {
                    val again = done.copy(verdict = r.value)
                    LocalBattles.save(context, again)
                    Telemetry.event("appeal_judged", "mode" to "pass", "granted" to (r.value.appeal == com.roastbattle.app.battle.Appeal.GRANTED))
                    result = again
                }
                else -> error = r
            }
            appealing = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.pass_title), onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val done = result
            when {
                done != null -> {
                    VerdictView(
                        battle = done,
                        onShare = { scope.launch { shareVerdict(context, done) } },
                        onRematch = {
                            gate.start(context) {
                                roasts = emptyList()
                                result = null
                                handedOver = true
                            }
                        },
                        onAppeal = if (done.verdict?.winner != null) ({ appeal(done) }) else null,
                        appealing = appealing,
                    )
                    error?.let { ErrorBox(aiErrorText(it), onRetry = { appeal(done) }) }
                }
                !started -> {
                    JudgePanel(mouth = MouthShape.REST, sizeFraction = 0.4f)
                    OutlinedTextField(nameA, { nameA = it.take(Settings.MAX_NAME) }, label = { Text(stringResource(R.string.player1)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(nameB, { nameB = it.take(Settings.MAX_NAME) }, label = { Text(stringResource(R.string.player2)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.rounds), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        for (n in 1..Battle.MAX_ROUNDS) FilterChip(selected = rounds == n, onClick = { rounds = n }, label = { Text("$n") })
                    }
                    BattleLanguagePicker(language, onPick = { language = it })
                    Button(onClick = { gate.start(context) { started = true } }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.start), fontWeight = FontWeight.Bold) }
                    BattlesLeft()
                }
                turn >= turns -> {
                    JudgePanel(mouth = MouthShape.REST, caption = stringResource(R.string.judging), busy = judging)
                    error?.let { ErrorBox(aiErrorText(it), onRetry = { judge() }) }
                    LaunchedEffect(Unit) { if (!judging && error == null) judge() }
                }
                !handedOver -> {
                    val b = battle()
                    JudgePanel(mouth = MouthShape.OPEN, caption = stringResource(R.string.pass_to, b.name(side)), sizeFraction = 0.5f)
                    Button(onClick = { handedOver = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ready)) }
                }
                else -> {
                    val b = battle()
                    Text(stringResource(R.string.round_x, round, rounds), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    // Show the last roast so the player can answer it.
                    roasts.lastOrNull()?.let { RoastCard(name = b.name(it.side), text = it.text, highlight = true) }
                    RoastInput(
                        language = language,
                        label = stringResource(R.string.turn_of, b.name(side)),
                        busy = false,
                        ideas = com.roastbattle.app.ui.components.IdeaRequest(
                            opponent = b.name(side.other),
                            theirLastRoast = roasts.lastOrNull { it.side == side.other }?.text,
                        ),
                        onSubmit = { text ->
                            roasts = roasts + Roast(side, text, round)
                            handedOver = false
                        },
                    )
                }
            }
        }
    }
}

/** Roast the AI: Roastbot opens, you answer, two rounds, then the judge. Roastbot is side A. */
@Composable
fun VsAiScreen(onBack: () -> Unit, daily: Boolean = false) {
    val context = LocalContext.current
    val settings = (context.applicationContext as RoastBattleApplication).settings
    val scope = rememberCoroutineScope()
    val voice = remember { JudgeVoice(context) }
    DisposableEffect(Unit) { onDispose { voice.release() } }

    var name by remember { mutableStateOf(settings.myName) }
    var about by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(settings.battleLanguage) }
    var started by remember { mutableStateOf(false) }
    var roasts by remember { mutableStateOf(listOf<Roast>()) }
    var thinking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AiResult<*>?>(null) }
    var result by remember { mutableStateOf<Battle?>(null) }
    val rounds = 2
    val bot = stringResource(R.string.roastbot)
    var reportAi by remember { mutableStateOf<String?>(null) }
    var reportedAi by remember { mutableStateOf(false) }
    var chosenLevel by remember { mutableStateOf(settings.roastbotLevel) }
    // What this battle is played at: one step easier while the player is on a losing streak.
    var playLevel by remember { mutableStateOf(settings.effectiveRoastbotLevel) }
    val gate = rememberBattleGate()
    // Daily roast challenge (1.4.0): today's theme for Roastbot and the judge.
    val theme = if (daily) stringResource(com.roastbattle.app.battle.Progress.topicFor(java.time.LocalDate.now())) else null
    var appealing by remember { mutableStateOf(false) }
    var rankUp by remember { mutableStateOf<com.roastbattle.app.battle.Progress.Rank?>(null) }
    var dailyStreak by remember { mutableStateOf<Int?>(null) }

    /** A human win: rank progress, and today's challenge if this was it. */
    fun recordHumanWin() {
        rankUp = com.roastbattle.app.battle.Progress.recordWin(context)
        if (daily) {
            dailyStreak = com.roastbattle.app.battle.Progress.recordDailyWin(context)
            Telemetry.event("daily_won", "streak" to dailyStreak)
        }
    }

    fun battle() = Battle(
        id = "A${System.currentTimeMillis()}",
        mode = Mode.VS_AI,
        language = language,
        nameA = bot,
        nameB = Settings.cleanName(name).ifBlank { "?" },
        roasts = roasts,
        aiLevel = playLevel,
        theme = theme,
    )

    fun next() {
        error = null
        thinking = true
        scope.launch {
            val turn = roasts.size
            if (turn >= rounds * 2) {
                val draft = battle()
                when (val r = RoastAi.judge(context, draft)) {
                    is AiResult.Ok -> {
                        val done = draft.copy(verdict = r.value)
                        LocalBattles.save(context, done)
                        settings.recordVsAiResult(r.value.winner?.let { it == Side.B })
                        rankUp = null
                        dailyStreak = null
                        if (r.value.winner == Side.B) recordHumanWin()
                        Telemetry.event(
                            "vs_ai_judged",
                            "lang" to language.code,
                            "won" to (r.value.winner == Side.B),
                            "level" to playLevel.name,
                            "bonus" to r.value.crowdBonus,
                            "daily" to daily,
                        )
                        result = done
                    }
                    else -> error = r
                }
            } else {
                val round = turn / 2 + 1
                val theirs = roasts.lastOrNull { it.side == Side.B }?.text
                when (val r = RoastAi.aiRoast(context, language, Settings.cleanName(name), about, theirs, round, playLevel, theme)) {
                    is AiResult.Ok -> {
                        roasts = roasts + Roast(Side.A, r.value, round)
                        thinking = false
                        voice.say(r.value, language)
                    }
                    else -> error = r
                }
            }
            thinking = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.ai_title), onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val done = result
            when {
                done != null -> {
                    VerdictView(
                        battle = done,
                        onShare = { scope.launch { shareVerdict(context, done) } },
                        onRematch = null,
                        onAppeal = if (done.verdict?.winner != Side.B) ({
                            appealing = true
                            scope.launch {
                                when (val r = RoastAi.judge(context, done, appeal = Side.B)) {
                                    is AiResult.Ok -> {
                                        val again = done.copy(verdict = r.value)
                                        LocalBattles.save(context, again)
                                        if (r.value.winner == Side.B) {
                                            settings.recordVsAiResult(true)
                                            recordHumanWin()
                                        }
                                        Telemetry.event("appeal_judged", "mode" to "ai", "granted" to (r.value.appeal == com.roastbattle.app.battle.Appeal.GRANTED))
                                        result = again
                                    }
                                    else -> error = r
                                }
                                appealing = false
                            }
                        }) else null,
                        appealing = appealing,
                        extra = {
                            rankUp?.let {
                                Text("${it.emoji} " + stringResource(R.string.rank_up, stringResource(it.label)), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                            }
                            dailyStreak?.let {
                                Text(stringResource(R.string.daily_won, it), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                            }
                        },
                    )
                    error?.let { ErrorBox(aiErrorText(it)) }
                    OutlinedButton(
                        onClick = {
                            gate.start(context) {
                                roasts = emptyList()
                                result = null
                                playLevel = settings.effectiveRoastbotLevel
                                next()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.new_battle)) }
                }
                !started -> {
                    JudgePanel(mouth = MouthShape.REST, sizeFraction = 0.4f)
                    theme?.let {
                        Text("🎯 " + stringResource(R.string.daily_theme, it), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    }
                    OutlinedTextField(name, { name = it.take(Settings.MAX_NAME) }, label = { Text(stringResource(R.string.your_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        about,
                        { about = it.take(120) },
                        label = { Text(stringResource(R.string.ai_about)) },
                        placeholder = { Text(stringResource(R.string.ai_about_hint)) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    BattleLanguagePicker(language, onPick = { language = it })
                    Text(stringResource(R.string.ai_level), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        for (lvl in RoastbotLevel.entries) {
                            FilterChip(
                                selected = chosenLevel == lvl,
                                onClick = {
                                    chosenLevel = lvl
                                    settings.roastbotLevel = lvl
                                    playLevel = settings.effectiveRoastbotLevel
                                },
                                label = { Text(stringResource(levelLabel(lvl))) },
                            )
                        }
                    }
                    if (playLevel != chosenLevel) {
                        Text(
                            stringResource(R.string.ai_level_eased),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(
                        onClick = {
                            gate.start(context) {
                                if (settings.myName.isBlank()) settings.myName = name
                                started = true
                                next()
                            }
                        },
                        enabled = Settings.cleanName(name).isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.start), fontWeight = FontWeight.Bold) }
                    BattlesLeft()
                }
                else -> {
                    val b = battle()
                    val turn = roasts.size
                    JudgePanel(
                        mouth = voice.mouth,
                        caption = when {
                            thinking && turn >= rounds * 2 -> stringResource(R.string.judging)
                            thinking -> stringResource(R.string.ai_thinking)
                            else -> null
                        },
                        busy = thinking,
                        sizeFraction = 0.45f,
                    )
                    for (r in roasts) {
                        RoastCard(name = b.name(r.side), text = r.text, highlight = r == roasts.last())
                        // Play's AI-generated content policy: Roastbot's words can be reported in the app.
                        if (r.side == Side.A) {
                            ReportButton(stringResource(R.string.report_ai)) { reportAi = r.text }
                        }
                    }
                    error?.let { ErrorBox(aiErrorText(it), onRetry = { next() }) }
                    if (!thinking && error == null && turn < rounds * 2 && roasts.lastOrNull()?.side == Side.A) {
                        RoastInput(
                            language = language,
                            label = stringResource(R.string.ai_your_turn),
                            busy = false,
                            ideas = com.roastbattle.app.ui.components.IdeaRequest(
                                opponent = bot + " (an AI robot)",
                                theirLastRoast = roasts.lastOrNull { it.side == Side.A }?.text,
                                theme = theme,
                            ),
                            onSubmit = { text ->
                                voice.stop()
                                roasts = roasts + Roast(Side.B, text, turn / 2 + 1)
                                next()
                            },
                        )
                    }
                    Text(stringResource(R.string.round_x, (turn / 2 + 1).coerceAtMost(rounds), rounds), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    if (reportedAi) Text(stringResource(R.string.report_sent_ai), color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
                }
            }
        }
    }

    reportAi?.let { text ->
        ReportDialog(
            onDismiss = { reportAi = null },
            onReport = { reason ->
                reportAi = null
                Reports.send(context, battle(), Reports.TARGET_AI, reason, text)
                reportedAi = true
            },
        )
    }
}

private fun levelLabel(level: RoastbotLevel): Int = when (level) {
    RoastbotLevel.EASY -> R.string.ai_level_easy
    RoastbotLevel.NORMAL -> R.string.ai_level_normal
    RoastbotLevel.SAVAGE -> R.string.ai_level_savage
}

/** A finished pass-the-phone or vs-AI battle from the history. */
@Composable
fun LocalBattleScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val battle = remember(id) { LocalBattles.find(context, id) }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.app_name), onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (battle?.verdict == null) {
                ErrorBox(stringResource(R.string.battle_not_found))
            } else {
                VerdictView(battle = battle, onShare = { scope.launch { shareVerdict(context, battle) } }, onRematch = null)
            }
        }
    }
}
