package com.roastbattle.app.ui.components

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.roastbattle.app.R
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.Links
import com.roastbattle.app.battle.Mode
import com.roastbattle.app.safety.ReportReason
import com.roastbattle.app.share.CardTexts
import com.roastbattle.app.share.Sharer
import com.roastbattle.app.share.VerdictCard
import com.roastbattle.app.telemetry.Telemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Renders the verdict card and shares it with a link (the challenge itself, or the app for local battles). */
suspend fun shareVerdict(context: Context, battle: Battle) {
    val verdict = battle.verdict ?: return
    val link = if (battle.mode == Mode.CHALLENGE) Links.challenge(battle.id) else Links.playStore(null)
    val result = verdict.winner?.let { context.getString(R.string.verdict_wins, battle.name(it)) } ?: context.getString(R.string.verdict_tie)
    val message = seasonGreeting(context) + context.getString(R.string.verdict_message, result, link)
    val texts = CardTexts(
        title = context.getString(R.string.card_title),
        wins = context.getString(R.string.verdict_wins),
        tie = context.getString(R.string.verdict_tie),
        bestLine = context.getString(R.string.best_line),
        footer = context.getString(R.string.card_footer),
    )
    val card = withContext(Dispatchers.Default) { VerdictCard.render(context, battle, texts) }
    if (card != null) Sharer.shareImage(context, card, message) else Sharer.shareText(context, message)
    Telemetry.event("verdict_shared", "mode" to battle.mode.name, "card" to (card != null))
}

@Composable
fun ReportDialog(onDismiss: () -> Unit, onReport: (ReportReason) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report_title)) },
        text = {
            Column {
                for (reason in ReportReason.entries) {
                    Text(
                        stringResource(
                            when (reason) {
                                ReportReason.HATE -> R.string.report_hate
                                ReportReason.SEXUAL -> R.string.report_sexual
                                ReportReason.THREAT -> R.string.report_threat
                                ReportReason.BULLYING -> R.string.report_bullying
                                ReportReason.OTHER -> R.string.report_other
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onReport(reason) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "🎄 Merry Christmas from Roast Battle!" in season (plus a line break), else "". */
fun seasonGreeting(context: Context): String = when (com.roastbattle.app.season.Season.current()) {
    com.roastbattle.app.season.Season.CHRISTMAS -> context.getString(R.string.season_greet_christmas) + "\n"
    com.roastbattle.app.season.Season.NEW_YEAR -> context.getString(R.string.season_greet_new_year) + "\n"
    null -> ""
}
