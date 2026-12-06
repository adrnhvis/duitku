package com.example.report

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 40f
    private const val TOP_Y = 48f
    private const val BOTTOM_Y = 794f
    private const val LINE_HEIGHT = 16f
    private const val MAX_CHARS_PER_LINE = 72

    fun writeTextReportPdf(
        outputStream: OutputStream,
        title: String,
        bodyText: String
    ) {
        val document = PdfDocument()
        try {
            val titlePaint = Paint().apply {
                isAntiAlias = true
                color = Color.parseColor("#0F172A")
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint().apply {
                isAntiAlias = true
                color = Color.parseColor("#475569")
                textSize = 9.5f
                typeface = Typeface.DEFAULT
            }
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 1f
            }
            val bodyPaint = Paint().apply {
                isAntiAlias = true
                color = Color.parseColor("#1E293B")
                textSize = 10f
                typeface = Typeface.MONOSPACE
            }
            val boldBodyPaint = Paint().apply {
                isAntiAlias = true
                color = Color.parseColor("#0F172A")
                textSize = 10.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }

            val wrappedLines = wrapLines(bodyText)
            var pageNumber = 1
            var lineIndex = 0

            while (lineIndex < wrappedLines.size || pageNumber == 1) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                var y = TOP_Y
                if (pageNumber == 1) {
                    canvas.drawText(title, MARGIN_X, y, titlePaint)
                    y += 18f
                    canvas.drawText("Dibuat secara offline oleh Atur Duit Harian", MARGIN_X, y, subPaint)
                    y += 12f
                    canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
                    y += 20f
                }

                while (lineIndex < wrappedLines.size && y <= BOTTOM_Y) {
                    val line = wrappedLines[lineIndex]
                    val isSectionHeading = line.isNotBlank() &&
                        line == line.uppercase() &&
                        !line.startsWith("•") &&
                        !line.startsWith("-")
                    canvas.drawText(line, MARGIN_X, y, if (isSectionHeading) boldBodyPaint else bodyPaint)
                    y += LINE_HEIGHT
                    lineIndex++
                }

                canvas.drawLine(MARGIN_X, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 36f, dividerPaint)
                canvas.drawText(
                    "Halaman $pageNumber",
                    MARGIN_X,
                    PAGE_HEIGHT - 20f,
                    subPaint
                )

                document.finishPage(page)
                pageNumber++
                if (lineIndex >= wrappedLines.size) break
            }

            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    private fun wrapLines(rawText: String): List<String> {
        val result = mutableListOf<String>()
        rawText.lines().forEach { line ->
            if (line.length <= MAX_CHARS_PER_LINE) {
                result.add(line)
            } else {
                var remaining = line
                while (remaining.length > MAX_CHARS_PER_LINE) {
                    val splitAt = remaining.lastIndexOf(' ', MAX_CHARS_PER_LINE)
                        .takeIf { it > 16 } ?: MAX_CHARS_PER_LINE
                    result.add(remaining.substring(0, splitAt).trimEnd())
                    remaining = remaining.substring(splitAt).trimStart()
                    if (remaining.isNotEmpty() && !remaining.startsWith("  ")) {
                        remaining = "  $remaining"
                    }
                }
                if (remaining.isNotEmpty()) {
                    result.add(remaining)
                }
            }
        }
        return result
    }
}
