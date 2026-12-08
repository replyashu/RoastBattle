package com.roastbattle.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.roastbattle.app.R
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.BattleCodec
import com.roastbattle.app.battle.BattleRepository
import com.roastbattle.app.battle.GroupBattle
import com.roastbattle.app.battle.GroupMode
import com.roastbattle.app.battle.GroupRepository
import com.roastbattle.app.battle.LocalGroups
import com.roastbattle.app.battle.LocalBattles
import com.roastbattle.app.battle.Mode
import com.roastbattle.app.battle.Side
import com.roastbattle.app.judge.MouthShape
import com.roastbattle.app.ui.components.JudgePanel
import com.roastbattle.app.ui.theme.Brand
import com.roastbattle.app.ui.theme.Gold
import com.roastbattle.app.ui.theme.Muted
import com.roastbattle.app.ui.theme.Panel

@Composable
fun HomeScreen(
    onChallenge: () -> Unit,
    onPassPhone: () -> Unit,
    onVsAi: () -> Unit,
    onOpenCode: (String) -> Unit,
    onOpenLocal: (String) -> Unit,
    onSettings: () -> Unit,
    onGroup: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onOpenSavedGroup: (String) -> Unit,
    onDaily: () -> Unit = {},
) {
    val context = LocalContext.current
    var history by remember { mutableStateOf(LocalBattles.all(context)) }
    var groups by remember { mutableStateOf(LocalGroups.all(context)) }
    var openGroups by remember { mutableStateOf(LocalGroups.openCodes(context)) }
    var code by remember { mutableStateOf("") }
    var refreshTick by remember { mutableStateOf(0) }

    // Coming back to Home: refresh the list, and check open challenges for a verdict from the friend.
    LifecycleResumeEffect(Unit) {
        history = LocalBattles.all(context)
        groups = LocalGroups.all(context)
        openGroups = LocalGroups.openCodes(context)
        refreshTick++
        onPauseOrDispose { }
    }
    LaunchedEffect(refreshTick) {
        val open = history.filter { it.mode == Mode.CHALLENGE && !it.isJudged }.take(10)
        var changed = false
        for (b in open) {
            val fresh = try {
                BattleRepository.load(b.id)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: continue
            if (fresh.isJudged) {
                LocalBattles.save(context, fresh)
                changed = true
            }
        }
        if (changed) history = LocalBattles.all(context)
        // Online groups still open: pick up the verdict once someone has called the judge.
        var groupsChanged = false
        for (code in openGroups.take(5)) {
            val g = try {
                GroupRepository.load(code)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: continue
            g.judged?.let {
                LocalGroups.save(context, it)
                groupsChanged = true
            }
        }
        if (groupsChanged) {
            groups = LocalGroups.all(context)
            openGroups = LocalGroups.openCodes(context)
        }
    }

    val season = remember { com.roastbattle.app.season.Season.current() }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = Brand)
                    Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodyLarge, color = Muted)
                }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings)) }
            }
        }
        item { JudgePanel(mouth = MouthShape.REST, sizeFraction = 0.42f) }
        season?.let { item { com.roastbattle.app.ui.components.SeasonCard(it, onVsAi = onVsAi, onGroup = onGroup) } }
        item(key = "progress-$refreshTick") { ProgressCards(onDaily = onDaily) }
        item { ModeCard(Icons.AutoMirrored.Filled.Send, stringResource(R.string.home_challenge_title), stringResource(R.string.home_challenge_body), Brand, onChallenge) }
        item { ModeCard(Icons.Filled.Groups, stringResource(R.string.home_pass_title), stringResource(R.string.home_pass_body), Gold, onPassPhone) }
        item { ModeCard(Icons.Filled.Forum, stringResource(R.string.home_group_title), stringResource(R.string.home_group_body), Color(0xFF00A884), onGroup) }
        item { ModeCard(Icons.Filled.SmartToy, stringResource(R.string.home_ai_title), stringResource(R.string.home_ai_body), Color(0xFF7C4DFF), onVsAi) }
        item { com.roastbattle.app.ui.components.BattlesLeft() }
        item { com.roastbattle.app.ui.components.BonusBattlesCard(placement = "home", onlyWhenLeftAtMost = 2) }
        item {
            val parsed = BattleCodec.parseCode(code)
            Column(Modifier.padding(top = 4.dp)) {
                Text(stringResource(R.string.home_enter_code), style = MaterialTheme.typography.titleSmall)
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
        if (groups.isNotEmpty() || openGroups.isNotEmpty()) {
            item { Text(stringResource(R.string.group_history), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
            items(openGroups, key = { "open-$it" }) { code ->
                GroupRow(title = code, status = stringResource(R.string.group_status_open), onClick = { onOpenGroup(code) })
            }
            items(groups.take(10), key = { "group-${it.id}" }) { g ->
                GroupRow(
                    title = g.players.joinToString(", "),
                    status = groupStatus(g),
                    onClick = { if (g.mode == GroupMode.ONLINE) onOpenGroup(g.id) else onOpenSavedGroup(g.id) },
                )
            }
        }
        if (history.isNotEmpty()) {
            item { Text(stringResource(R.string.home_history), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
            items(history, key = { it.id }) { b ->
                HistoryRow(b, onClick = { if (b.mode == Mode.CHALLENGE) onOpenCode(b.id) else onOpenLocal(b.id) })
            }
        }
        item(key = "more-apps") { com.roastbattle.app.ui.components.MoreAppsRow(Modifier.padding(top = 8.dp)) }
        item(key = "banner") { com.roastbattle.app.ads.BannerAd() }
    }
    com.roastbattle.app.season.SeasonalEffects(season)
    }
}

@Composable
internal fun ModeCard(icon: ImageVector, title: String, body: String, accent: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(accent)
                .padding(10.dp)
                .size(28.dp),
        )
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
}

@Composable
private fun groupStatus(g: GroupBattle): String {
    val winners = g.verdict?.winners.orEmpty()
    return when (winners.size) {
        0 -> stringResource(R.string.history_tie)
        1 -> stringResource(R.string.verdict_wins, g.name(winners[0]))
        else -> stringResource(R.string.group_crown, winners.joinToString(" & ") { g.name(it) })
    }
}

@Composable
private fun GroupRow(title: String, status: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
        Text(status, style = MaterialTheme.typography.labelLarge, color = Gold, maxLines = 1)
    }
}

@Composable
private fun HistoryRow(b: Battle, onClick: () -> Unit) {
    val v = b.verdict
    // Which side this phone's player was: A or B in challenges, B against Roastbot (who opens), both in pass-the-phone.
    val mySide = when (b.mode) {
        Mode.VS_AI -> Side.B
        Mode.CHALLENGE -> BattleRepository.mySide(b)
        Mode.PASS_PHONE -> null
    }
    val status = when {
        v == null -> stringResource(R.string.history_waiting, b.nameB.ifBlank { stringResource(R.string.a_friend) })
        v.winner == null -> stringResource(R.string.history_tie)
        mySide == null -> stringResource(R.string.verdict_wins, b.name(v.winner))
        v.winner == mySide -> stringResource(R.string.history_won)
        else -> stringResource(R.string.history_lost)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${b.nameA} ${stringResource(R.string.vs)} ${b.nameB.ifBlank { "?" }}", fontWeight = FontWeight.Bold, maxLines = 1)
            Text(b.language.autonym, style = MaterialTheme.typography.labelSmall, color = Muted)
        }
        Text(status, style = MaterialTheme.typography.labelLarge, color = if (v == null) Muted else Gold)
    }
}

/** Today's roast challenge and the player's rank (1.4.0). */
@Composable
private fun ProgressCards(onDaily: () -> Unit) {
    val context = LocalContext.current
    val today = remember { java.time.LocalDate.now() }
    val topic = stringResource(com.roastbattle.app.battle.Progress.topicFor(today))
    val streak = remember { com.roastbattle.app.battle.Progress.dailyStreak(context, today) }
    val wonToday = remember { com.roastbattle.app.battle.Progress.dailyWonToday(context, today) }
    val wins = remember { com.roastbattle.app.battle.Progress.wins(context) }
    val rank = com.roastbattle.app.battle.Progress.Rank.forWins(wins)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Brand.copy(alpha = 0.16f))
                .clickable(onClick = onDaily)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("🎯", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.daily_title), style = MaterialTheme.typography.labelLarge, color = Brand, fontWeight = FontWeight.Bold)
                Text(topic, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                if (streak > 0) Text(stringResource(R.string.daily_streak, streak), style = MaterialTheme.typography.bodySmall, color = Gold)
            }
            Button(onClick = onDaily) { Text(if (wonToday) "✓ " + stringResource(R.string.daily_play) else stringResource(R.string.daily_play)) }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Gold.copy(alpha = 0.12f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(rank.emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(rank.label), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Gold)
                val next = rank.next
                Text(
                    if (next == null) stringResource(R.string.rank_card_max, wins)
                    else stringResource(R.string.rank_card, wins, next.minWins - wins, stringResource(next.label)),
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
            }
        }
    }
}
