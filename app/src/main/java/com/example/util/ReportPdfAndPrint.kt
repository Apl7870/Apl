package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.BillingLineItem
import com.example.data.BillingRecordEntity
import com.example.data.LabReportEntity
import com.example.data.LabSettingsEntity
import com.example.data.ReportResultItem
import com.example.data.ReportTemplate
import com.example.data.ResultFlag
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportPdfAndPrint {
    // A4 dimensions at 72 DPI
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f

    private const val NAVY = 0xFF0B3C5D.toInt()
    private const val TEAL = 0xFF0D9488.toInt()
    private const val CRIMSON = 0xFFB91C1C.toInt()
    private const val SLATE_DARK = 0xFF0F172A.toInt()
    private const val SLATE_MED = 0xFF475569.toInt()
    private const val SLATE_LIGHT = 0xFFE2E8F0.toInt()
    private const val ROW_ALT = 0xFFF8FAFC.toInt()
    private const val HEADER_BG = 0xFFEFF6FA.toInt()

    fun buildReportPdfDocument(
        context: Context,
        report: LabReportEntity,
        settings: LabSettingsEntity,
    ): PdfDocument {
        val doc = PdfDocument()
        val template = report.templateEnum
        val results = ReportResultItem.listFromJson(report.resultsJson)
        val grouped = results.groupBy { it.department.ifBlank { "General" } }
        val logoBitmap = loadLogoBitmap(context)
        val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

        val rowHeight = when (template) {
            ReportTemplate.COMPACT_SINGLE -> 18f
            ReportTemplate.DETAILED_MULTIPAGE -> 28f
            else -> 22f
        }
        val contentBottomLimit = PAGE_HEIGHT - 125f

        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas
        var y = drawHeader(canvas, report, settings, template, logoBitmap, dateFmt, pageNumber)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_DARK
            textSize = if (template == ReportTemplate.COMPACT_SINGLE) 8.5f else 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val boldPaint = Paint(textPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_DARK
            textSize = if (template == ReportTemplate.COMPACT_SINGLE) 8.5f else 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val monoBoldPaint = Paint(monoPaint).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val methodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_MED
            textSize = 7.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }
        val linePaint = Paint().apply {
            color = SLATE_LIGHT
            strokeWidth = 0.8f
        }
        val bgPaint = Paint()

        fun ensureSpace(needed: Float) {
            if (y + needed > contentBottomLimit) {
                drawFooter(canvas, settings, pageNumber)
                doc.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                page = doc.startPage(pageInfo)
                canvas = page.canvas
                y = drawHeader(canvas, report, settings, template, logoBitmap, dateFmt, pageNumber)
            }
        }

        // Table columns
        val colTest = MARGIN + 6f
        val colValue = 285f
        val colUnit = 370f
        val colRef = 435f
        val tableRight = PAGE_WIDTH - MARGIN

        grouped.forEach { (dept, items) ->
            ensureSpace(50f)
            // Department strip
            bgPaint.color = if (template == ReportTemplate.MODERN_TEAL) TEAL else HEADER_BG
            canvas.drawRoundRect(RectF(MARGIN, y, tableRight, y + 20f), 4f, 4f, bgPaint)
            titlePaint.color = if (template == ReportTemplate.MODERN_TEAL) Color.WHITE else NAVY
            canvas.drawText(dept.uppercase(Locale.US), colTest, y + 13.5f, titlePaint)
            y += 24f

            // Column headers
            bgPaint.color = NAVY
            canvas.drawRect(MARGIN, y, tableRight, y + 18f, bgPaint)
            val thPaint = Paint(boldPaint).apply { color = Color.WHITE; textSize = 8.5f }
            canvas.drawText("TEST / PARAMETER", colTest, y + 12.5f, thPaint)
            canvas.drawText("RESULT", colValue, y + 12.5f, thPaint)
            canvas.drawText("UNIT", colUnit, y + 12.5f, thPaint)
            canvas.drawText("REFERENCE RANGE", colRef, y + 12.5f, thPaint)
            y += 18f

            items.forEachIndexed { idx, item ->
                val showMethod = template == ReportTemplate.DETAILED_MULTIPAGE && item.method.isNotBlank()
                val actualRowH = if (showMethod) rowHeight + 8f else rowHeight
                ensureSpace(actualRowH + 4f)

                if (idx % 2 == 1) {
                    bgPaint.color = ROW_ALT
                    canvas.drawRect(MARGIN, y, tableRight, y + actualRowH, bgPaint)
                }

                canvas.drawText(item.testName.take(40), colTest, y + 13f, textPaint)
                if (showMethod) {
                    canvas.drawText("Method: ${item.method}", colTest, y + 23f, methodPaint)
                }

                val isAbnormal = item.flag == ResultFlag.HIGH || item.flag == ResultFlag.LOW || item.flag == ResultFlag.CRITICAL
                val valPaint = if (isAbnormal) {
                    Paint(monoBoldPaint).apply { color = CRIMSON }
                } else {
                    monoPaint
                }
                val displayVal = if (item.flag.badge.isNotBlank() && item.flag != ResultFlag.NORMAL) {
                    "${item.value} [${item.flag.badge}]"
                } else {
                    item.value
                }
                canvas.drawText(displayVal.take(18), colValue, y + 13f, valPaint)
                canvas.drawText(item.unit.take(12), colUnit, y + 13f, textPaint)
                canvas.drawText(item.refRange.take(22), colRef, y + 13f, monoPaint)

                canvas.drawLine(MARGIN, y + actualRowH, tableRight, y + actualRowH, linePaint)
                y += actualRowH
            }
            y += 12f
        }

        // Remarks
        if (report.technicianNotes.isNotBlank() || report.pathologistNotes.isNotBlank()) {
            ensureSpace(58f)
            bgPaint.color = ROW_ALT
            canvas.drawRoundRect(RectF(MARGIN, y, tableRight, y + 48f), 4f, 4f, bgPaint)
            linePaint.color = TEAL
            linePaint.strokeWidth = 2.5f
            canvas.drawLine(MARGIN, y, MARGIN, y + 48f, linePaint)
            linePaint.color = SLATE_LIGHT
            linePaint.strokeWidth = 0.8f
            val rTitle = Paint(boldPaint).apply { color = NAVY; textSize = 9f }
            canvas.drawText("CLINICAL REMARKS / NOTES", colTest + 4f, y + 14f, rTitle)
            var ny = y + 27f
            if (report.technicianNotes.isNotBlank()) {
                canvas.drawText("Tech: ${report.technicianNotes.take(92)}", colTest + 4f, ny, textPaint)
                ny += 13f
            }
            if (report.pathologistNotes.isNotBlank()) {
                canvas.drawText("Pathologist: ${report.pathologistNotes.take(88)}", colTest + 4f, ny, textPaint)
            }
            y += 58f
        }

        // Signature block anchored above footer
        drawSignatureBlock(canvas, settings, report)
        drawFooter(canvas, settings, pageNumber)
        doc.finishPage(page)
        return doc
    }

    private fun drawHeader(
        canvas: Canvas,
        report: LabReportEntity,
        settings: LabSettingsEntity,
        template: ReportTemplate,
        logo: Bitmap?,
        dateFmt: SimpleDateFormat,
        pageNumber: Int,
    ): Float {
        var y = 26f
        val right = PAGE_WIDTH - MARGIN

        if (template == ReportTemplate.MODERN_TEAL) {
            val bannerPaint = Paint().apply {
                shader = LinearGradient(MARGIN, y, right, y + 66f, NAVY, TEAL, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(RectF(MARGIN, y, right, y + 68f), 8f, 8f, bannerPaint)
            if (logo != null) {
                val bg = Paint().apply { color = Color.WHITE }
                canvas.drawRoundRect(RectF(MARGIN + 10f, y + 10f, MARGIN + 58f, y + 58f), 6f, 6f, bg)
                canvas.drawBitmap(logo, null, Rect(MARGIN.toInt() + 13, y.toInt() + 13, MARGIN.toInt() + 55, y.toInt() + 55), null)
            }
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFE0F2FE.toInt()
                textSize = 8.5f
            }
            canvas.drawText(settings.labName.uppercase(Locale.US), MARGIN + 68f, y + 26f, brandPaint)
            canvas.drawText(settings.tagline, MARGIN + 68f, y + 40f, subPaint)
            canvas.drawText("${settings.address}  |  Ph: ${settings.phone}  |  Reg: ${settings.regNumber}", MARGIN + 68f, y + 54f, subPaint)
            y += 78f
        } else {
            if (logo != null) {
                canvas.drawBitmap(logo, null, Rect(MARGIN.toInt(), y.toInt(), MARGIN.toInt() + 52, y.toInt() + 52), null)
            }
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = NAVY
                textSize = 19f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEAL
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = SLATE_MED
                textSize = 8f
            }
            canvas.drawText(settings.labName.uppercase(Locale.US), MARGIN + 62f, y + 18f, brandPaint)
            canvas.drawText(settings.tagline, MARGIN + 62f, y + 32f, subPaint)
            canvas.drawText("${settings.address} • Ph: ${settings.phone} • Reg: ${settings.regNumber}", MARGIN + 62f, y + 46f, metaPaint)

            val div = Paint().apply { color = NAVY; strokeWidth = 2f }
            canvas.drawLine(MARGIN, y + 58f, right, y + 58f, div)
            val tealDiv = Paint().apply { color = TEAL; strokeWidth = 1f }
            canvas.drawLine(MARGIN, y + 61f, right, y + 61f, tealDiv)
            y += 70f
        }

        // Patient Information Box
        val boxPaint = Paint().apply { color = ROW_ALT }
        val strokePaint = Paint().apply {
            color = SLATE_LIGHT
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val boxHeight = 56f
        canvas.drawRoundRect(RectF(MARGIN, y, right, y + boxHeight), 5f, 5f, boxPaint)
        canvas.drawRoundRect(RectF(MARGIN, y, right, y + boxHeight), 5f, 5f, strokePaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_MED
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_DARK
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("PATIENT NAME", MARGIN + 10f, y + 14f, labelPaint)
        canvas.drawText(report.patientNameSnapshot, MARGIN + 10f, y + 26f, valPaint)
        canvas.drawText("AGE / GENDER", MARGIN + 10f, y + 39f, labelPaint)
        canvas.drawText(report.patientAgeGenderSnapshot, MARGIN + 10f, y + 50f, valPaint)

        canvas.drawText("PATIENT ID", 240f, y + 14f, labelPaint)
        canvas.drawText(report.patientCodeSnapshot, 240f, y + 26f, valPaint)
        canvas.drawText("REFERRED BY", 240f, y + 39f, labelPaint)
        canvas.drawText(report.referredBySnapshot, 240f, y + 50f, valPaint)

        canvas.drawText("REPORT NO.", 395f, y + 14f, labelPaint)
        canvas.drawText(report.reportNumber, 395f, y + 26f, valPaint)
        canvas.drawText("REPORT DATE (P.$pageNumber)", 395f, y + 39f, labelPaint)
        canvas.drawText(dateFmt.format(Date(report.createdAt)), 395f, y + 50f, valPaint)

        return y + boxHeight + 14f
    }

    private fun drawSignatureBlock(canvas: Canvas, settings: LabSettingsEntity, report: LabReportEntity) {
        val right = PAGE_WIDTH - MARGIN
        val y = PAGE_HEIGHT - 106f
        val line = Paint().apply { color = SLATE_MED; strokeWidth = 0.8f }
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_MED
            textSize = 8f
        }
        // Left: Tech
        canvas.drawLine(MARGIN, y + 24f, MARGIN + 150f, y + 24f, line)
        canvas.drawText(settings.labTechnicianName, MARGIN, y + 36f, bold)
        canvas.drawText("Checked By • Status: ${report.statusEnum.displayName}", MARGIN, y + 47f, sub)

        // Right: Pathologist
        canvas.drawLine(right - 170f, y + 24f, right, y + 24f, line)
        canvas.drawText(report.verifiedByName.ifBlank { settings.pathologistName }, right - 170f, y + 36f, bold)
        canvas.drawText(settings.pathologistQual, right - 170f, y + 47f, sub)
    }

    private fun drawFooter(canvas: Canvas, settings: LabSettingsEntity, pageNumber: Int) {
        val y = PAGE_HEIGHT - 36f
        val line = Paint().apply { color = TEAL; strokeWidth = 1f }
        canvas.drawLine(MARGIN, y - 10f, PAGE_WIDTH - MARGIN, y - 10f, line)
        val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_MED
            textSize = 7.2f
        }
        canvas.drawText(settings.footerNote.take(105), MARGIN, y + 2f, notePaint)
        canvas.drawText("ARPAN PATHO LAB  |  Page $pageNumber", PAGE_WIDTH - MARGIN - 115f, y + 14f, notePaint)
    }

    fun buildInvoicePdfDocument(
        context: Context,
        bill: BillingRecordEntity,
        settings: LabSettingsEntity,
    ): PdfDocument {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, 520, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas
        val right = PAGE_WIDTH - MARGIN
        val logo = loadLogoBitmap(context)
        val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

        var y = 28f
        if (logo != null) {
            canvas.drawBitmap(logo, null, Rect(MARGIN.toInt(), y.toInt(), MARGIN.toInt() + 44, y.toInt() + 44), null)
        }
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY
            textSize = 17f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SLATE_MED; textSize = 8.5f }
        canvas.drawText(settings.labName.uppercase(Locale.US), MARGIN + 54f, y + 16f, title)
        canvas.drawText("PAYMENT RECEIPT / INVOICE • ${settings.phone}", MARGIN + 54f, y + 30f, sub)
        y += 58f

        val line = Paint().apply { color = NAVY; strokeWidth = 1.5f }
        canvas.drawLine(MARGIN, y, right, y, line)
        y += 18f

        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_DARK
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SLATE_DARK; textSize = 9.5f }
        canvas.drawText("Invoice: ${bill.invoiceNumber}", MARGIN, y, bold)
        canvas.drawText("Date: ${fmt.format(Date(bill.createdAt))}", 350f, y, text)
        y += 16f
        canvas.drawText("Patient: ${bill.patientNameSnapshot} (${bill.patientCodeSnapshot})", MARGIN, y, text)
        canvas.drawText("Mode: ${bill.paymentMode} • ${bill.paymentStatusEnum.displayName}", 350f, y, bold)
        y += 24f

        val bg = Paint().apply { color = NAVY }
        canvas.drawRect(MARGIN, y, right, y + 20f, bg)
        val th = Paint(bold).apply { color = Color.WHITE; textSize = 9f }
        canvas.drawText("DESCRIPTION", MARGIN + 8f, y + 13.5f, th)
        canvas.drawText("AMOUNT (INR)", right - 95f, y + 13.5f, th)
        y += 24f

        val items = BillingLineItem.listFromJson(bill.itemsJson)
        items.forEach { item ->
            canvas.drawText(item.testName.take(55), MARGIN + 8f, y + 12f, text)
            canvas.drawText(String.format(Locale.US, "₹ %.2f", item.amount), right - 95f, y + 12f, text)
            y += 20f
        }
        y += 10f
        canvas.drawLine(MARGIN, y, right, y, Paint().apply { color = SLATE_LIGHT; strokeWidth = 1f })
        y += 18f
        canvas.drawText("Subtotal:", 360f, y, text)
        canvas.drawText(String.format(Locale.US, "₹ %.2f", bill.subtotal), right - 95f, y, text)
        y += 16f
        canvas.drawText("Discount:", 360f, y, text)
        canvas.drawText(String.format(Locale.US, "- ₹ %.2f", bill.discount), right - 95f, y, text)
        y += 18f
        canvas.drawText("Net Total:", 360f, y, bold)
        canvas.drawText(String.format(Locale.US, "₹ %.2f", bill.netTotal), right - 95f, y, bold)
        y += 16f
        canvas.drawText("Paid:", 360f, y, text)
        canvas.drawText(String.format(Locale.US, "₹ %.2f", bill.paidAmount), right - 95f, y, text)
        y += 16f
        val duePaint = Paint(bold).apply { color = if (bill.dueAmount > 0.01) CRIMSON else TEAL }
        canvas.drawText("Balance Due:", 360f, y, duePaint)
        canvas.drawText(String.format(Locale.US, "₹ %.2f", bill.dueAmount), right - 95f, y, duePaint)

        doc.finishPage(page)
        return doc
    }

    fun writeDocumentToStream(doc: PdfDocument, outputStream: OutputStream) {
        try {
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    fun shareReportPdf(context: Context, report: LabReportEntity, settings: LabSettingsEntity) {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = report.reportNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "$safeName.pdf")
        val doc = buildReportPdfDocument(context, report, settings)
        FileOutputStream(file).use { writeDocumentToStream(doc, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${settings.labName} — ${report.reportNumber} (${report.patientNameSnapshot})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Lab Report PDF"))
    }

    fun printReport(context: Context, report: LabReportEntity, settings: LabSettingsEntity) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val jobName = "${settings.labName} - ${report.reportNumber}"
        val adapter = object : PrintDocumentAdapter() {
            private var pdfDoc: PdfDocument? = null

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                pdfDoc = buildReportPdfDocument(context, report, settings)
                val info = PrintDocumentInfo.Builder("${report.reportNumber}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pdfDoc?.pages?.size ?: 1)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onWriteCancelled()
                    return
                }
                try {
                    destination?.let { pfd ->
                        FileOutputStream(pfd.fileDescriptor).use { out ->
                            pdfDoc?.writeTo(out)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                } finally {
                    pdfDoc?.close()
                    pdfDoc = null
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }

    private fun loadLogoBitmap(context: Context): Bitmap? = try {
        BitmapFactory.decodeResource(context.resources, R.drawable.img_arpan_logo_original)
    } catch (_: Exception) {
        null
    }
}
