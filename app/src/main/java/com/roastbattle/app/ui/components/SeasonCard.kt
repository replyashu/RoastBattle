package com.roastbattle.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roastbattle.app.R
import com.roastbattle.app.season.Season
import com.roastbattle.app.telemetry.Telemetry

/** "Christmas Roast" / "New Year Roast" card on Home: bouncing emoji, the theme, and two ways to start. */
@Composable
fun SeasonCard(season: Season, onVsAi: () -> Unit, onGroup: () -> Unit) {
    val christmas = season == Season.CHRISTMAS
    val bounce by rememberInfiniteTransition(label = "season").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bounce",
    )
    val colors = if (christmas) listOf(Color(0xFFC62828), Color(0xFF1B5E20)) else listOf(Color(0xFF1A237E), Color(0xFF6A1B9A))
    val tag = season.name.lowercase()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(colors))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (christmas) "🎄" else "🎆",
            fontSize = 42.sp,
            modifier = Modifier.graphicsLayer {
                translationY = -10f * bounce
                rotationZ = (bounce - 0.5f) * 14f
                scaleX = 1f + 0.08f * bounce
                scaleY = 1f + 0.08f * bounce
            },
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(if (christmas) R.string.season_christmas_title else R.string.season_new_year_title),
                color = Color.White,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(if (christmas) R.string.season_christmas_body else R.string.season_new_year_body),
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button(
                    onClick = {
                        Telemetry.event("season_card", "season" to tag, "mode" to "ai")
                        onVsAi()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = colors[0]),
                ) { Text(stringResource(R.string.season_cta_ai), fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = {
                        Telemetry.event("season_card", "season" to tag, "mode" to "group")
                        onGroup()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) { Text(stringResource(R.string.season_cta_group)) }
            }
        }
    }
}
