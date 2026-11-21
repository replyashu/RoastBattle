package com.roastbattle.app.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.FileProvider
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.Scores
import com.roastbattle.app.battle.Side
import com.roastbattle.app.judge.JudgeMood
import com.roastbattle.app.judge.MouthShape
import com.roastbattle.app.judge.drawJudge
import java.io.File
import android.graphics.Canvas as AndroidCanvas

/** Sends text or a verdict card to WhatsApp (or anywhere). */
object Sharer {
    private val WHATSAPP = listOf("com.whatsapp", "com.whatsapp.w4b")

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        launch(context, intent)
    }

    fun shareImage(context: Context, image: File, text: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", image)
        val intent = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(null, uri)
        launch(context, intent)
    }

    /** WhatsApp straight away if installed, else the share sheet. */
    private fun launch(context: Context, intent: Intent) {
        val pkg = WHATSAPP.firstOrNull { installed(context, it) }
        if (pkg != null) {
            try {
                context.startActivity(Intent(intent).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: ActivityNotFoundException) {
                // fall back to the chooser
            }
        }
        try {
            context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            // nothing can share
        }
    }

    @Suppress("DEPRECATION")
    private fun installed(context: Context, pkg: String) = try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }
}

/** Texts drawn on the card, already translated by the caller. */
class CardTexts(val title: String, val wins: String, val tie: String, val bestLine: String, val footer: String)

/** Draws a 1080x1350 verdict card (Instagram/WhatsApp friendly) and saves it as a PNG for sharing. */
object VerdictCard {
    const val SHARE_DIR = "cards"
    private const val W = 1080
    private const val H = 1350

    private const val BG = 0xFF16101F.toInt()
    private const val PANEL = 0xFF2A1F3D.toInt()
    private const val BRAND = 0xFFFF3D57.toInt()
    private const val GOLD = 0xFFFFC93C.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val MUTED = 0xFFB8AFC9.toInt()

    fun render(context: Context, battle: Battle, texts: CardTexts): File? {
        val verdict = battle.verdict ?: return null
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        try {
            val c = AndroidCanvas(bitmap)
            c.drawColor(BG)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            // Title.
            val title = text(64f, BRAND, bold = true)
            c.drawText(texts.title, W / 2f - title.measureText(texts.title) / 2f, 110f, title)

            // Judge.
            paint.color = PANEL
            c.drawCircle(W / 2f, 330f, 190f, paint)
            c.save()
            c.translate(W / 2f - 210f, 120f)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(c), Size(420f, 420f)) {
                drawJudge(MouthShape.WIDE, blinking = false, bob = 0.5f, mood = JudgeMood.IMPRESSED, showGavel = true)
            }
            c.restore()

            // Result line.
            val winner = verdict.winner
            val result = if (winner == null) texts.tie else String.format(texts.wins, battle.name(winner))
            drawWrapped(c, result, text(58f, GOLD, bold = true), 80f, 590f, W - 160, center = true)

            // Score bars.
            var y = 720f
            for (side in Side.entries) {
                val total = verdict.result(side).scores.total
                val name = text(42f, WHITE, bold = side == winner)
                c.drawText(battle.name(side).take(18), 90f, y, name)
                val score = "$total/${Scores.MAX_TOTAL}"
                c.drawText(score, W - 90f - name.measureText(score), y, name)
                paint.color = PANEL
                c.drawRoundRect(RectF(90f, y + 20f, W - 90f, y + 56f), 18f, 18f, paint)
                paint.color = if (side == winner) BRAND else MUTED
                val wBar = (W - 180f) * total / Scores.MAX_TOTAL
                if (wBar > 0) c.drawRoundRect(RectF(90f, y + 20f, 90f + wBar.coerceAtLeast(36f), y + 56f), 18f, 18f, paint)
                y += 130f
            }

            // Best line.
            if (verdict.bestLine.isNotBlank()) {
                val label = text(34f, BRAND, bold = true)
                c.drawText(texts.bestLine, 90f, y + 10f, label)
                drawWrapped(c, "“${verdict.bestLine}”", text(40f, WHITE, bold = false, italic = true), 90f, y + 30f, W - 180, maxLines = 4)
            }

            // Footer.
            paint.color = BRAND
            c.drawRect(0f, H - 110f, W.toFloat(), H.toFloat(), paint)
            drawWrapped(c, texts.footer, text(38f, WHITE, bold = true), 60f, H - 85f, W - 120, center = true, maxLines = 2)

            val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val out = File(dir, "roast_battle_${battle.id}.png")
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return out
        } catch (e: Exception) {
            return null
        } finally {
            bitmap.recycle()
        }
    }

    private fun text(size: Float, color: Int, bold: Boolean, italic: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(
            Typeface.DEFAULT,
            when {
                bold && italic -> Typeface.BOLD_ITALIC
                bold -> Typeface.BOLD
                italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            },
        )
    }

    /** Wrapped text (works for every script: StaticLayout uses the system's shaping). */
    private fun drawWrapped(
        c: AndroidCanvas,
        s: String,
        paint: TextPaint,
        x: Float,
        top: Float,
        width: Int,
        center: Boolean = false,
        maxLines: Int = 3,
    ) {
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, paint, width)
            .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        c.save()
        c.translate(x, top)
        layout.draw(c)
        c.restore()
    }
}
