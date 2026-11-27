package com.roastbattle.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestoreException
import com.roastbattle.app.R
import com.roastbattle.app.RoastBattleApplication
import com.roastbattle.app.ai.AiResult
import com.roastbattle.app.ai.RoastAi
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.BattleCodec
import com.roastbattle.app.battle.GroupBattle
import com.roastbattle.app.battle.GroupCodec
import com.roastbattle.app.battle.GroupEntry
import com.roastbattle.app.battle.GroupMode
import com.roastbattle.app.battle.GroupRepository
import com.roastbattle.app.battle.GroupRoast
import com.roastbattle.app.battle.Links
import com.roastbattle.app.battle.LocalGroups
import com.roastbattle.app.battle.Mode
import com.roastbattle.app.battle.OpenGroup
import com.roastbattle.app.battle.RoundRobin
import com.roastbattle.app.battle.Scores
import com.roastbattle.app.i18n.Settings
import com.roastbattle.app.judge.JudgeMood
import com.roastbattle.app.judge.JudgeVoice
import com.roastbattle.app.judge.MouthShape
import com.roastbattle.app.safety.Reports
import com.roastbattle.app.share.Sharer
import com.roastbattle.app.telemetry.Telemetry
import com.roastbattle.app.ui.components.ErrorBox
import com.roastbattle.app.ui.components.JudgePanel
import com.roastbattle.app.ui.components.ReportButton
import com.roastbattle.app.ui.components.ReportDialog
import com.roastbattle.app.ui.components.RoastCard
import com.roastbattle.app.ui.components.RoastInput
import com.roastbattle.app.ui.components.TopBar
import com.roastbattle.app.ui.components.aiErrorText
import com.roastbattle.app.ui.theme.Brand
import com.roastbattle.app.ui.theme.Gold
import com.roastbattle.app.ui.theme.Panel
import com.roastbattle.app.ui.theme.PanelHigh
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// ================================================================ entry: choose how to play

/** Group roast: on one phone, or by invite link; plus "got a code?". */
@Composable
fun GroupHomeScreen(onBack: () -> Unit, onLocal: () -> Unit, onOnline: () -> Unit, onOpenCode: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.home_group_title), onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            JudgePanel(mouth = MouthShape.REST, sizeFraction = 0.38f)
            ModeCard(Icons.Filled.PhoneAndroid, stringResource(R.string.group_local_title), stringResource(R.string.group_local_body), Gold, onLocal)
            ModeCard(Icons.Filled.Link, stringResource(R.string.group_online_title), stringResource(R.string.group_online_body), Brand, onOnline)
            val parsed = BattleCodec.parseCode(code)
            Text(stringResource(R.string.group_enter_code), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(8) },
                    placeholder = { Text(stringResource(R.string.code_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { parsed?.let(onOpenCode) }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = { parsed?.let(onOpenCode) }, enabled = parsed != null) { Text(stringResource(R.string.open)) }
            }
        }
    }
}

// ================================================================ on one phone (round robin)

/** 3 to 6 friends on one phone. Each round everyone roasts the person [round] seats to their left. */
@Composable
fun GroupLocalScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = (context.applicationContext as RoastBattleApplication).settings
    val scope = rememberCoroutineScope()

    var names by remember { mutableStateOf(listOf(settings.myName, "", "")) }
    var rounds by remember { mutableIntStateOf(1) }
    var language by remember { mutableStateOf(settings.battleLanguage) }
    var players by remember { mutableStateOf(listOf<String>()) }
    var roasts by remember { mutableStateOf(listOf<GroupRoast>()) }
    var handedOver by remember { mutableStateOf(true) }
    var judging by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AiResult<*>?>(null) }
    var result by remember { mutableStateOf<GroupBattle?>(null) }
    var battleId by remember { mutableStateOf("L${System.currentTimeMillis()}") }
    val gate = com.roastbattle.app.ui.components.rememberBattleGate()

    val turns = RoundRobin.turns(players.size, rounds)
    val defaultNames = (1..GroupBattle.MAX_PLAYERS).map { stringResource(R.string.group_player_n, it) }

    fun group() = GroupBattle(id = battleId, mode = GroupMode.LOCAL, language = language, players = players, roasts = roasts)

    fun judge() {
        judging = true
        error = null
        scope.launch {
            val draft = group()
            when (val r = RoastAi.judgeGroup(context, draft)) {
                is AiResult.Ok -> {
                    val done = draft.copy(verdict = r.value)
                    LocalGroups.save(context, done)
                    Telemetry.event("group_local_judged", "players" to players.size, "rounds" to rounds, "lang" to language.code)
                    result = done
                }
                else -> error = r
            }
            judging = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.group_local_title), onBack)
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
                done != null -> GroupVerdictView(
                    group = done,
                    onShare = { shareGroupVerdict(context, done) },
                    onAgain = {
                        gate.start(context) {
                            roasts = emptyList()
                            result = null
                            handedOver = true
                            battleId = "L${System.currentTimeMillis()}"
                        }
                    },
                )
                players.isEmpty() -> {
                    JudgePanel(mouth = MouthShape.REST, sizeFraction = 0.36f)
                    Text(stringResource(R.string.group_players), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
                    names.forEachIndexed { i, n ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = n,
                                onValueChange = { v -> names = names.toMutableList().also { it[i] = v.take(Settings.MAX_NAME) } },
                                label = { Text(stringResource(R.string.group_player_n, i + 1)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            if (names.size > GroupBattle.MIN_PLAYERS) {
                                TextButton(onClick = { names = names.filterIndexed { j, _ -> j != i } }) {
                                    Text(stringResource(R.string.group_remove_player))
                                }
                            }
                        }
                    }
                    if (names.size < GroupBattle.MAX_PLAYERS) {
                        OutlinedButton(onClick = { names = names + "" }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.group_add_player))
                        }
                    }
                    Text(stringResource(R.string.rounds), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        for (n in 1..RoundRobin.maxRounds(names.size)) {
                            FilterChip(selected = rounds == n, onClick = { rounds = n }, label = { Text("$n") })
                        }
                    }
                    BattleLanguagePicker(language, onPick = { language = it })
                    Button(
                        onClick = {
                            gate.start(context) {
                                val cleaned = names.mapIndexed { i, n -> Settings.cleanName(n).ifBlank { defaultNames[i] } }
                                players = GroupCodec.displayNames(cleaned.mapIndexed { i, n -> GroupEntry("", n, "", "", i.toLong()) })
                                rounds = rounds.coerceAtMost(RoundRobin.maxRounds(players.size))
                                if (settings.myName.isBlank() && names.first().isNotBlank()) settings.myName = names.first()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.start), fontWeight = FontWeight.Bold) }
                }
                roasts.size >= turns.size -> {
                    JudgePanel(mouth = MouthShape.REST, caption = stringResource(R.string.judging), busy = judging)
                    error?.let { ErrorBox(aiErrorText(it), onRetry = { judge() }) }
                    LaunchedEffect(Unit) { if (!judging && error == null) judge() }
                }
                !handedOver -> {
                    val (by, _) = turns[roasts.size]
                    JudgePanel(mouth = MouthShape.OPEN, caption = stringResource(R.string.pass_to, players[by]), sizeFraction = 0.5f)
                    Button(onClick = { handedOver = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ready)) }
                }
                else -> {
                    val (by, round) = turns[roasts.size]
                    val target = RoundRobin.target(by, round, players.size)
                    Text(stringResource(R.string.round_x, round, rounds), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    // What was last said about this player, so they can hit back.
                    roasts.lastOrNull { it.target == by }?.let {
                        RoastCard(name = stringResource(R.string.group_arrow, players[it.by], players[by]), text = it.text, highlight = true)
                    }
                    RoastInput(
                        language = language,
                        label = stringResource(R.string.group_turn, players[by], players[target]),
                        busy = false,
                        onSubmit = { text ->
                            roasts = roasts + GroupRoast(by, target, text, round)
                            handedOver = false
                        },
                    )
                }
            }
        }
    }
}

// ================================================================ by invite link

/** The host starts an online group: their name, how many friends, language, and an opening roast. */
@Composable
fun GroupCreateScreen(onBack: () -> Unit, onCreated: (String) -> Unit) {
    val context = LocalContext.current
    val settings = (context.applicationContext as RoastBattleApplication).settings
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(settings.myName) }
    var size by remember { mutableIntStateOf(4) }
    var language by remember { mutableStateOf(settings.battleLanguage) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val errOffline = stringResource(R.string.err_offline)
    val gate = com.roastbattle.app.ui.components.rememberBattleGate()

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.group_online_title), onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(Settings.MAX_NAME) },
                label = { Text(stringResource(R.string.your_name)) },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.group_size), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                for (n in GroupBattle.MIN_PLAYERS..GroupBattle.MAX_PLAYERS) {
                    FilterChip(selected = size == n, onClick = { size = n }, label = { Text("$n") })
                }
            }
            BattleLanguagePicker(language, onPick = { language = it; settings.battleLanguage = it })
            RoastInput(
                language = language,
                label = stringResource(R.string.group_opening),
                busy = busy || Settings.cleanName(name).isEmpty(),
                onSubmit = { text -> gate.start(context) {
                    val host = Settings.cleanName(name)
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            if (settings.myName.isBlank()) settings.myName = host
                            val code = GroupRepository.create(context, language, host, size, text)
                            Telemetry.event("group_created", "size" to size, "lang" to language.code)
                            shareGroupInvite(context, code, host)
                            onCreated(code)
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
        }
    }
}

private sealed interface GroupLoad {
    data object Loading : GroupLoad
    data object NotFound : GroupLoad
    data object Failed : GroupLoad
    data class Ready(val group: OpenGroup) : GroupLoad
}

/**
 * An online group by code: join it (roast someone already in), wait for the others, call the judge, see the
 * ranking. The friend who fills the last seat calls the judge automatically.
 */
@Composable
fun GroupOnlineScreen(code: String, onBack: () -> Unit, onNew: () -> Unit) {
    val context = LocalContext.current
    val settings = (context.applicationContext as RoastBattleApplication).settings
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<GroupLoad>(GroupLoad.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    var judging by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<AiResult<*>?>(null) }
    var netError by remember { mutableStateOf<String?>(null) }
    // Set when this phone just filled the last seat: it calls the judge right away.
    var autoJudge by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    val errOffline = stringResource(R.string.err_offline)

    LaunchedEffect(code, reload) {
        if (state !is GroupLoad.Ready) state = GroupLoad.Loading
        state = try {
            val g = GroupRepository.load(code)
            when {
                g == null -> GroupLoad.NotFound
                else -> {
                    g.judged?.let { LocalGroups.save(context, it) }
                    if (g.judged == null && g.hasJoined(GroupRepository.myUid())) LocalGroups.rememberOnline(context, code)
                    GroupLoad.Ready(g)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LocalGroups.find(context, code)?.let { saved ->
                GroupLoad.Ready(OpenGroup(code, saved.language, saved.hostUid.orEmpty(), saved.name(0), saved.players.size, emptyList(), saved))
            } ?: GroupLoad.Failed
        }
    }

    fun judge(g: OpenGroup) {
        if (judging) return
        judging = true
        aiError = null
        netError = null
        scope.launch {
            try {
                val draft = GroupCodec.fromEntries(code, g.language, g.hostUid, g.entries)
                when (val r = RoastAi.judgeGroup(context, draft)) {
                    is AiResult.Ok -> {
                        val done = draft.copy(verdict = r.value)
                        try {
                            GroupRepository.saveVerdict(context, done)
                            Telemetry.event("group_online_judged", "players" to done.players.size, "lang" to g.language.code)
                            state = GroupLoad.Ready(g.copy(judged = done))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: FirebaseFirestoreException) {
                            // Usually someone else called the judge first: reload to show their verdict.
                            reload++
                        } catch (e: Exception) {
                            Telemetry.recordError(e)
                            netError = errOffline
                        }
                    }
                    else -> aiError = r
                }
            } finally {
                judging = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.home_group_title), onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val s = state) {
                GroupLoad.Loading -> JudgePanel(mouth = MouthShape.REST, caption = stringResource(R.string.battle_loading), busy = true)
                GroupLoad.NotFound -> ErrorBox(stringResource(R.string.battle_not_found))
                GroupLoad.Failed -> ErrorBox(errOffline, onRetry = { reload++ })
                is GroupLoad.Ready -> {
                    val g = s.group
                    val me = GroupRepository.myUid()
                    val judged = g.judged
                    when {
                        judged != null -> {
                            val myIndex = judged.uids.indexOf(me)
                            GroupVerdictView(
                                group = judged,
                                onShare = { shareGroupVerdict(context, judged) },
                                onAgain = null,
                                reportPlayers = judged.players.indices.filter { it != myIndex },
                            )
                            OutlinedButton(onClick = onNew, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.group_new)) }
                        }
                        g.hasJoined(me) -> {
                            LaunchedEffect(autoJudge, g.isFull) { if (autoJudge && g.isFull) { autoJudge = false; judge(g) } }
                            Lobby(
                                group = g,
                                isHost = me == g.hostUid,
                                judging = judging,
                                onShare = { shareGroupInvite(context, code, g.hostName) },
                                onRefresh = { reload++ },
                                onJudge = { judge(g) },
                            )
                            aiError?.let { ErrorBox(aiErrorText(it), onRetry = { judge(g) }) }
                            netError?.let { ErrorBox(it, onRetry = { reload++ }) }
                        }
                        g.isFull -> ErrorBox(stringResource(R.string.group_full))
                        else -> JoinGroup(
                            group = g,
                            myName = settings.myName,
                            busy = joining,
                            onJoin = { name, target, text ->
                                joining = true
                                netError = null
                                scope.launch {
                                    try {
                                        if (settings.myName.isBlank()) settings.myName = name
                                        GroupRepository.join(code, name, text, target)
                                        LocalGroups.rememberOnline(context, code)
                                        Telemetry.event("group_joined", "lang" to g.language.code)
                                        // Filling the last seat calls the judge (the reload shows whether we did).
                                        autoJudge = g.joined.size + 1 >= g.size
                                        reload++
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Telemetry.recordError(e)
                                        netError = errOffline
                                        reload++
                                    } finally {
                                        joining = false
                                    }
                                }
                            },
                        )
                    }
                    if (g.judged == null && !g.hasJoined(me)) netError?.let { ErrorBox(it) }
                }
            }
        }
    }
}

@Composable
private fun Lobby(group: OpenGroup, isHost: Boolean, judging: Boolean, onShare: () -> Unit, onRefresh: () -> Unit, onJudge: () -> Unit) {
    val names = group.names
    val everyone = stringResource(R.string.group_everyone)
    JudgePanel(
        mouth = MouthShape.REST,
        caption = if (judging) stringResource(R.string.judging) else stringResource(R.string.group_joined, names.size, group.size),
        busy = judging,
        sizeFraction = 0.45f,
    )
    CodeBox(stringResource(R.string.group_code_label), group.code)
    group.joined.forEachIndexed { i, e ->
        val target = if (e.target.isBlank() || e.target !in names) everyone else e.target
        RoastCard(name = stringResource(R.string.group_arrow, names[i], target), text = e.text)
    }
    if (!group.isFull) {
        Text(
            stringResource(R.string.group_waiting_more, group.size - names.size),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onShare,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366), contentColor = Color.White),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.send_whatsapp), fontWeight = FontWeight.Bold)
        }
    }
    val canJudge = names.size >= GroupBattle.MIN_PLAYERS && (isHost || group.isFull)
    if (canJudge) {
        Button(onClick = onJudge, enabled = !judging, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.group_judge_now), fontWeight = FontWeight.Bold)
        }
    }
    TextButton(onClick = onRefresh, enabled = !judging) {
        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.group_refresh))
    }
}

/** A friend joining: see what's been said, pick who to roast, roast. */
@Composable
private fun JoinGroup(group: OpenGroup, myName: String, busy: Boolean, onJoin: (name: String, target: String, text: String) -> Unit) {
    val names = group.names
    var name by remember { mutableStateOf(myName) }
    // Round robin by default: roast whoever joined last, so the roasts go around the group.
    var target by remember(group.code, names.size) { mutableStateOf(names.lastOrNull().orEmpty()) }
    val everyone = stringResource(R.string.group_everyone)

    JudgePanel(mouth = MouthShape.OPEN, caption = stringResource(R.string.group_joined, names.size, group.size), sizeFraction = 0.42f)
    group.joined.forEachIndexed { i, e ->
        val t = if (e.target.isBlank() || e.target !in names) everyone else e.target
        RoastCard(name = stringResource(R.string.group_arrow, names[i], t), text = e.text)
    }
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(Settings.MAX_NAME) },
        label = { Text(stringResource(R.string.your_name)) },
        singleLine = true,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(stringResource(R.string.group_pick_target), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        items(names) { n -> FilterChip(selected = target == n, onClick = { target = n }, label = { Text(n) }) }
    }
    RoastInput(
        language = group.language,
        label = stringResource(R.string.your_roast_at, target.ifBlank { everyone }),
        busy = busy || Settings.cleanName(name).isEmpty(),
        onSubmit = { text -> onJoin(Settings.cleanName(name), target, text) },
    )
}

@Composable
private fun CodeBox(label: String, code: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(code, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp, color = Gold)
    }
}

/** A finished group roast from the history (on one phone, or an online one seen offline). */
@Composable
fun GroupSavedScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val group = remember(id) { LocalGroups.find(context, id) }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.home_group_title), onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (group?.verdict == null) {
                ErrorBox(stringResource(R.string.battle_not_found))
            } else {
                GroupVerdictView(group = group, onShare = { shareGroupVerdict(context, group) }, onAgain = null)
            }
        }
    }
}

// ================================================================ verdict

/** The ranking: the judge announces it, then places, scores, comments, best line and every roast. */
@Composable
fun GroupVerdictView(
    group: GroupBattle,
    onShare: () -> Unit,
    onAgain: (() -> Unit)?,
    reportPlayers: List<Int> = emptyList(),
) {
    val verdict = group.verdict ?: return
    val context = LocalContext.current
    val voice = remember { JudgeVoice(context) }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { voice.release() } }
    LaunchedEffect(group.id) { voice.say(verdict.speech, group.language) }
    var reportTarget by remember { mutableStateOf<Int?>(null) } // player index, or -1 for the AI
    var reported by remember { mutableStateOf(false) }
    val everyone = stringResource(R.string.group_everyone)

    val winners = verdict.winners
    val mood = when {
        verdict.fouls.isNotEmpty() -> JudgeMood.SHOCKED
        (winners.firstOrNull()?.let { verdict.results[it].scores.total } ?: 0) >= 30 -> JudgeMood.IMPRESSED
        else -> JudgeMood.NEUTRAL
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        JudgePanel(mouth = voice.mouth, mood = mood, caption = verdict.speech.ifBlank { null }, sizeFraction = 0.5f)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Gold, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                when (winners.size) {
                    0 -> stringResource(R.string.verdict_tie)
                    1 -> stringResource(R.string.verdict_wins, group.name(winners[0]))
                    else -> stringResource(R.string.group_crown, winners.joinToString(" & ") { group.name(it) })
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Gold,
                textAlign = TextAlign.Center,
            )
        }

        if (verdict.fouls.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f))
                    .padding(12.dp),
            ) {
                Text(stringResource(R.string.foul_title), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                if (verdict.foulReason.isNotBlank()) Text(verdict.foulReason, style = MaterialTheme.typography.bodyMedium)
            }
        }

        verdict.ranking.forEachIndexed { place, i ->
            val r = verdict.results[i]
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (i in winners) PanelHigh else Panel)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(medal(place), fontSize = 24.sp, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
                Column(Modifier.weight(1f).padding(start = 6.dp)) {
                    Text(group.name(i), fontWeight = FontWeight.Bold, color = if (i in winners) Gold else MaterialTheme.colorScheme.onSurface, maxLines = 1)
                    if (i in verdict.fouls) {
                        Text(stringResource(R.string.foul_title), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    } else if (r.comment.isNotBlank()) {
                        Text(r.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("${r.scores.total}/${Scores.MAX_TOTAL}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
            }
        }

        if (verdict.bestLine.isNotBlank()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PanelHigh)
                    .padding(14.dp),
            ) {
                Text(stringResource(R.string.best_line), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("“${verdict.bestLine}”", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                verdict.bestLineBy?.let { Text("— ${group.name(it)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp)) }
            }
        }

        for (r in group.roasts.sortedBy { it.round }) {
            val target = if (r.target in group.players.indices) group.name(r.target) else everyone
            RoastCard(name = stringResource(R.string.group_arrow, group.name(r.by), target), text = r.text, hidden = r.by in verdict.fouls)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onShare,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366), contentColor = Color.White),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.share_verdict))
            }
            if (onAgain != null) {
                OutlinedButton(onClick = onAgain, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.rematch))
                }
            }
        }
        TextButton(onClick = { scope.launch { voice.say(verdict.speech, group.language) } }, enabled = !voice.speaking) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.replay_judge))
        }
        com.roastbattle.app.ui.components.BonusBattlesCard(placement = "group_verdict")
        com.roastbattle.app.ui.components.TalkStickerPromo()
        if (reported) {
            Text(stringResource(R.string.report_sent), color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
        } else {
            for (i in reportPlayers) ReportButton(stringResource(R.string.report_player, group.name(i))) { reportTarget = i }
            ReportButton(stringResource(R.string.report_ai)) { reportTarget = -1 }
        }
    }

    reportTarget?.let { target ->
        ReportDialog(
            onDismiss = { reportTarget = null },
            onReport = { reason ->
                reportTarget = null
                // Reports are stored per battle; a group player is reported as side A of a stand-in battle.
                val standIn = Battle(
                    id = "G-${group.id}",
                    mode = if (group.mode == GroupMode.ONLINE) Mode.CHALLENGE else Mode.PASS_PHONE,
                    language = group.language,
                    nameA = if (target >= 0) group.name(target) else "",
                    nameB = "",
                    roasts = emptyList(),
                    uidA = if (target >= 0) group.uids.getOrNull(target) else null,
                )
                if (target < 0) {
                    val text = (listOf(verdict.speech, verdict.foulReason) + verdict.results.map { it.comment }).joinToString(" | ")
                    Reports.send(context, standIn, Reports.TARGET_AI, reason, text)
                } else {
                    Reports.send(context, standIn, "A", reason, group.roasts.filter { it.by == target }.joinToString(" | ") { it.text })
                }
                reported = true
            },
        )
    }
}

private fun medal(place: Int): String = when (place) {
    0 -> "🥇"
    1 -> "🥈"
    2 -> "🥉"
    else -> "#${place + 1}"
}

// ================================================================ sharing

fun shareGroupInvite(context: Context, code: String, hostName: String) {
    Sharer.shareText(context, context.getString(R.string.group_invite_message, hostName, Links.group(code), code))
    Telemetry.event("group_invite_shared")
}

fun shareGroupVerdict(context: Context, group: GroupBattle) {
    val verdict = group.verdict ?: return
    val lines = verdict.ranking.mapIndexed { place, i ->
        "${medal(place)} ${group.name(i)}: ${verdict.results[i].scores.total}/${Scores.MAX_TOTAL}"
    }.toMutableList()
    if (verdict.bestLine.isNotBlank()) lines += "“${verdict.bestLine}”"
    val link = if (group.mode == GroupMode.ONLINE) Links.group(group.id) else Links.playStore(null)
    Sharer.shareText(context, com.roastbattle.app.ui.components.seasonGreeting(context) + context.getString(R.string.group_share_message, lines.joinToString("\n"), link))
    Telemetry.event("group_verdict_shared", "mode" to group.mode.name)
}
