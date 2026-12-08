package com.roastbattle.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.roastbattle.app.R
import com.roastbattle.app.ai.AiResult
import com.roastbattle.app.judge.JudgeMood
import com.roastbattle.app.judge.JudgeView
import com.roastbattle.app.judge.MouthShape
import com.roastbattle.app.ui.theme.Panel
import com.roastbattle.app.ui.theme.PanelHigh

/** Minimal top bar with a back arrow and optional actions. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
        } else {
            Box(Modifier.size(16.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        actions()
    }
}

/** The judge in a spotlight, with what he's saying (or thinking) underneath. */
@Composable
fun JudgePanel(
    mouth: MouthShape,
    modifier: Modifier = Modifier,
    mood: JudgeMood = JudgeMood.NEUTRAL,
    caption: String? = null,
    busy: Boolean = false,
    sizeFraction: Float = 0.55f,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth(sizeFraction)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(PanelHigh),
        ) {
            JudgeView(mouth = mouth, mood = mood, modifier = Modifier.matchParentSize())
        }
        if (caption != null || busy) {
            Row(
                Modifier
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Panel)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                if (caption != null) Text(caption, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

/** A roast in a speech card. [hidden] for fouled roasts. */
@Composable
fun RoastCard(
    name: String,
    text: String,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
    highlight: Boolean = false,
    /** The judge's reaction to this roast ("🔥 Burnt!"), shown in a corner (1.4.0). */
    reaction: String? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (highlight) PanelHigh else Panel)
            .padding(14.dp),
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (!hidden && !reaction.isNullOrBlank()) {
                Text(
                    reaction,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = com.roastbattle.app.ui.theme.Gold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PanelHigh)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            if (hidden) stringResource(R.string.hidden_foul) else "“$text”",
            style = MaterialTheme.typography.bodyLarge,
            color = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** One line explaining a failed AI call. */
@Composable
fun aiErrorText(result: AiResult<*>): String {
    val text = stringResource(
        when (result) {
            is AiResult.DailyLimit -> R.string.err_limit
            is AiResult.Blocked -> R.string.err_blocked
            is AiResult.Failed -> R.string.err_offline
            is AiResult.Empty, is AiResult.Ok -> R.string.err_generic
        },
    )
    return if (result is AiResult.Failed) text + debugReason(result.error) else text
}

/** Debug builds only: the real cause under the friendly message, so setup problems are visible. */
fun debugReason(error: Throwable?): String {
    if (!com.roastbattle.app.BuildConfig.DEBUG || error == null) return ""
    val chain = generateSequence(error) { it.cause }.take(4)
        .joinToString(" ← ") { "${it.javaClass.simpleName}: ${it.message.orEmpty().take(300)}" }
    return "\n\n[debug] $chain"
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f))
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Button(onClick = onRetry, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.retry)) }
        }
    }
}
