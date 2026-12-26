package com.example.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.local.AuditLogEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates CSV and PDF audit report exports in app-specific cacheDir/exports/
 * and shares them securely via FileProvider without broad storage permissions.
 */
object AuditExporter {
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private fun exportDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun csvCell(value: String?): String {
        val clean = value.orEmpty().replace("\"", "\"\"").replace("\n", " ")
        return "\"$clean\""
    }

    fun exportCsv(context: Context, logs: List<AuditLogEntity>, orgName: String): Intent {
        val file = File(exportDir(context), "fx_display_board_audit_${System.currentTimeMillis()}.csv")
        val sb = StringBuilder()
        sb.appendLine("Organization,Timestamp,Event Type,User,Device,Currency,Previous Value,New Value,Result,Command Ref,Failure Reason")
        for (l in logs) {
            sb.appendLine(
                listOf(
                    orgName,
                    fmt.format(Date(l.createdAtMs)),
                    l.eventType,
                    l.userName,
                    l.deviceName.orEmpty(),
                    l.currencyCode.orEmpty(),
                    l.previousValue.orEmpty(),
                    l.newValue.orEmpty(),
                    l.result,
                    l.commandReference.orEmpty(),
                    l.failureReason.orEmpty()
                ).joinToString(",") { csvCell(it) }
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return shareIntent(context, file, "text/csv", "Export Audit Log (CSV)")
    }

    fun exportPdf(context: Context, logs: List<AuditLogEntity>, orgName: String): Intent {
        val file = File(exportDir(context), "fx_display_board_audit_${System.currentTimeMillis()}.pdf")
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val titlePaint = Paint().apply {
            color = Color.rgb(10, 22, 40)
            textSize = 16f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val subPaint = Paint().apply {
            color = Color.rgb(71, 85, 105)
            textSize = 10f
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(15, 23, 42)
            textSize = 8.5f
            isAntiAlias = true
        }

        val perPage = 32
        val chunks = if (logs.isEmpty()) listOf(emptyList()) else logs.chunked(perPage)
        chunks.forEachIndexed { pageIndex, rows ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            var y = 44f
            canvas.drawText("FX Display Board — Audit Report", 36f, y, titlePaint)
            y += 16f
            canvas.drawText(
                "$orgName  |  Generated: ${fmt.format(Date())}  |  Page ${pageIndex + 1}/${chunks.size}",
                36f,
                y,
                subPaint
            )
            y += 22f
            if (rows.isEmpty()) {
                canvas.drawText("No audit records matched the active filters.", 36f, y, bodyPaint)
            } else {
                for (r in rows) {
                    val line = "${fmt.format(Date(r.createdAtMs))} | ${r.eventType} | ${r.userName} | " +
                        "${r.result.uppercase()} | ${r.deviceName ?: "-"} | ${r.newValue ?: r.failureReason ?: ""}"
                    canvas.drawText(line.take(102), 36f, y, bodyPaint)
                    y += 20f
                }
            }
            doc.finishPage(page)
        }
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return shareIntent(context, file, "application/pdf", "Export Audit Log (PDF)")
    }

    private fun shareIntent(context: Context, file: File, mime: String, chooserTitle: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, chooserTitle)
    }
}
