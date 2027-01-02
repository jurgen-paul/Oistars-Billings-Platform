package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.Invoice
import com.example.data.model.InvoiceItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

object PdfInvoiceExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 30f
    private const val MAX_CONTENT_Y = 780f
    private const val FOOTER_Y = 815f

    internal fun sanitizeFilename(invoiceNumber: String): String {
        val cleaned = invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_").trim('_')
        return if (cleaned.isEmpty()) "invoice" else cleaned.take(64)
    }

    private fun truncateToWidth(paint: Paint, text: String, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return if (end > 0) text.substring(0, end) + ellipsis else ellipsis
    }

    private fun wrapText(paint: Paint, text: String, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        text.split('\n').forEach { paragraph ->
            if (paragraph.isBlank()) {
                lines.add("")
                return@forEach
            }
            var current = ""
            paragraph.split(' ').forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) lines.add(current)
                    current = word
                }
            }
            if (current.isNotEmpty()) lines.add(current)
        }
        return lines
    }

    fun generateInvoicePdf(context: Context, invoice: Invoice, items: List<InvoiceItem>): File? {
        val pdfDocument = PdfDocument()
        return try {
            val currency = Money.normalizeCurrency(invoice.currency)
            val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            var pageNumber = 1

            fun startNewPage(): Pair<PdfDocument.Page, Canvas> {
                val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber++).create()
                val page = pdfDocument.startPage(info)
                page.canvas.drawColor(Color.WHITE)
                return page to page.canvas
            }

            fun drawFooter(canvas: Canvas, pageIdx: Int) {
                paint.color = Color.parseColor("#74796D")
                paint.textSize = 9f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                canvas.drawText(
                    "Thank you for choosing Oistars Billing. Please retain this PDF for your records.",
                    MARGIN_X,
                    FOOTER_Y,
                    paint
                )
                canvas.drawText("Page $pageIdx", 530f, FOOTER_Y, paint)
            }

            fun drawTableHeader(canvas: Canvas, y: Float) {
                paint.color = Color.parseColor("#F0F5EB")
                canvas.drawRoundRect(MARGIN_X, y - 15f, 565f, y + 12f, 6f, 6f, paint)
                paint.color = Color.parseColor("#101F0A")
                paint.textSize = 10f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText("DESCRIPTION", 40f, y, paint)
                canvas.drawText("QTY", 305f, y, paint)
                canvas.drawText("UNIT PRICE", 375f, y, paint)
                canvas.drawText("TOTAL", 485f, y, paint)
            }

            var (page, canvas) = startNewPage()

            // Header banner
            paint.color = Color.parseColor("#386B1F")
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 100f, paint)

            paint.color = Color.WHITE
            paint.textSize = 22f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("OISTARS BILLING", MARGIN_X, 45f, paint)

            paint.textSize = 12f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText("Automated Small Business Invoice", MARGIN_X, 68f, paint)

            paint.color = Color.parseColor("#D7E8CD")
            canvas.drawRoundRect(390f, 25f, 565f, 75f, 12f, 12f, paint)

            paint.color = Color.parseColor("#101F0A")
            paint.textSize = 12f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(truncateToWidth(paint, invoice.invoiceNumber, 155f), 402f, 55f, paint)

            // Meta info
            paint.color = Color.parseColor("#191C19")
            paint.textSize = 11f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            var currentY = 130f

            canvas.drawText("Issue Date: ${dateFormat.format(Date(invoice.issueDate))}", MARGIN_X, currentY, paint)
            canvas.drawText("Due Date: ${dateFormat.format(Date(invoice.dueDate))}", 200f, currentY, paint)
            canvas.drawText("Status: ${invoice.status.uppercase(Locale.getDefault())}", 410f, currentY, paint)

            currentY += 22f
            paint.color = Color.parseColor("#DCE5D5")
            paint.strokeWidth = 1f
            canvas.drawLine(MARGIN_X, currentY, 565f, currentY, paint)

            currentY += 25f
            paint.color = Color.parseColor("#386B1F")
            paint.textSize = 12f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("BILLED TO:", MARGIN_X, currentY, paint)

            currentY += 18f
            paint.color = Color.parseColor("#191C19")
            paint.textSize = 14f
            canvas.drawText(truncateToWidth(paint, invoice.clientName, 520f), MARGIN_X, currentY, paint)

            currentY += 16f
            paint.textSize = 11f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(truncateToWidth(paint, "Email: ${invoice.clientEmail}", 520f), MARGIN_X, currentY, paint)

            currentY += 28f
            drawTableHeader(canvas, currentY)
            currentY += 26f

            // Paginated line items
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.textSize = 10.5f

            items.forEach { item ->
                if (currentY + 28f > MAX_CONTENT_Y) {
                    drawFooter(canvas, pageNumber - 1)
                    pdfDocument.finishPage(page)
                    val next = startNewPage()
                    page = next.first
                    canvas = next.second
                    currentY = 50f
                    drawTableHeader(canvas, currentY)
                    currentY += 26f
                }

                paint.color = Color.parseColor("#191C19")
                canvas.drawText(truncateToWidth(paint, item.itemTitle, 255f), 40f, currentY, paint)
                canvas.drawText(Money.formatQuantity(item.quantityMilli), 305f, currentY, paint)
                canvas.drawText(Money.format(item.unitPriceMinor, currency), 375f, currentY, paint)
                canvas.drawText(Money.format(item.totalPriceMinor, currency), 485f, currentY, paint)

                currentY += 14f
                paint.color = Color.parseColor("#EEEEEE")
                canvas.drawLine(MARGIN_X, currentY - 4f, 565f, currentY - 4f, paint)
                currentY += 14f
            }

            // Summary Box (move to next page if insufficient room)
            val summaryHeight = if (invoice.discountAmountMinor > 0L) 150f else 130f
            if (currentY + summaryHeight > MAX_CONTENT_Y) {
                drawFooter(canvas, pageNumber - 1)
                pdfDocument.finishPage(page)
                val next = startNewPage()
                page = next.first
                canvas = next.second
                currentY = 40f
            }

            currentY += 8f
            val summaryTop = currentY
            paint.color = Color.parseColor("#FBFDF8")
            canvas.drawRoundRect(300f, summaryTop, 565f, summaryTop + summaryHeight, 12f, 12f, paint)
            paint.color = Color.parseColor("#DCE5D5")
            paint.style = Paint.Style.STROKE
            canvas.drawRoundRect(300f, summaryTop, 565f, summaryTop + summaryHeight, 12f, 12f, paint)
            paint.style = Paint.Style.FILL

            var summaryY = summaryTop + 22f
            paint.textSize = 11f
            paint.color = Color.parseColor("#74796D")
            canvas.drawText("Subtotal:", 315f, summaryY, paint)
            paint.color = Color.parseColor("#191C19")
            canvas.drawText(Money.format(invoice.subtotalMinor, currency), 460f, summaryY, paint)

            summaryY += 20f
            paint.color = Color.parseColor("#74796D")
            canvas.drawText("Tax:", 315f, summaryY, paint)
            paint.color = Color.parseColor("#191C19")
            canvas.drawText(Money.format(invoice.taxAmountMinor, currency), 460f, summaryY, paint)

            if (invoice.discountAmountMinor > 0L) {
                summaryY += 20f
                paint.color = Color.parseColor("#74796D")
                canvas.drawText("Discount:", 315f, summaryY, paint)
                paint.color = Color.parseColor("#386B1F")
                canvas.drawText("-${Money.format(invoice.discountAmountMinor, currency)}", 460f, summaryY, paint)
            }

            summaryY += 22f
            paint.color = Color.parseColor("#386B1F")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 12f
            canvas.drawText("Total Amount:", 315f, summaryY, paint)
            canvas.drawText(Money.format(invoice.totalAmountMinor, currency), 460f, summaryY, paint)

            summaryY += 20f
            paint.color = Color.parseColor("#74796D")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.textSize = 11f
            canvas.drawText("Amount Paid:", 315f, summaryY, paint)
            paint.color = Color.parseColor("#2E7D32")
            canvas.drawText(Money.format(invoice.amountPaidMinor, currency), 460f, summaryY, paint)

            summaryY += 20f
            val balanceDueMinor = (invoice.totalAmountMinor - invoice.amountPaidMinor).coerceAtLeast(0L)
            paint.color = Color.parseColor("#BA1A1A")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("Balance Due:", 315f, summaryY, paint)
            canvas.drawText(Money.format(balanceDueMinor, currency), 460f, summaryY, paint)

            currentY = summaryTop + summaryHeight + 22f

            // Wrapped Notes Section
            if (invoice.notes.isNotBlank()) {
                paint.textSize = 10f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                val noteLines = wrapText(paint, invoice.notes, 535f)
                if (currentY + 24f + (noteLines.size * 14f) > MAX_CONTENT_Y) {
                    drawFooter(canvas, pageNumber - 1)
                    pdfDocument.finishPage(page)
                    val next = startNewPage()
                    page = next.first
                    canvas = next.second
                    currentY = 40f
                }

                paint.color = Color.parseColor("#386B1F")
                paint.textSize = 12f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText("Notes & Payment Terms:", MARGIN_X, currentY, paint)
                currentY += 16f

                paint.color = Color.parseColor("#191C19")
                paint.textSize = 10f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                noteLines.forEach { line ->
                    if (currentY + 14f > MAX_CONTENT_Y) {
                        drawFooter(canvas, pageNumber - 1)
                        pdfDocument.finishPage(page)
                        val next = startNewPage()
                        page = next.first
                        canvas = next.second
                        currentY = 40f
                    }
                    canvas.drawText(line, MARGIN_X, currentY, paint)
                    currentY += 14f
                }
            }

            drawFooter(canvas, pageNumber - 1)
            pdfDocument.finishPage(page)

            val pdfDir = File(context.cacheDir, "invoices").apply { if (!exists()) mkdirs() }
            val pdfFile = File(pdfDir, "Invoice_${sanitizeFilename(invoice.invoiceNumber)}.pdf")

            FileOutputStream(pdfFile).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            pdfDocument.close()
        }
    }

    suspend fun sendInvoiceByEmail(context: Context, invoice: Invoice, items: List<InvoiceItem>) {
        val pdfFile = withContext(Dispatchers.IO) { generateInvoicePdf(context, invoice, items) }
        if (pdfFile == null || !pdfFile.exists()) {
            Toast.makeText(context, "Failed to generate Invoice PDF", Toast.LENGTH_SHORT).show()
            return
        }

        val balanceDueMinor = (invoice.totalAmountMinor - invoice.amountPaidMinor).coerceAtLeast(0L)
        val currency = Money.normalizeCurrency(invoice.currency)

        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val emailIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(invoice.clientEmail))
                putExtra(Intent.EXTRA_SUBJECT, "Invoice ${invoice.invoiceNumber} from Oistars Billing")
                putExtra(
                    Intent.EXTRA_TEXT,
                    """
                    Hello ${invoice.clientName},

                    Please find attached your invoice details for ${invoice.invoiceNumber}.

                    Invoice Details:
                    ---------------------------------------
                    Invoice #: ${invoice.invoiceNumber}
                    Client: ${invoice.clientName}
                    Total Amount: ${Money.format(invoice.totalAmountMinor, currency)}
                    Amount Paid: ${Money.format(invoice.amountPaidMinor, currency)}
                    Balance Due: ${Money.format(balanceDueMinor, currency)}
                    Status: ${invoice.status}

                    Thank you for your business!

                    Best regards,
                    Oistars Billing Team
                    """.trimIndent()
                )
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(emailIntent, "Send Invoice via Mail")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            Toast.makeText(context, "Preparing mail with PDF attached...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Error sending invoice: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    suspend fun exportAndSharePdf(context: Context, invoice: Invoice, items: List<InvoiceItem>) {
        val pdfFile = withContext(Dispatchers.IO) { generateInvoicePdf(context, invoice, items) }
        if (pdfFile == null || !pdfFile.exists()) {
            Toast.makeText(context, "Failed to export PDF", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Invoice ${invoice.invoiceNumber}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Export Invoice PDF")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            Toast.makeText(context, "Exported PDF to ${pdfFile.name}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Error exporting PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
