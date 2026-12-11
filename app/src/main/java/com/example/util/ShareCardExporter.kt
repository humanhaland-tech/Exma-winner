package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders crisp obsidian-and-gold ExamZero visual result cards as high-res PNG bitmaps
 * shared via FileProvider + Android Share Sheet.
 */
object ShareCardExporter {

    private const val WIDTH = 1080
    private const val HEIGHT = 640

    suspend fun shareVivaResultCard(
        context: Context,
        chapterTitle: String,
        gradeLabel: String,
        readinessPercent: Int,
        turnsAnswered: Int,
        weakSpotsCount: Int,
        accentHex: String
    ) {
        val uri = renderCardPng(
            context = context,
            filePrefix = "viva_result",
            modeHeader = "60-SECOND VOICE VIVA",
            headline = gradeLabel,
            chapterTitle = chapterTitle,
            stat1Label = "READINESS",
            stat1Value = "$readinessPercent%",
            stat2Label = "RESPONSES",
            stat2Value = "$turnsAnswered",
            stat3Label = "WEAK SPOTS",
            stat3Value = "$weakSpotsCount",
            accentHex = accentHex
        )
        launchImageShare(context, uri, "ExamZero Voice Viva Result: $gradeLabel")
    }

    suspend fun shareSurvivalResultCard(
        context: Context,
        chapterTitle: String,
        accuracyPercent: Int,
        heartsLeft: Int,
        xpAwarded: Int
    ) {
        val heartsText = "♥ ".repeat(heartsLeft).trim().ifEmpty { "0/3" }
        val uri = renderCardPng(
            context = context,
            filePrefix = "survival_result",
            modeHeader = "3-STRIKE SURVIVAL",
            headline = "CHAPTER SURVIVED",
            chapterTitle = chapterTitle,
            stat1Label = "ACCURACY",
            stat1Value = "$accuracyPercent%",
            stat2Label = "HEARTS LEFT",
            stat2Value = "$heartsLeft / 3 ($heartsText)",
            stat3Label = "XP EARNED",
            stat3Value = "+$xpAwarded XP",
            accentHex = "#10B981"
        )
        launchImageShare(context, uri, "ExamZero Chapter Survived • $accuracyPercent% Accuracy")
    }

    private suspend fun renderCardPng(
        context: Context,
        filePrefix: String,
        modeHeader: String,
        headline: String,
        chapterTitle: String,
        stat1Label: String,
        stat1Value: String,
        stat2Label: String,
        stat2Value: String,
        stat3Label: String,
        stat3Value: String,
        accentHex: String
    ): Uri = withContext(Dispatchers.IO) {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val obsidian = Color.parseColor("#0B0F17")
        val cardBg = Color.parseColor("#141B29")
        val borderCol = Color.parseColor("#232E42")
        val gold = Color.parseColor("#D4AF6A")
        val accent = Color.parseColor(accentHex)
        val textWhite = Color.parseColor("#F3F6FC")
        val textMuted = Color.parseColor("#94A3B8")

        // Background gradient
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
                obsidian, Color.parseColor("#101726"), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        // Outer framed card
        val frameRect = RectF(44f, 44f, WIDTH - 44f, HEIGHT - 44f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBg }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(frameRect, 28f, 28f, cardPaint)
        canvas.drawRoundRect(frameRect, 28f, 28f, borderPaint)

        // Top gold accent strip inside card
        val stripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawRoundRect(RectF(88f, 88f, 168f, 96f), 4f, 4f, stripPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 26f
            letterSpacing = 0.18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("EXAMZERO  //  $modeHeader", 88f, 146f, brandPaint)

        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 62f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(headline, 88f, 232f, headlinePaint)

        val chapterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textWhite
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val clippedChapter = if (chapterTitle.length > 44) chapterTitle.take(43) + "…" else chapterTitle
        canvas.drawText(clippedChapter, 88f, 294f, chapterPaint)

        // Divider
        val divPaint = Paint().apply {
            color = borderCol
            strokeWidth = 2f
        }
        canvas.drawLine(88f, 344f, WIDTH - 88f, 344f, divPaint)

        // 3 Telemetry Boxes
        val stats = listOf(
            stat1Label to stat1Value,
            stat2Label to stat2Value,
            stat3Label to stat3Value
        )
        val boxWidth = 282f
        val gap = 28f
        val startX = 88f
        val boxTop = 380f
        val boxBottom = 524f

        val statLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val statValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textWhite
            textSize = 34f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val subBoxBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = obsidian }
        val subBoxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderCol
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        stats.forEachIndexed { idx, (label, value) ->
            val left = startX + idx * (boxWidth + gap)
            val rect = RectF(left, boxTop, left + boxWidth, boxBottom)
            canvas.drawRoundRect(rect, 18f, 18f, subBoxBg)
            canvas.drawRoundRect(rect, 18f, 18f, subBoxStroke)
            canvas.drawText(label, left + 22f, boxTop + 46f, statLabelPaint)
            canvas.drawText(value.take(15), left + 22f, boxTop + 104f, statValuePaint)
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        canvas.drawText("ONE SCAN • ZERO MERCY • EXAMZERO AI TRAINER", 88f, 568f, footerPaint)

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportsDir, "${filePrefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    private fun launchImageShare(context: Context, imageUri: Uri, subject: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share ExamZero Result Card")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
