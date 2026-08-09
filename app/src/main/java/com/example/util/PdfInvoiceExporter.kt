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
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

object PdfInvoiceExporter {

    fun generateInvoicePdf(context: Context, invoice: Invoice, items: List<InvoiceItem>): File? {
        return try {
            val pdfDocument = PdfDocument()
            // Standard A4 dimensions in points: 595 x 842
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val paint = Paint()
            val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

            // Background canvas
            canvas.drawColor(Color.WHITE)

            // Header banner background (#386B1F - Sleek Forest Green)
            paint.color = Color.parseColor("#386B1F")
            canvas.drawRect(0f, 0f, 595f, 100f, paint)

            // Header Title Text
            paint.color = Color.WHITE
            paint.textSize = 22f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("OISTARS BILLING", 30f, 45f, paint)

            paint.textSize = 12f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText("Automated Small Business Invoice", 30f, 68f, paint)

            // Invoice Badge/Number on Header
            paint.color = Color.parseColor("#D7E8CD")
            canvas.drawRoundRect(410f, 25f, 565f, 75f, 12f, 12f, paint)

            paint.color = Color.parseColor("#101F0A")
            paint.textSize = 13f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(invoice.invoiceNumber, 425f, 55f, paint)

            // Invoice Meta Info (Issue Date, Due Date, Status)
            paint.color = Color.parseColor("#191C19")
            paint.textSize = 11f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            var currentY = 130f

            canvas.drawText("Issue Date: ${dateFormat.format(Date(invoice.issueDate))}", 30f, currentY, paint)
            canvas.drawText("Due Date: ${dateFormat.format(Date(invoice.dueDate))}", 200f, currentY, paint)
            canvas.drawText("Status: ${invoice.status.uppercase(Locale.getDefault())}", 420f, currentY, paint)

            currentY += 25f
            // Horizontal divider line
            paint.color = Color.parseColor("#DCE5D5")
            paint.strokeWidth = 1f
            canvas.drawLine(30f, currentY, 565f, currentY, paint)

            currentY += 25f
            // Client / Billed To Section
            paint.color = Color.parseColor("#386B1F")
            paint.textSize = 13f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("BILLED TO:", 30f, currentY, paint)

            currentY += 18f
            paint.color = Color.parseColor("#191C19")
            paint.textSize = 14f
            canvas.drawText(invoice.clientName, 30f, currentY, paint)

            currentY += 16f
            paint.textSize = 11f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText("Email: ${invoice.clientEmail}", 30f, currentY, paint)

            currentY += 30f

            // Table Header Background (#F0F5EB)
            paint.color = Color.parseColor("#F0F5EB")
            canvas.drawRoundRect(30f, currentY - 15f, 565f, currentY + 15f, 6f, 6f, paint)

            paint.color = Color.parseColor("#101F0A")
            paint.textSize = 11f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("DESCRIPTION", 40f, currentY, paint)
            canvas.drawText("QTY", 310f, currentY, paint)
            canvas.drawText("UNIT PRICE", 390f, currentY, paint)
            canvas.drawText("TOTAL", 490f, currentY, paint)

            currentY += 25f

            // Table Rows
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.color = Color.parseColor("#191C19")

            items.forEach { item ->
                canvas.drawText(item.itemTitle, 40f, currentY, paint)
                canvas.drawText("${item.quantity}", 310f, currentY, paint)
                canvas.drawText("$${String.format(Locale.US, "%.2f", item.unitPrice)}", 390f, currentY, paint)
                canvas.drawText("$${String.format(Locale.US, "%.2f", item.totalPrice)}", 490f, currentY, paint)

                currentY += 18f
                paint.color = Color.parseColor("#F0F0F0")
                canvas.drawLine(30f, currentY - 8f, 565f, currentY - 8f, paint)
                paint.color = Color.parseColor("#191C19")
                currentY += 10f
            }

            currentY += 10f

            // Summary Box (Subtotal, Tax, Total, Paid)
            paint.color = Color.parseColor("#FBFDF8")
            canvas.drawRoundRect(310f, currentY, 565f, currentY + 130f, 12f, 12f, paint)

            paint.color = Color.parseColor("#DCE5D5")
            paint.style = Paint.Style.STROKE
            canvas.drawRoundRect(310f, currentY, 565f, currentY + 130f, 12f, 12f, paint)
            paint.style = Paint.Style.FILL

            var summaryY = currentY + 22f
            paint.textSize = 11f
            paint.color = Color.parseColor("#74796D")
            canvas.drawText("Subtotal:", 325f, summaryY, paint)
            paint.color = Color.parseColor("#191C19")
            canvas.drawText("$${String.format(Locale.US, "%.2f", invoice.subtotal)}", 470f, summaryY, paint)

            summaryY += 20f
            paint.color = Color.parseColor("#74796D")
            canvas.drawText("Tax:", 325f, summaryY, paint)
            paint.color = Color.parseColor("#191C19")
            canvas.drawText("$${String.format(Locale.US, "%.2f", invoice.taxAmount)}", 470f, summaryY, paint)

            summaryY += 22f
            paint.color = Color.parseColor("#386B1F")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = 12f
            canvas.drawText("Total Amount:", 325f, summaryY, paint)
            canvas.drawText("$${String.format(Locale.US, "%.2f", invoice.totalAmount)}", 470f, summaryY, paint)

            summaryY += 20f
            paint.color = Color.parseColor("#74796D")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.textSize = 11f
            canvas.drawText("Amount Paid:", 325f, summaryY, paint)
            paint.color = Color.parseColor("#2E7D32")
            canvas.drawText("$${String.format(Locale.US, "%.2f", invoice.amountPaid)}", 470f, summaryY, paint)

            summaryY += 20f
            val balanceDue = invoice.totalAmount - invoice.amountPaid
            paint.color = Color.parseColor("#BA1A1A")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("Balance Due:", 325f, summaryY, paint)
            canvas.drawText("$${String.format(Locale.US, "%.2f", balanceDue)}", 470f, summaryY, paint)

            // Notes section
            if (invoice.notes.isNotBlank()) {
                currentY += 140f
                paint.color = Color.parseColor("#386B1F")
                paint.textSize = 12f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText("Notes & Payment Terms:", 30f, currentY, paint)

                currentY += 16f
                paint.color = Color.parseColor("#191C19")
                paint.textSize = 10f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                canvas.drawText(invoice.notes, 30f, currentY, paint)
            }

            // Footer
            paint.color = Color.parseColor("#74796D")
            paint.textSize = 9f
            canvas.drawText("Thank you for choosing Oistars Billing. Please retain this PDF for your records.", 30f, 810f, paint)

            pdfDocument.finishPage(page)

            val pdfDir = File(context.cacheDir, "invoices").apply { if (!exists()) mkdirs() }
            val pdfFile = File(pdfDir, "Invoice_${invoice.invoiceNumber}.pdf")

            FileOutputStream(pdfFile).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()
            pdfFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun sendInvoiceByEmail(context: Context, invoice: Invoice, items: List<InvoiceItem>) {
        val pdfFile = generateInvoicePdf(context, invoice, items)
        if (pdfFile == null || !pdfFile.exists()) {
            Toast.makeText(context, "Failed to generate Invoice PDF", Toast.LENGTH_SHORT).show()
            return
        }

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
                    Total Amount: $${String.format(Locale.US, "%.2f", invoice.totalAmount)}
                    Amount Paid: $${String.format(Locale.US, "%.2f", invoice.amountPaid)}
                    Balance Due: $${String.format(Locale.US, "%.2f", invoice.totalAmount - invoice.amountPaid)}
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

    fun exportAndSharePdf(context: Context, invoice: Invoice, items: List<InvoiceItem>) {
        val pdfFile = generateInvoicePdf(context, invoice, items)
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
