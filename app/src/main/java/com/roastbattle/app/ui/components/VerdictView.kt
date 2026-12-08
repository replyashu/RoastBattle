package com.roastbattle.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.roastbattle.app.R
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.Foul
import com.roastbattle.app.battle.Scores
import com.roastbattle.app.battle.Side
import com.roastbattle.app.judge.JudgeMood
import com.roastbattle.app.judge.JudgeVoice
import com.roastbattle.app.safety.Reports
import com.roastbattle.app.ui.theme.Gold
import com.roastbattle.app.ui.theme.Panel
import com.roastbattle.app.ui.theme.PanelHigh
import kotlinx.coroutines.launch

/**
 * The verdict: Judge Tadka announces it out loud (lip-synced), then scores, comments, the best line and the
 * roasts themselves (fouled ones hidden). Buttons to share the card, rematch and report.
 */
@Composable
fun VerdictView(
    battle: Battle,
    onShare: () -> Unit,
    onRematch: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** Players whose roasts this viewer can report (the other player in a challenge; both for bystanders). */
    reportPlayers: List<Side> = emptyList(),
    /** Offer "Appeal to Judge Masala" (1.4.0): called after the ad (or straight away for Pro). Null hides it. */
    onAppeal: (() -> Unit)? = null,
    appealing: Boolean = false,
    /** Shown under the winner banner: rank-ups, daily challenge results. */
    extra: @Composable () -> Unit = {},
) {
    val verdict = battle.verdict ?: return
    val context = LocalContext.current
    val voice = remember { JudgeVoice(context) }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { voice.release() } }
    // Report target: "A"/"B" for a player's roasts, Reports.TARGET_AI for the judge's words (Play's AI-content policy).
    var reportTarget by remember { mutableStateOf<String?>(null) }
    var reported by remember { mutableStateOf(false) }
    LaunchedEffect(battle.id, verdict.appeal) { voice.say(verdict.speech, battle.language) }

    val mood = when {
        verdict.foul != Foul.NONE -> JudgeMood.SHOCKED
        (verdict.winner?.let { verdict.result(it).scores.total } ?: 0) >= 30 -> JudgeMood.IMPRESSED
        else -> JudgeMood.NEUTRAL
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        JudgePanel(mouth = voice.mouth, mood = mood, caption = verdict.speech.ifBlank { null }, sizeFraction = 0.5f)

        // Winner banner.
        val winner = verdict.winner
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Gold, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (winner == null) stringResource(R.string.verdict_tie) else stringResource(R.string.verdict_wins, battle.name(winner)),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Gold,
                textAlign = TextAlign.Center,
            )
        }

        // Appeal outcome (1.4.0).
        verdict.appeal?.let { appeal ->
            Text(
                stringResource(if (appeal == com.roastbattle.app.battle.Appeal.GRANTED) R.string.appeal_granted else R.string.appeal_denied),
                fontWeight = FontWeight.Bold,
                color = if (appeal == com.roastbattle.app.battle.Appeal.GRANTED) Gold else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (verdict.tieBreak && winner != null) {
            Text(stringResource(R.string.tie_break, battle.name(winner)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
        }
        extra()

        if (verdict.foul != Foul.NONE) {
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

        // Scores side by side.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (side in Side.entries) {
                ScoreColumn(
                    name = battle.name(side),
                    scores = verdict.result(side).scores,
                    comment = verdict.result(side).comment,
                    isWinner = side == winner,
                    title = verdict.title(side),
                    bonus = if (side == Side.B) verdict.crowdBonus else 0,
                    modifier = Modifier.weight(1f),
                )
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
                verdict.bestLineBy?.let { Text("— ${battle.name(it)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp)) }
            }
        }

        // The roasts.
        for (r in battle.roasts.sortedWith(compareBy({ it.round }, { it.side }))) {
            RoastCard(name = battle.name(r.side), text = r.text, hidden = verdict.foul.includes(r.side), reaction = verdict.reaction(r.side, r.round))
        }

        // Lost (or tied)? Appeal once to a second judge, for one rewarded ad.
        if (onAppeal != null && verdict.appeal == null) {
            AppealCard(appealing = appealing, onAppeal = onAppeal)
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
            if (onRematch != null) {
                OutlinedButton(onClick = onRematch, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.rematch))
                }
            }
        }
        TextButton(onClick = { scope.launch { voice.say(verdict.speech, battle.language) } }, enabled = !voice.speaking) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.replay_judge))
        }
        BonusBattlesCard(placement = "verdict")
        CrossPromoCard(placement = "verdict")
        com.roastbattle.app.ads.BannerAd()
        if (reported) {
            Text(stringResource(R.string.report_sent), color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
        } else {
            for (side in reportPlayers) {
                ReportButton(stringResource(R.string.report_player, battle.name(side))) { reportTarget = side.name }
            }
            ReportButton(stringResource(R.string.report_ai)) { reportTarget = Reports.TARGET_AI }
        }
    }

    reportTarget?.let { target ->
        ReportDialog(
            onDismiss = { reportTarget = null },
            onReport = { reason ->
                reportTarget = null
                val text = when (target) {
                    Reports.TARGET_AI -> listOf(verdict.speech, verdict.a.comment, verdict.b.comment, verdict.foulReason).joinToString(" | ")
                    else -> battle.roasts.filter { it.side.name == target }.joinToString(" | ") { it.text }
                }
                Reports.send(context, battle, target, reason, text)
                reported = true
            },
        )
    }
}

@Composable
fun ReportButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ScoreColumn(
    name: String,
    scores: Scores,
    comment: String,
    isWinner: Boolean,
    modifier: Modifier = Modifier,
    title: String = "",
    bonus: Int = 0,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (isWinner) PanelHigh else Panel)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(name, fontWeight = FontWeight.Bold, maxLines = 1, color = if (isWinner) Gold else MaterialTheme.colorScheme.onSurface)
        if (title.isNotBlank()) Text("🏅 $title", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        Text("${scores.total}/${Scores.MAX_TOTAL}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
        if (bonus > 0) Text(stringResource(R.string.crowd_bonus, bonus), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Gold)
        ScoreBar(stringResource(R.string.score_wit), scores.wit)
        ScoreBar(stringResource(R.string.score_burn), scores.burn)
        ScoreBar(stringResource(R.string.score_originality), scores.originality)
        ScoreBar(stringResource(R.string.score_comeback), scores.comeback)
        if (comment.isNotBlank()) Text(comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ScoreBar(label: String, value: Int) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text("$value", style = MaterialTheme.typography.labelSmall)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.outline),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(value / Scores.MAX_EACH.toFloat())
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/** "⚖️ Appeal to Judge Masala": one rewarded ad (Pro: free), then a second judge re-scores the battle. */
@Composable
private fun AppealCard(appealing: Boolean, onAppeal: () -> Unit) {
    val context = LocalContext.current
    val isPro by com.roastbattle.app.premium.Pro.active.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    val noAd = stringResource(R.string.out_ad_failed)
    LaunchedEffect(Unit) { if (!isPro) com.roastbattle.app.ads.RewardedAds.offerShown("appeal") }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelHigh)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("⚖️ " + stringResource(R.string.appeal_title), fontWeight = FontWeight.Bold, color = Gold, textAlign = TextAlign.Center)
        Text(stringResource(R.string.appeal_body), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        if (appealing) {
            Text(stringResource(R.string.appeal_judging), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
        } else {
            Button(
                onClick = {
                    if (isPro) {
                        onAppeal()
                        return@Button
                    }
                    val activity = context.findActivity()
                    val shown = activity != null && com.roastbattle.app.ads.RewardedAds.show(
                        activity,
                        onReward = { onAppeal() },
                        placement = "appeal",
                    )
                    message = if (shown) null else noAd
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text((if (isPro) "" else "▶ ") + stringResource(R.string.appeal_button), fontWeight = FontWeight.Bold) }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
    }
}
