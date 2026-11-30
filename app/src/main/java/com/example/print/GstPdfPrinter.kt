package com.example.print

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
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
import android.util.Base64
import com.example.domain.GstCalculator
import com.example.domain.Gstr1Report
import com.example.domain.Gstr2Report
import com.example.domain.Gstr3bSummary
import com.example.model.Company
import com.example.model.Invoice
import com.example.model.LineItem
import com.example.model.Quotation
import java.io.FileOutputStream

object GstPdfPrinter {

    fun decodeLogoBitmap(logoBase64: String): Bitmap? {
        if (logoBase64.isBlank()) return null
        return try {
            val raw = logoBase64.substringAfter("base64,", logoBase64)
            val bytes = Base64.decode(raw, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun printInvoice(context: Context, company: Company, invoice: Invoice) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "TaxInvoice_${invoice.invoiceNumber}"
        printManager.print(
            jobName,
            GstDocumentPrintAdapter(
                jobName = jobName,
                renderPage = { canvas, width, height ->
                    drawTaxDocument(
                        canvas = canvas,
                        width = width,
                        height = height,
                        title = "TAX INVOICE",
                        docNumber = invoice.invoiceNumber,
                        dateLabel = "Date: ${GstCalculator.formatDate(invoice.dateMillis)}",
                        secondaryDateLabel = if (invoice.dueDateMillis > 0L) "Due: ${GstCalculator.formatDate(invoice.dueDateMillis)}" else "",
                        company = company,
                        partyName = invoice.partyName,
                        partyGstin = invoice.partyGstin,
                        placeOfSupply = "${invoice.placeOfSupplyCode} - ${invoice.placeOfSupplyName}",
                        supplyMeta = "${invoice.supplyCategory} | ${if (invoice.interState) "Inter-State (IGST)" else "Intra-State (CGST+SGST)"} | RCM: ${if (invoice.reverseCharge) "Yes" else "No"}",
                        items = invoice.items,
                        taxableTotal = invoice.taxableTotal,
                        cgstTotal = invoice.cgstTotal,
                        sgstTotal = invoice.sgstTotal,
                        igstTotal = invoice.igstTotal,
                        cessTotal = invoice.cessTotal,
                        roundOff = invoice.roundOff,
                        grandTotal = invoice.grandTotal,
                        notes = invoice.notes
                    )
                }
            ),
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build()
        )
    }

    fun printQuotation(context: Context, company: Company, quotation: Quotation) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "Quotation_${quotation.quotationNumber}"
        printManager.print(
            jobName,
            GstDocumentPrintAdapter(
                jobName = jobName,
                renderPage = { canvas, width, height ->
                    drawTaxDocument(
                        canvas = canvas,
                        width = width,
                        height = height,
                        title = "QUOTATION / ESTIMATE",
                        docNumber = quotation.quotationNumber,
                        dateLabel = "Date: ${GstCalculator.formatDate(quotation.dateMillis)}",
                        secondaryDateLabel = if (quotation.validUntilMillis > 0L) "Valid Until: ${GstCalculator.formatDate(quotation.validUntilMillis)}" else "",
                        company = company,
                        partyName = quotation.partyName,
                        partyGstin = quotation.partyGstin,
                        placeOfSupply = "${quotation.placeOfSupplyCode} - ${quotation.placeOfSupplyName}",
                        supplyMeta = "Status: ${quotation.status} | ${if (quotation.interState) "Inter-State (IGST)" else "Intra-State (CGST+SGST)"}",
                        items = quotation.items,
                        taxableTotal = quotation.taxableTotal,
                        cgstTotal = quotation.cgstTotal,
                        sgstTotal = quotation.sgstTotal,
                        igstTotal = quotation.igstTotal,
                        cessTotal = quotation.cessTotal,
                        roundOff = quotation.roundOff,
                        grandTotal = quotation.grandTotal,
                        notes = quotation.notes
                    )
                }
            ),
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build()
        )
    }

    fun printGstReport(
        context: Context,
        company: Company,
        periodLabel: String,
        gstr1: Gstr1Report,
        gstr2: Gstr2Report,
        gstr3b: Gstr3bSummary
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "GST_Return_Summary_${company.name.take(15)}"
        printManager.print(
            jobName,
            GstDocumentPrintAdapter(
                jobName = jobName,
                renderPage = { canvas, width, height ->
                    drawGstReportPage(canvas, width, height, company, periodLabel, gstr1, gstr2, gstr3b)
                }
            ),
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build()
        )
    }

    private fun drawTaxDocument(
        canvas: Canvas,
        width: Int,
        height: Int,
        title: String,
        docNumber: String,
        dateLabel: String,
        secondaryDateLabel: String,
        company: Company,
        partyName: String,
        partyGstin: String,
        placeOfSupply: String,
        supplyMeta: String,
        items: List<LineItem>,
        taxableTotal: Double,
        cgstTotal: Double,
        sgstTotal: Double,
        igstTotal: Double,
        cessTotal: Double,
        roundOff: Double,
        grandTotal: Double,
        notes: String
    ) {
        val margin = 32f
        val contentWidth = width - margin * 2
        val teal = Color.rgb(15, 61, 62)
        val darkInk = Color.rgb(15, 23, 42)
        val mutedInk = Color.rgb(71, 85, 105)
        val borderGray = Color.rgb(203, 213, 225)
        val softBg = Color.rgb(241, 245, 249)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = teal
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 9.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 8.5f
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderGray
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = softBg
            style = Paint.Style.FILL
        }

        var y = margin + 8f

        // Header: Optional Logo + Company Info + Title Badge
        val logoBitmap = decodeLogoBitmap(company.logoBase64)
        var textStartX = margin
        if (logoBitmap != null) {
            val logoSize = 52
            canvas.drawBitmap(
                logoBitmap,
                null,
                Rect(margin.toInt(), y.toInt(), (margin + logoSize).toInt(), (y + logoSize).toInt()),
                null
            )
            textStartX = margin + logoSize + 12f
        }

        canvas.drawText(company.name, textStartX, y + 14f, titlePaint)
        var cy = y + 28f
        if (company.gstin.isNotBlank()) {
            canvas.drawText("GSTIN: ${company.gstin}  |  State: ${company.stateCode}-${company.stateName}", textStartX, cy, bodyPaint)
            cy += 13f
        } else {
            canvas.drawText("State: ${company.stateCode}-${company.stateName}", textStartX, cy, bodyPaint)
            cy += 13f
        }
        if (company.address.isNotBlank()) {
            canvas.drawText(company.address.take(65), textStartX, cy, mutedPaint)
            cy += 12f
        }
        val contactLine = listOfNotNull(
            company.phone.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
            company.email.takeIf { it.isNotBlank() }
        ).joinToString("  |  ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine, textStartX, cy, mutedPaint)
            cy += 12f
        }

        // Right-aligned Document Badge
        val rightX = width - margin
        titlePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(title, rightX, y + 14f, titlePaint)
        titlePaint.textAlign = Paint.Align.LEFT

        headingPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(docNumber, rightX, y + 30f, headingPaint)
        headingPaint.textAlign = Paint.Align.LEFT

        mutedPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(dateLabel, rightX, y + 43f, mutedPaint)
        if (secondaryDateLabel.isNotBlank()) {
            canvas.drawText(secondaryDateLabel, rightX, y + 55f, mutedPaint)
        }
        mutedPaint.textAlign = Paint.Align.LEFT

        y = maxOf(cy, y + 66f) + 10f
        canvas.drawLine(margin, y, rightX, y, linePaint)
        y += 14f

        // Bill To & Supply Metadata Box
        canvas.drawRect(margin, y, rightX, y + 58f, fillPaint)
        canvas.drawRect(margin, y, rightX, y + 58f, linePaint)
        canvas.drawText("BILL TO:", margin + 8f, y + 14f, mutedPaint)
        canvas.drawText(partyName, margin + 8f, y + 28f, headingPaint)
        val partySub = if (partyGstin.isNotBlank()) "GSTIN: $partyGstin" else "Unregistered / Consumer"
        canvas.drawText(partySub, margin + 8f, y + 42f, bodyPaint)
        canvas.drawText("Place of Supply: $placeOfSupply", margin + 8f, y + 53f, mutedPaint)

        mutedPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(supplyMeta, rightX - 8f, y + 16f, mutedPaint)
        mutedPaint.textAlign = Paint.Align.LEFT

        y += 72f

        // Items Table Header
        val colName = margin + 4f
        val colHsn = margin + 175f
        val colQty = margin + 225f
        val colRate = margin + 275f
        val colTaxable = margin + 335f
        val colGst = margin + 405f
        val colTotal = rightX - 4f

        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = teal; style = Paint.Style.FILL }
        val headerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawRect(margin, y, rightX, y + 22f, headerBg)
        canvas.drawText("Item / Description", colName, y + 14f, headerText)
        canvas.drawText("HSN", colHsn, y + 14f, headerText)
        canvas.drawText("Qty", colQty, y + 14f, headerText)
        canvas.drawText("Rate", colRate, y + 14f, headerText)
        canvas.drawText("Taxable", colTaxable, y + 14f, headerText)
        canvas.drawText("GST Split", colGst, y + 14f, headerText)
        headerText.textAlign = Paint.Align.RIGHT
        canvas.drawText("Total", colTotal, y + 14f, headerText)
        headerText.textAlign = Paint.Align.LEFT
        y += 22f

        items.take(18).forEachIndexed { idx, item ->
            val rowH = 26f
            if (idx % 2 == 1) {
                canvas.drawRect(margin, y, rightX, y + rowH, fillPaint)
            }
            canvas.drawLine(margin, y + rowH, rightX, y + rowH, linePaint)
            canvas.drawText(item.name.take(28), colName, y + 11f, bodyPaint)
            if (item.discountPercent > 0) {
                canvas.drawText("Disc: ${GstCalculator.formatCompactNumber(item.discountPercent)}%", colName, y + 21f, mutedPaint)
            }
            canvas.drawText(item.hsnCode, colHsn, y + 14f, bodyPaint)
            canvas.drawText("${GstCalculator.formatCompactNumber(item.quantity)} ${item.unit}", colQty, y + 14f, bodyPaint)
            canvas.drawText(String.format("%.2f", item.rate), colRate, y + 14f, bodyPaint)
            canvas.drawText(String.format("%.2f", item.taxableAmount), colTaxable, y + 14f, bodyPaint)

            val gstLabel = if (item.igstAmount > 0.0) {
                "IGST ${GstCalculator.formatCompactNumber(item.gstRate)}%: ${String.format("%.2f", item.igstAmount)}"
            } else {
                val half = GstCalculator.formatCompactNumber(item.gstRate / 2.0)
                "C+S $half%: ${String.format("%.2f", item.cgstAmount + item.sgstAmount)}"
            }
            canvas.drawText(gstLabel, colGst, y + 14f, mutedPaint)

            bodyPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(String.format("%.2f", item.totalAmount), colTotal, y + 14f, bodyPaint)
            bodyPaint.textAlign = Paint.Align.LEFT
            y += rowH
        }
        if (items.size > 18) {
            canvas.drawText("+ ${items.size - 18} more line items", margin + 4f, y + 14f, mutedPaint)
            y += 18f
        }

        y += 14f

        // Bottom Left: Amount in Words & Bank Details; Bottom Right: Tax Totals
        val splitX = margin + contentWidth * 0.56f
        val leftStartY = y

        canvas.drawText("Amount in Words:", margin, y + 10f, mutedPaint)
        canvas.drawText(GstCalculator.amountInWords(grandTotal).take(58), margin, y + 23f, bodyPaint)
        var bankY = y + 40f
        if (company.bankName.isNotBlank() || company.accountNumber.isNotBlank() || company.upiId.isNotBlank()) {
            canvas.drawText("BANK DETAILS:", margin, bankY, headingPaint)
            bankY += 13f
            if (company.bankName.isNotBlank()) {
                canvas.drawText("Bank: ${company.bankName} (${company.branchName})", margin, bankY, bodyPaint)
                bankY += 12f
            }
            if (company.accountHolder.isNotBlank()) {
                canvas.drawText("A/C Name: ${company.accountHolder}", margin, bankY, bodyPaint)
                bankY += 12f
            }
            if (company.accountNumber.isNotBlank()) {
                canvas.drawText("A/C No: ${company.accountNumber}  |  IFSC: ${company.ifscCode}", margin, bankY, bodyPaint)
                bankY += 12f
            }
            if (company.upiId.isNotBlank()) {
                canvas.drawText("UPI ID: ${company.upiId}", margin, bankY, bodyPaint)
                bankY += 12f
            }
        }
        if (notes.isNotBlank()) {
            bankY += 6f
            canvas.drawText("Notes: ${notes.take(80)}", margin, bankY, mutedPaint)
        }

        // Totals Box
        var ty = leftStartY
        fun drawTotalRow(label: String, value: Double, bold: Boolean = false) {
            val p = if (bold) headingPaint else bodyPaint
            canvas.drawText(label, splitX, ty + 12f, p)
            p.textAlign = Paint.Align.RIGHT
            canvas.drawText(GstCalculator.formatInr(value), rightX, ty + 12f, p)
            p.textAlign = Paint.Align.LEFT
            ty += 16f
        }

        drawTotalRow("Taxable Value", taxableTotal)
        if (cgstTotal > 0.0) drawTotalRow("CGST", cgstTotal)
        if (sgstTotal > 0.0) drawTotalRow("SGST / UTGST", sgstTotal)
        if (igstTotal > 0.0) drawTotalRow("IGST", igstTotal)
        if (cessTotal > 0.0) drawTotalRow("Cess", cessTotal)
        if (roundOff != 0.0) drawTotalRow("Round Off", roundOff)
        canvas.drawLine(splitX, ty + 2f, rightX, ty + 2f, linePaint)
        ty += 8f
        drawTotalRow("GRAND TOTAL", grandTotal, bold = true)

        // Footer Signatory
        val footerY = height - margin - 24f
        canvas.drawLine(margin, footerY - 14f, rightX, footerY - 14f, linePaint)
        canvas.drawText("Generated via TaxLedger GST", margin, footerY, mutedPaint)
        headingPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("For ${company.name} (Authorised Signatory)", rightX, footerY, headingPaint)
        headingPaint.textAlign = Paint.Align.LEFT
    }

    private fun drawGstReportPage(
        canvas: Canvas,
        width: Int,
        height: Int,
        company: Company,
        periodLabel: String,
        gstr1: Gstr1Report,
        gstr2: Gstr2Report,
        gstr3b: Gstr3bSummary
    ) {
        val margin = 36f
        val rightX = width - margin
        val teal = Color.rgb(15, 61, 62)
        val darkInk = Color.rgb(15, 23, 42)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(203, 213, 225); strokeWidth = 1f }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = teal; textSize = 16f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = teal; textSize = 12f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkInk; textSize = 10f }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk; textSize = 10.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var y = margin + 12f
        canvas.drawText("${company.name} — GST Compliance Return Summary", margin, y, titlePaint)
        y += 18f
        canvas.drawText("GSTIN: ${company.gstin.ifBlank { "Unregistered" }}  |  Period: $periodLabel", margin, y, bodyPaint)
        y += 12f
        canvas.drawLine(margin, y, rightX, y, linePaint)
        y += 22f

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            val p = if (bold) boldPaint else bodyPaint
            canvas.drawText(label, margin, y, p)
            p.textAlign = Paint.Align.RIGHT
            canvas.drawText(value, rightX, y, p)
            p.textAlign = Paint.Align.LEFT
            y += 16f
        }

        canvas.drawText("1. GSTR-1 (Outward Supplies)", margin, y, sectionPaint)
        y += 18f
        drawRow("B2B Invoices (${gstr1.b2bInvoices.size} invoices) Taxable", GstCalculator.formatInr(gstr1.b2bTaxable))
        drawRow("B2B Tax (CGST + SGST + IGST)", GstCalculator.formatInr(gstr1.b2bCgst + gstr1.b2bSgst + gstr1.b2bIgst))
        drawRow("B2C Taxable Supplies", GstCalculator.formatInr(gstr1.b2cTaxable))
        drawRow("Total Outward Value", GstCalculator.formatInr(gstr1.grandTotal), bold = true)
        y += 12f

        canvas.drawText("2. GSTR-2 (Inward Supplies & Eligible ITC)", margin, y, sectionPaint)
        y += 18f
        drawRow("B2B Inward Bills (${gstr2.b2bPurchases.size} bills)", GstCalculator.formatInr(gstr2.eligibleTaxable))
        drawRow("Eligible CGST ITC", GstCalculator.formatInr(gstr2.eligibleCgstItc))
        drawRow("Eligible SGST ITC", GstCalculator.formatInr(gstr2.eligibleSgstItc))
        drawRow("Eligible IGST ITC", GstCalculator.formatInr(gstr2.eligibleIgstItc))
        drawRow("Total Eligible ITC", GstCalculator.formatInr(gstr2.totalEligibleItc), bold = true)
        y += 12f

        canvas.drawText("3. GSTR-3B Net Liability Summary", margin, y, sectionPaint)
        y += 18f
        drawRow("Total Output GST Liability", GstCalculator.formatInr(gstr3b.totalOutputTax))
        drawRow("Total Input Tax Credit (ITC)", GstCalculator.formatInr(gstr3b.totalInputItc))
        drawRow("Net IGST Payable", GstCalculator.formatInr(gstr3b.netIgstPayable))
        drawRow("Net CGST Payable", GstCalculator.formatInr(gstr3b.netCgstPayable))
        drawRow("Net SGST Payable", GstCalculator.formatInr(gstr3b.netSgstPayable))
        drawRow("Total Net Tax Payable", GstCalculator.formatInr(gstr3b.totalNetTaxPayable), bold = true)
        drawRow("Excess ITC Carried Forward", GstCalculator.formatInr(gstr3b.carriedForwardItc))

        val footerY = height - margin
        canvas.drawText("Generated via TaxLedger GST", margin, footerY, bodyPaint)
    }
}

private class GstDocumentPrintAdapter(
    private val jobName: String,
    private val renderPage: (Canvas, Int, Int) -> Unit
) : PrintDocumentAdapter() {

    private var pageWidth = 595
    private var pageHeight = 842

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder("$jobName.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(1)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        val pdfDocument = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            renderPage(page.canvas, pageWidth, pageHeight)
            pdfDocument.finishPage(page)

            FileOutputStream(destination.fileDescriptor).use { out ->
                pdfDocument.writeTo(out)
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        } finally {
            pdfDocument.close()
        }
    }
}
