package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.ShopInvoice
import com.example.data.model.formatInr
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ShopInvoicePdfGenerator {

  fun generateAndShareInvoicePdf(
    context: Context,
    invoice: ShopInvoice
  ): Result<File> = runCatching {
    val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
    val safeName = invoice.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
    val pdfFile = File(dir, "$safeName.pdf")

    val document = PdfDocument()
    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 72dpi
    val page = document.startPage(pageInfo)
    val canvas = page.canvas

    val titlePaint = Paint().apply {
      color = Color.parseColor("#0F172A")
      textSize = 18f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subtitlePaint = Paint().apply {
      color = Color.parseColor("#1D4ED8")
      textSize = 11f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val headingPaint = Paint().apply {
      color = Color.parseColor("#0F172A")
      textSize = 11f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val bodyPaint = Paint().apply {
      color = Color.parseColor("#334155")
      textSize = 10f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    val rightBodyPaint = Paint(bodyPaint).apply {
      textAlign = Paint.Align.RIGHT
    }
    val rightBoldPaint = Paint(headingPaint).apply {
      textAlign = Paint.Align.RIGHT
    }
    val linePaint = Paint().apply {
      color = Color.parseColor("#CBD5E1")
      strokeWidth = 1f
    }

    var y = 44f
    val left = 36f
    val right = 559f

    canvas.drawText("TAX INVOICE", left, y, titlePaint)
    canvas.drawText(invoice.invoiceNumber, right, y, rightBoldPaint)
    y += 18f
    canvas.drawText("NandhiApp • Everything Automotive. One App", left, y, subtitlePaint)
    val dateStr = invoice.issuedAt.ifBlank {
      SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    }
    canvas.drawText("Issued: $dateStr", right, y, rightBodyPaint)

    y += 14f
    canvas.drawLine(left, y, right, y, linePaint)
    y += 18f

    // Seller & Buyer info
    canvas.drawText("Sold By:", left, y, headingPaint)
    canvas.drawText("Bill To / Ship To:", 310f, y, headingPaint)
    y += 14f
    canvas.drawText(invoice.sellerLegalName.ifBlank { "NandhiApp Automotive Commerce Pvt. Ltd." }, left, y, bodyPaint)
    canvas.drawText(invoice.customerName.ifBlank { "Customer" }, 310f, y, bodyPaint)
    y += 13f
    if (invoice.sellerGstin.isNotBlank()) {
      canvas.drawText("GSTIN: ${invoice.sellerGstin}", left, y, bodyPaint)
    }
    val addrSummary = invoice.billingAddress?.formattedFull().orEmpty()
    val addrLine = addrSummary.take(46)
    canvas.drawText(addrLine, 310f, y, bodyPaint)
    y += 13f
    canvas.drawText("Order No: ${invoice.orderNumber}", left, y, bodyPaint)
    if (addrSummary.length > 46) {
      canvas.drawText(addrSummary.drop(46).take(46), 310f, y, bodyPaint)
    }

    y += 18f
    canvas.drawLine(left, y, right, y, linePaint)
    y += 16f

    // Table Header
    canvas.drawText("Item / SKU", left, y, headingPaint)
    canvas.drawText("Qty", 320f, y, headingPaint)
    canvas.drawText("Taxable", 410f, y, rightBoldPaint)
    canvas.drawText("GST", 480f, y, rightBoldPaint)
    canvas.drawText("Total", right, y, rightBoldPaint)
    y += 8f
    canvas.drawLine(left, y, right, y, linePaint)
    y += 16f

    invoice.items.forEach { item ->
      if (y > 720f) return@forEach
      val label = "${item.name.take(36)} (${item.productCode})"
      canvas.drawText(label, left, y, bodyPaint)
      canvas.drawText("${item.quantity}", 320f, y, bodyPaint)
      canvas.drawText(formatInr(item.lineTaxableAmount), 410f, y, rightBodyPaint)
      canvas.drawText("${formatInr(item.lineGstAmount)} (${item.gstRate.toInt()}%)", 480f, y, rightBodyPaint)
      canvas.drawText(formatInr(item.lineTotal), right, y, rightBodyPaint)
      y += 15f
    }

    y += 8f
    canvas.drawLine(left, y, right, y, linePaint)
    y += 18f

    fun drawSummaryRow(label: String, amount: String, bold: Boolean = false) {
      val pLeft = if (bold) headingPaint else bodyPaint
      val pRight = if (bold) rightBoldPaint else rightBodyPaint
      canvas.drawText(label, 340f, y, pLeft)
      canvas.drawText(amount, right, y, pRight)
      y += 16f
    }

    drawSummaryRow("Subtotal (Taxable)", formatInr(invoice.subtotal))
    if (invoice.discountAmount > 0.0) {
      drawSummaryRow("Discount", "-${formatInr(invoice.discountAmount)}")
    }
    drawSummaryRow("CGST", formatInr(invoice.cgstAmount))
    drawSummaryRow("SGST", formatInr(invoice.sgstAmount))
    drawSummaryRow("Delivery Charge", formatInr(invoice.deliveryCharge))
    y += 4f
    canvas.drawLine(340f, y - 10f, right, y - 10f, linePaint)
    drawSummaryRow("Grand Total", formatInr(invoice.totalAmount), bold = true)

    y += 24f
    canvas.drawText("This is a computer-generated GST tax invoice.", left, y, bodyPaint)

    document.finishPage(page)
    FileOutputStream(pdfFile).use { out ->
      document.writeTo(out)
    }
    document.close()

    val uri = FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      pdfFile
    )
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
      type = "application/pdf"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, "NandhiApp Invoice ${invoice.invoiceNumber}")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, "Share or Save Tax Invoice").apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
    pdfFile
  }
}
