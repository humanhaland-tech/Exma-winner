package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.model.StudyPack
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Generates printable A4 PDF summaries of a scanned Study Pack's
 * Key Concepts, Strict Definitions, Written Exam Marking Guide, and Weak Spots.
 */
object PdfSummaryExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 42f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2)
    private const val BOTTOM_LIMIT = PAGE_HEIGHT - 54f

    suspend fun generateChapterPdfUri(context: Context, pack: StudyPack): Uri = withContext(Dispatchers.IO) {
        val document = PdfDocument()

        val headerBgPaint = Paint().apply { color = Color.parseColor("#0B0F17") }
        val goldAccentPaint = Paint().apply { color = Color.parseColor("#D4AF6A") }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D4AF6A")
            textSize = 10f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 10f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B0F17")
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val redTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B91C1C")
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val redBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7F1D1D")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        var pageNum = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = 0f

        fun drawFooter(c: Canvas, num: Int) {
            c.drawLine(MARGIN_X, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 36f, dividerPaint)
            c.drawText("EXAMZERO • PRINTABLE CHAPTER BRIEF", MARGIN_X, PAGE_HEIGHT - 22f, footerPaint)
            c.drawText("PAGE $num", PAGE_WIDTH - MARGIN_X - 42f, PAGE_HEIGHT - 22f, footerPaint)
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > BOTTOM_LIMIT) {
                drawFooter(canvas, pageNum)
                document.finishPage(page)
                pageNum += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = 48f
            }
        }

        fun drawWrappedLines(text: String, paint: Paint, indent: Float = 0f, lineHeight: Float = 15f) {
            val lines = wrapText(text, paint, CONTENT_WIDTH - indent)
            for (line in lines) {
                ensureSpace(lineHeight)
                canvas.drawText(line, MARGIN_X + indent, y, paint)
                y += lineHeight
            }
        }

        fun drawSectionHeader(title: String, paint: Paint = sectionTitlePaint) {
            ensureSpace(30f)
            y += 10f
            canvas.drawText(title, MARGIN_X, y, paint)
            y += 6f
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
            y += 16f
        }

        // Top printable banner
        val titleLines = wrapText(pack.title, headerTitlePaint, CONTENT_WIDTH)
        val bannerHeight = 64f + (titleLines.size * 22f)
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), bannerHeight, headerBgPaint)
        canvas.drawRect(0f, bannerHeight - 3f, PAGE_WIDTH.toFloat(), bannerHeight, goldAccentPaint)

        canvas.drawText("EXAMZERO // PRINTABLE CHAPTER SUMMARY", MARGIN_X, 26f, brandPaint)
        var titleY = 48f
        for (line in titleLines) {
            canvas.drawText(line, MARGIN_X, titleY, headerTitlePaint)
            titleY += 22f
        }
        val exportedDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        canvas.drawText(
            "LANGUAGE: ${pack.detectedLanguage.uppercase(Locale.US)}  •  EXPORTED: $exportedDate",
            MARGIN_X,
            bannerHeight - 14f,
            headerMetaPaint
        )
        y = bannerHeight + 18f

        // Section 1: Key Concepts
        drawSectionHeader("1. KEY CONCEPTS")
        if (pack.keyConcepts.isEmpty()) {
            drawWrappedLines("No key concepts recorded.", bodyPaint)
        } else {
            pack.keyConcepts.forEach { concept ->
                drawWrappedLines("• $concept", bodyPaint, indent = 6f)
                y += 3f
            }
        }

        // Section 2: Strict Exam Definitions
        drawSectionHeader("2. STRICT EXAM DEFINITIONS")
        if (pack.strictDefinitions.isEmpty()) {
            drawWrappedLines(pack.extractedReferenceNotes.ifBlank { "No strict definitions recorded." }, bodyPaint)
        } else {
            pack.strictDefinitions.forEach { def ->
                ensureSpace(34f)
                drawWrappedLines(def.term, bodyBoldPaint, indent = 4f, lineHeight = 14f)
                drawWrappedLines(def.definition, bodyPaint, indent = 10f, lineHeight = 15f)
                y += 6f
            }
        }

        // Section 3: Weak Spots Exposed
        drawSectionHeader("3. EXPOSED WEAK SPOTS (PRIORITY REVISION)", redTitlePaint)
        if (pack.weakSpots.isEmpty()) {
            drawWrappedLines(
                "No weak spots recorded yet. Complete Strict Grader, Voice Viva, or 3-Strike Survival to expose gaps.",
                bodyPaint,
                indent = 4f
            )
        } else {
            pack.weakSpots.forEach { spot ->
                drawWrappedLines("✕ $spot", redBodyPaint, indent = 6f)
                y += 3f
            }
        }

        // Section 4: High-Probability Written Questions & Marking Keywords
        drawSectionHeader("4. WRITTEN EXAM QUESTIONS & MARKING KEYWORDS")
        pack.writtenQuestions.forEachIndexed { idx, q ->
            ensureSpace(44f)
            drawWrappedLines("Q${idx + 1} [${q.marks} MARKS]: ${q.prompt}", bodyBoldPaint, indent = 4f)
            if (q.markingKeywords.isNotEmpty()) {
                drawWrappedLines(
                    "Keywords: ${q.markingKeywords.joinToString(" | ")}",
                    bodyPaint,
                    indent = 10f
                )
            }
            y += 6f
        }

        drawFooter(canvas, pageNum)
        document.finishPage(page)

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = pack.title
            .replace(Regex("[^a-zA-Z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "Chapter" }
        val pdfFile = File(exportsDir, "ExamZero_${safeName}.pdf")
        FileOutputStream(pdfFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
    }

    fun sharePdf(context: Context, pdfUri: Uri, chapterTitle: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, pdfUri)
            putExtra(Intent.EXTRA_SUBJECT, "ExamZero Summary: $chapterTitle")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Export Printable PDF Summary")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun buildTextSummary(pack: StudyPack): String = buildString {
        appendLine("EXAMZERO STUDY PACK • ${pack.title}")
        appendLine("Language: ${pack.detectedLanguage}")
        appendLine()
        appendLine("KEY CONCEPTS:")
        pack.keyConcepts.forEach { appendLine("- $it") }
        appendLine()
        if (pack.strictDefinitions.isNotEmpty()) {
            appendLine("STRICT DEFINITIONS:")
            pack.strictDefinitions.forEach { appendLine("• ${it.term}: ${it.definition}") }
            appendLine()
        }
        if (pack.weakSpots.isNotEmpty()) {
            appendLine("WEAK SPOTS EXPOSED:")
            pack.weakSpots.forEach { appendLine("✕ $it") }
            appendLine()
        }
        appendLine("WRITTEN EXAM QUESTIONS:")
        pack.writtenQuestions.forEachIndexed { i, q ->
            appendLine("${i + 1}. [${q.marks}M] ${q.prompt}")
            appendLine("   Keywords: ${q.markingKeywords.joinToString(", ")}")
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        val paragraphs = text.split("\n")
        for (paragraph in paragraphs) {
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            var currentLine = words.first()
            for (word in words.drop(1)) {
                val candidate = "$currentLine $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    currentLine = candidate
                } else {
                    result.add(currentLine)
                    currentLine = word
                }
            }
            result.add(currentLine)
        }
        return result
    }
}
