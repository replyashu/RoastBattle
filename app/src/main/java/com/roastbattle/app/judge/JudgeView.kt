package com.roastbattle.app.judge

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** How the judge looks: a raised eyebrow by default, both up when impressed, wide-eyed at a foul. */
enum class JudgeMood { NEUTRAL, IMPRESSED, SHOCKED }

private val Ink = Color(0xFF2B2B2B)
private val MouthDark = Color(0xFF5A1A1A)
private val Tongue = Color(0xFFFF7A8A)
private val Lip = Color(0xFFD9636E)
private val Blush = Color(0x59FF6F91)
private val Skin = Color(0xFFC98A5A)
private val Nose = Color(0xFFAB7550)
private val Wig = Color(0xFFF5F5F5)
private val WigShade = Color(0xFFD9D9D9)
private val Robe = Color(0xFF1E1B2E)
private val Wood = Color(0xFF8D5524)
private val WoodDark = Color(0xFF714420)
private val Gold = Color(0xFFFFB300)

/**
 * Judge Tadka, drawn in code (same style as TalkSticker's characters). Blinks and bobs on his own;
 * [mouth] drives lip-sync while he reads the verdict.
 */
@Composable
fun JudgeView(mouth: MouthShape, modifier: Modifier = Modifier, mood: JudgeMood = JudgeMood.NEUTRAL, showGavel: Boolean = true) {
    var blinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2200, 4200))
            blinking = true
            delay(120)
            blinking = false
        }
    }
    val bob by rememberInfiniteTransition(label = "judge").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    Canvas(modifier) { drawJudge(mouth, blinking, bob, mood, showGavel) }
}

/** Pure drawing, reused for the shareable verdict card. [bob] is 0..1. */
fun DrawScope.drawJudge(mouth: MouthShape, blinking: Boolean, bob: Float, mood: JudgeMood, showGavel: Boolean) {
    val s = size.minDimension * 0.95f
    val cx = size.width / 2f
    val cy = size.height / 2f - s * 0.03f + (bob - 0.5f) * s * 0.02f

    // Robe shoulders and the white bands (jabot).
    val robe = Path().apply {
        moveTo(cx - 0.46f * s, cy + 0.62f * s)
        cubicTo(cx - 0.44f * s, cy + 0.32f * s, cx - 0.20f * s, cy + 0.30f * s, cx, cy + 0.30f * s)
        cubicTo(cx + 0.20f * s, cy + 0.30f * s, cx + 0.44f * s, cy + 0.32f * s, cx + 0.46f * s, cy + 0.62f * s)
        close()
    }
    drawPath(robe, Robe)
    val jabot = Path().apply {
        moveTo(cx - 0.07f * s, cy + 0.32f * s)
        lineTo(cx + 0.07f * s, cy + 0.32f * s)
        lineTo(cx + 0.05f * s, cy + 0.52f * s)
        lineTo(cx - 0.05f * s, cy + 0.52f * s)
        close()
    }
    drawPath(jabot, Color.White)
    drawLine(WigShade, Offset(cx, cy + 0.34f * s), Offset(cx, cy + 0.51f * s), 0.008f * s)

    // Wig curls down the sides.
    for (side in listOf(-1f, 1f)) {
        for (i in 0 until 4) curl(Offset(cx + side * 0.33f * s, cy - 0.10f * s + i * 0.11f * s), s)
    }
    drawCircle(Skin, radius = 0.30f * s, center = Offset(cx, cy + 0.04f * s))
    // Wig curls across the top.
    for (i in 0 until 7) {
        val a = PI + (i + 0.5) * PI / 7
        curl(Offset(cx + (cos(a) * 0.30f * s).toFloat(), cy - 0.06f * s + (sin(a) * 0.24f * s).toFloat()), s)
    }

    // Eyebrows: one raised (skeptical) by default.
    for (side in listOf(-1f, 1f)) {
        val lift = when (mood) {
            JudgeMood.SHOCKED -> 0.045f * s
            JudgeMood.IMPRESSED -> 0.03f * s
            JudgeMood.NEUTRAL -> if (side > 0) 0.03f * s else 0f
        }
        val innerLift = if (side < 0) lift * 0.6f else lift
        drawLine(
            Ink,
            Offset(cx + side * 0.06f * s, cy - 0.12f * s - innerLift),
            Offset(cx + side * 0.17f * s, cy - 0.14f * s - lift),
            0.022f * s,
            StrokeCap.Round,
        )
    }

    // Eyes behind round spectacles.
    for (side in listOf(-1f, 1f)) {
        val eye = Offset(cx + side * 0.11f * s, cy - 0.03f * s)
        if (blinking) {
            drawLine(Ink, eye - Offset(0.05f * s, 0f), eye + Offset(0.05f * s, 0f), 0.02f * s, StrokeCap.Round)
        } else {
            drawCircle(Color.White, radius = (if (mood == JudgeMood.SHOCKED) 0.065f else 0.055f) * s, center = eye)
            drawCircle(Ink, radius = 0.03f * s, center = eye + Offset(0.006f * s, 0.004f * s))
            drawCircle(Color.White, radius = 0.01f * s, center = eye + Offset(0.016f * s, -0.01f * s))
        }
        drawCircle(Ink, radius = 0.085f * s, center = eye, style = Stroke(0.014f * s))
    }
    drawLine(Ink, Offset(cx - 0.025f * s, cy - 0.03f * s), Offset(cx + 0.025f * s, cy - 0.03f * s), 0.014f * s)

    drawOval(Nose, topLeft = Offset(cx - 0.03f * s, cy + 0.06f * s), size = Size(0.06f * s, 0.045f * s))
    for (side in listOf(-1f, 1f)) drawCircle(Blush, radius = 0.04f * s, center = Offset(cx + side * 0.19f * s, cy + 0.11f * s))
    drawMouth(mouth, Offset(cx, cy + 0.19f * s), s * 0.95f)

    if (showGavel) drawGavel(Offset(cx + 0.33f * s, cy + 0.30f * s), s)
}

private fun DrawScope.curl(at: Offset, s: Float) {
    drawCircle(WigShade, radius = 0.085f * s, center = at)
    drawCircle(Wig, radius = 0.075f * s, center = at)
}

private fun DrawScope.drawGavel(at: Offset, s: Float) {
    rotate(-30f, at) {
        drawRoundRect(Wood, Offset(at.x - 0.02f * s, at.y - 0.02f * s), Size(0.30f * s, 0.04f * s), CornerRadius(0.02f * s))
        drawRoundRect(WoodDark, Offset(at.x - 0.08f * s, at.y - 0.07f * s), Size(0.10f * s, 0.14f * s), CornerRadius(0.03f * s))
        drawRect(Gold, Offset(at.x - 0.075f * s, at.y - 0.07f * s), Size(0.015f * s, 0.14f * s))
    }
}

private fun DrawScope.drawMouth(shape: MouthShape, m: Offset, s: Float) {
    fun oval(w: Float, h: Float, dy: Float = 0f) =
        Rect(Offset(m.x - w * s / 2, m.y - h * s / 2 + dy * s), Size(w * s, h * s))

    fun openMouth(rect: Rect, topTeeth: Float = 0f, bottomTeeth: Float = 0f, tongue: Float = 0f, tongueUp: Boolean = false) {
        val outline = Path().apply { addOval(rect) }
        drawPath(outline, MouthDark)
        clipPath(outline) {
            if (topTeeth > 0f) drawRect(Color.White, topLeft = rect.topLeft, size = Size(rect.width, rect.height * topTeeth))
            if (bottomTeeth > 0f) {
                drawRect(
                    Color.White,
                    topLeft = Offset(rect.left, rect.bottom - rect.height * bottomTeeth),
                    size = Size(rect.width, rect.height * bottomTeeth),
                )
            }
            if (tongue > 0f) {
                val cy = if (tongueUp) rect.top + rect.height * 0.25f else rect.bottom
                drawCircle(Tongue, radius = rect.width * tongue, center = Offset(m.x, cy))
            }
        }
    }

    when (shape) {
        MouthShape.REST -> drawArc(
            Ink,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(m.x - 0.08f * s, m.y - 0.07f * s),
            size = Size(0.16f * s, 0.10f * s),
            style = Stroke(width = 0.02f * s, cap = StrokeCap.Round),
        )
        MouthShape.CLOSED -> {
            // Lips pressed together: a short, thick line with a hint of lip colour.
            drawLine(Lip, Offset(m.x - 0.07f * s, m.y), Offset(m.x + 0.07f * s, m.y), 0.04f * s, StrokeCap.Round)
            drawLine(Ink, Offset(m.x - 0.07f * s, m.y), Offset(m.x + 0.07f * s, m.y), 0.014f * s, StrokeCap.Round)
        }
        MouthShape.TEETH -> openMouth(oval(0.17f, 0.06f), topTeeth = 0.5f, bottomTeeth = 0.3f)
        MouthShape.OPEN -> openMouth(oval(0.16f, 0.10f), topTeeth = 0.22f, tongue = 0.33f)
        MouthShape.WIDE -> openMouth(oval(0.20f, 0.17f), topTeeth = 0.2f, tongue = 0.35f)
        MouthShape.ROUND -> openMouth(oval(0.12f, 0.10f), tongue = 0.3f)
        MouthShape.PUCKER -> {
            val rect = oval(0.07f, 0.075f)
            drawOval(Lip, topLeft = rect.topLeft - Offset(0.018f * s, 0.018f * s), size = Size(rect.width + 0.036f * s, rect.height + 0.036f * s))
            drawOval(MouthDark, topLeft = rect.topLeft, size = rect.size)
        }
        MouthShape.FV -> {
            // Upper teeth resting on the lower lip.
            val rect = oval(0.15f, 0.06f)
            openMouth(rect, topTeeth = 0.6f)
            drawLine(Lip, Offset(rect.left + 0.01f * s, rect.bottom), Offset(rect.right - 0.01f * s, rect.bottom), 0.025f * s, StrokeCap.Round)
        }
        MouthShape.TONGUE -> openMouth(oval(0.15f, 0.10f), topTeeth = 0.15f, tongue = 0.3f, tongueUp = true)
    }
}
