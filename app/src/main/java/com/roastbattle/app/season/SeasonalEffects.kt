package com.roastbattle.app.season

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A light animated layer drawn over a screen: falling snow at Christmas, bursting fireworks at New Year.
 * Draw-only (no touch handling), so everything underneath stays tappable. Nothing outside the seasons.
 */
@Composable
fun SeasonalEffects(season: Season?, modifier: Modifier = Modifier) {
    if (season == null) return
    var frameTime by remember { mutableLongStateOf(0L) }
    LaunchedEffect(season) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { frameTime = it - start }
    }
    val flakes = remember { List(45) { Flake(Random.nextFloat(), Random.nextFloat(), 0.04f + Random.nextFloat() * 0.06f, 2f + Random.nextFloat() * 4f, Random.nextFloat() * 6.28f) } }
    val bursts = remember { List(4) { i -> Burst(i * 0.9f, Random.nextFloat()) } }
    Canvas(modifier.fillMaxSize()) {
        val t = frameTime / 1_000_000_000f
        when (season) {
            Season.CHRISTMAS -> for (f in flakes) {
                val y = ((f.y0 + t * f.speed) % 1.1f) - 0.05f
                val x = f.x0 + 0.02f * sin(t * 1.3f + f.phase)
                drawCircle(Color.White.copy(alpha = 0.75f), radius = f.size, center = Offset(x * size.width, y * size.height))
            }
            Season.NEW_YEAR -> for (b in bursts) {
                val cycle = 3.6f
                val local = ((t + b.delay) % cycle) / cycle // 0..1
                if (local > 0.6f) continue
                val p = local / 0.6f
                val seed = ((t + b.delay) / cycle).toInt() + b.salt.hashCode()
                val rnd = Random(seed)
                val cx = (0.15f + rnd.nextFloat() * 0.7f) * size.width
                val cy = (0.08f + rnd.nextFloat() * 0.35f) * size.height
                val color = PALETTE[rnd.nextInt(PALETTE.size)]
                val radius = size.minDimension * 0.18f * p
                val alpha = (1f - p).coerceIn(0f, 1f)
                for (k in 0 until 16) {
                    val a = (k / 16f) * 2f * PI.toFloat()
                    drawCircle(color.copy(alpha = alpha), radius = 3.5f, center = Offset(cx + cos(a) * radius, cy + sin(a) * radius + p * p * 30f))
                }
            }
        }
    }
}

private class Flake(val x0: Float, val y0: Float, val speed: Float, val size: Float, val phase: Float)
private class Burst(val delay: Float, val salt: Float)

private val PALETTE = listOf(Color(0xFFFFD54F), Color(0xFFFF5252), Color(0xFF69F0AE), Color(0xFF40C4FF), Color(0xFFE040FB))
