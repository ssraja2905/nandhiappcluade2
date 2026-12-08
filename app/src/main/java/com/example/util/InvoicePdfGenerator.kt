package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.data.model.Invoice
import com.example.data.model.InvoiceItemDetail
import com.example.data.model.InvoiceStatus
import com.example.data.model.JobCard
import com.example.data.model.Workshop
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale

object InvoicePdfGenerator {

  private const val PAGE_WIDTH = 595
  private const val PAGE_HEIGHT = 842
  private const val MARGIN = 32f

  private val BRAND_DARK = Color.rgb(15, 23, 42)
  private val BRAND_CRIMSON = Color.rgb(217, 30, 42)
  private val SLATE_MUTED = Color.rgb(100, 116, 139)
  private val CARD_BG = Color.rgb(248, 250, 252)
  private val BORDER_COL = Color.rgb(226, 232, 240)
  private val GREEN_OK = Color.rgb(22, 163, 74)
  private val GREEN_BG = Color.rgb(236, 253, 245)

  private fun formatINR(amount: Int): String {
    val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    format.maximumFractionDigits = 0
    return format.format(amount)
  }

  // Invoice is available once the service is completed and payment is settled.
  fun isInvoiceReady(booking: Booking): Boolean {
    val serviceDone = booking.status == BookingStatus.SERVICE_COMPLETED ||
      booking.status == BookingStatus.READY_FOR_PICKUP ||
      booking.status == BookingStatus.DELIVERED
    return serviceDone && booking.isPaid
  }

  // Builds or retrieves an itemized GST tax invoice (CGST 9% + SGST 9%) for the booking.
  fun buildInvoiceForBooking(
    booking: Booking,
    workshop: Workshop?,
    jobCard: JobCard?
  ): Invoice {
    val existing = booking.invoice
    val items = existing?.items?.takeIf { it.isNotEmpty() } ?: buildList {
      booking.services.forEach { s ->
        add(
          InvoiceItemDetail(
            itemId = s.id,
            description = s.name,
            quantity = 1.0,
            unitPrice = s.effectivePrice,
            total = s.effectivePrice,
            itemType = "LABOUR",
            hsnSac = "9987",
            gstRate = 18
          )
        )
      }
      jobCard?.partsUsed?.forEach { p ->
        add(
          InvoiceItemDetail(
            itemId = p.partId,
            description = "Part: ${p.partName}",
            quantity = p.quantity.toDouble(),
            unitPrice = p.unitPrice,
            total = p.totalPrice,
            itemType = "PART",
            hsnSac = "8708",
            gstRate = 18
          )
        )
      }
    }

    val grandTotal = (existing?.grandTotal ?: booking.totalAmount).coerceAtLeast(0)
    val discount = (existing?.discountTotal ?: booking.discountAmount).coerceAtLeast(0)
    val partsFromItems = items.filter { it.itemType == "PART" }.sumOf { it.total }
    val labourFromItems = items.filter { it.itemType != "PART" }.sumOf { it.total }
    val computedGst = existing?.gstAmount?.takeIf { it > 0 } ?: (grandTotal - (grandTotal * 100 / 118))
    val taxableBase = (grandTotal - computedGst).coerceAtLeast(0)
    val partsTotal = existing?.partsTotal?.takeIf { it > 0 } ?: if (partsFromItems > 0) partsFromItems else (taxableBase * 0.40).toInt()
    val labourTotal = existing?.labourTotal?.takeIf { it > 0 } ?: if (labourFromItems > 0) (taxableBase - partsTotal).coerceAtLeast(0) else (taxableBase - partsTotal).coerceAtLeast(0)
    val cgst = existing?.cgst?.takeIf { it > 0 } ?: (computedGst / 2)
    val sgst = existing?.sgst?.takeIf { it > 0 } ?: (computedGst - cgst)
    val gstin = existing?.workshopGstin?.ifBlank { null }
      ?: workshop?.gstNumber?.ifBlank { null }
      ?: if (workshop?.isGstUnregistered == true) "UNREGISTERED" else "33AABCN1234F1Z5"

    return Invoice(
      invoiceNumber = existing?.invoiceNumber?.ifBlank { null } ?: "INV-${booking.bookingNumber}",
      date = existing?.date?.ifBlank { null } ?: booking.scheduledDate,
      partsTotal = partsTotal,
      labourTotal = labourTotal,
      discountTotal = discount,
      gstAmount = computedGst,
      grandTotal = grandTotal,
      paymentMode = if (booking.paymentMethod.isNotBlank()) booking.paymentMethod else (existing?.paymentMode ?: "Online / UPI"),
      isPaid = booking.isPaid || (existing?.isPaid == true),
      jobCardId = existing?.jobCardId?.ifBlank { null } ?: jobCard?.id.orEmpty(),
      customerId = existing?.customerId.orEmpty(),
      items = items,
      subtotal = (booking.subtotal.takeIf { it > 0 } ?: (partsTotal + labourTotal)),
      discount = discount,
      cgst = cgst,
      sgst = sgst,
      igst = existing?.igst ?: 0,
      total = grandTotal,
      status = if (booking.isPaid || existing?.isPaid == true) InvoiceStatus.ISSUED else InvoiceStatus.DRAFT,
      issuedAt = existing?.issuedAt?.ifBlank { null } ?: booking.scheduledDate,
      workshopGstin = gstin,
      customerGstin = existing?.customerGstin.orEmpty(),
      paidAmount = if (booking.isPaid || existing?.isPaid == true) grandTotal else (existing?.paidAmount ?: 0),
      workshopId = booking.workshopId
    )
  }

  fun buildWhatsAppInvoiceMessage(booking: Booking, invoice: Invoice): String {
    val servicesList = if (invoice.items.isNotEmpty()) {
      invoice.items.joinToString("\n") { "• ${it.description} - Rs. ${it.total}" }
    } else {
      booking.services.joinToString("\n") { "• ${it.name} - Rs. ${it.effectivePrice}" }
    }
    return """
🧾 *${booking.workshopName.uppercase()}*
✅ *TAX INVOICE #${invoice.invoiceNumber}*
=================================
*Booking #:* ${booking.bookingNumber}
*Customer:* ${booking.customerName}
*Vehicle:* ${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})
*Invoice Date:* ${invoice.date}

*Services & Spares:*
$servicesList

*GST (CGST 9% + SGST 9%):* Rs. ${invoice.gstAmount} (incl.)
${if (invoice.discount > 0) "*Discount:* -Rs. ${invoice.discount}\n" else ""}*Grand Total:* Rs. ${invoice.grandTotal}
*Payment Status:* ${if (invoice.isPaid) "PAID via ${invoice.paymentMode}" else "PAYMENT PENDING"}

_Official NandhiApp Tax Invoice PDF attached. Thank you for servicing with ${booking.workshopName}! Contact ${booking.workshopPhone} for any support._
    """.trimIndent()
  }

  // Generates an A4 tax invoice PDF for a completed and paid booking.
  fun generateBookingInvoicePdfFile(
    context: Context,
    booking: Booking,
    workshop: Workshop?,
    jobCard: JobCard?,
    invoice: Invoice
  ): File {
    val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
    val safeNo = invoice.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
    val outFile = File(dir, "NandhiApp_Invoice_$safeNo.pdf")

    val doc = PdfDocument()
    try {
      val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
      val page = doc.startPage(pageInfo)
      val canvas = page.canvas

      drawBrandedInvoiceLetterhead(
        context = context,
        canvas = canvas,
        booking = booking,
        workshop = workshop,
        jobCard = jobCard,
        invoice = invoice
      )

      doc.finishPage(page)
      FileOutputStream(outFile).use { fos ->
        doc.writeTo(fos)
      }
      return outFile
    } catch (_: Throwable) {
      writePlainInvoicePdfFallback(outFile, booking, workshop, jobCard, invoice)
      return outFile
    } finally {
      try {
        doc.close()
      } catch (_: Throwable) {
      }
    }
  }

  // Generates the invoice PDF and launches WhatsApp or the system share sheet.
  fun shareBookingInvoicePdfViaWhatsApp(
    context: Context,
    booking: Booking,
    workshop: Workshop?,
    jobCard: JobCard?,
    invoice: Invoice? = null
  ) {
    try {
      val resolvedInvoice = invoice ?: buildInvoiceForBooking(booking, workshop, jobCard)
      val pdfFile = generateBookingInvoicePdfFile(context, booking, workshop, jobCard, resolvedInvoice)
      val authority = "${context.packageName}.fileprovider"
      val pdfUri: Uri = FileProvider.getUriForFile(context, authority, pdfFile)
      val whatsappText = buildWhatsAppInvoiceMessage(booking, resolvedInvoice)

      fun buildSendIntent(targetPackage: String?): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, pdfUri)
        putExtra(Intent.EXTRA_TEXT, whatsappText)
        putExtra(Intent.EXTRA_SUBJECT, "Tax Invoice #${resolvedInvoice.invoiceNumber} - ${booking.workshopName}")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (!targetPackage.isNullOrBlank()) {
          setPackage(targetPackage)
        }
      }

      val pm = context.packageManager
      val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
      for (pkg in candidates) {
        val intent = buildSendIntent(pkg)
        if (intent.resolveActivity(pm) != null) {
          try {
            context.startActivity(intent)
            return
          } catch (_: Exception) {
            // Fall through to next candidate / chooser
          }
        }
      }

      val chooser = Intent.createChooser(buildSendIntent(null), "Send Invoice PDF via WhatsApp")
      chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(chooser)
    } catch (e: Exception) {
      Toast.makeText(context, "Error sharing Invoice PDF: ${e.message}", Toast.LENGTH_LONG).show()
    }
  }

  private fun drawBrandedInvoiceLetterhead(
    context: Context,
    canvas: Canvas,
    booking: Booking,
    workshop: Workshop?,
    jobCard: JobCard?,
    invoice: Invoice
  ) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val contentRight = PAGE_WIDTH - MARGIN

    // Letterhead header band
    paint.color = BRAND_DARK
    canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 96f, paint)
    paint.color = BRAND_CRIMSON
    canvas.drawRect(0f, 92f, PAGE_WIDTH.toFloat(), 98f, paint)

    val appLogoBmp = decodeResourceLogo(context, R.drawable.nandhi_header_logo)
    if (appLogoBmp != null) {
      val dst = RectF(MARGIN, 18f, MARGIN + 52f, 70f)
      canvas.drawBitmap(appLogoBmp, null, dst, paint)
    }

    paint.color = Color.WHITE
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 20f
    canvas.drawText("NandhiApp®", MARGIN + 62f, 40f, paint)

    paint.color = Color.rgb(203, 213, 225)
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 9.5f
    canvas.drawText("EVERYTHING AUTOMOTIVE. ONE APP", MARGIN + 62f, 55f, paint)
    canvas.drawText("OFFICIAL GST TAX INVOICE & PAID RECEIPT", MARGIN + 62f, 70f, paint)

    // Right side: Invoice #, Paid Status, Date
    paint.textAlign = Paint.Align.RIGHT
    paint.color = Color.WHITE
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 14f
    canvas.drawText(invoice.invoiceNumber, contentRight, 38f, paint)

    paint.color = if (invoice.isPaid) Color.rgb(74, 222, 128) else Color.rgb(251, 191, 36)
    paint.textSize = 10f
    canvas.drawText(if (invoice.isPaid) "STATUS: PAID RECEIPT" else "STATUS: PAYMENT PENDING", contentRight, 55f, paint)

    paint.color = Color.rgb(203, 213, 225)
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 9.5f
    canvas.drawText("Invoice Date: ${invoice.date}", contentRight, 70f, paint)
    paint.textAlign = Paint.Align.LEFT

    var y = 114f

    // Workshop details box
    val wsBoxHeight = 64f
    paint.color = CARD_BG
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + wsBoxHeight), 8f, 8f, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1f
    paint.color = BORDER_COL
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + wsBoxHeight), 8f, 8f, paint)
    paint.style = Paint.Style.FILL

    val wsLogoBmp = decodeWorkshopLogo(workshop?.logoBase64)
    val textStartX = if (wsLogoBmp != null) {
      val dst = RectF(MARGIN + 10f, y + 10f, MARGIN + 54f, y + 54f)
      canvas.drawBitmap(wsLogoBmp, null, dst, paint)
      MARGIN + 64f
    } else {
      MARGIN + 12f
    }

    val wsName = workshop?.name?.ifBlank { booking.workshopName } ?: booking.workshopName
    paint.color = BRAND_DARK
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 13f
    canvas.drawText(wsName, textStartX, y + 22f, paint)

    paint.color = SLATE_MUTED
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 9.5f
    val wsAddr = listOfNotNull(
      workshop?.address?.ifBlank { null },
      workshop?.locality?.ifBlank { booking.workshopLocality },
      workshop?.city?.ifBlank { null }
    ).distinct().joinToString(", ")
    canvas.drawText(wsAddr.take(78), textStartX, y + 36f, paint)

    val wsPhone = workshop?.phone?.ifBlank { booking.workshopPhone } ?: booking.workshopPhone
    val wsGstinLabel = if (invoice.workshopGstin.isNotBlank() && invoice.workshopGstin != "UNREGISTERED") {
      "GSTIN: ${invoice.workshopGstin}"
    } else {
      "Unregistered Dealer"
    }
    canvas.drawText("Phone: $wsPhone  •  $wsGstinLabel", textStartX, y + 50f, paint)

    y += wsBoxHeight + 14f

    // Billing and vehicle info grid
    val colGap = 12f
    val colWidth = (contentRight - MARGIN - colGap) / 2f
    val gridHeight = 104f

    // Left Box
    paint.color = Color.WHITE
    canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + colWidth, y + gridHeight), 8f, 8f, paint)
    paint.style = Paint.Style.STROKE
    paint.color = BORDER_COL
    canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + colWidth, y + gridHeight), 8f, 8f, paint)
    paint.style = Paint.Style.FILL

    drawSectionTitle(canvas, paint, "BILLED TO / CUSTOMER", MARGIN + 10f, y + 18f)
    drawKeyVal(canvas, paint, "Name:", booking.customerName, MARGIN + 10f, y + 36f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Phone:", booking.customerPhone, MARGIN + 10f, y + 52f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Booking #:", booking.bookingNumber, MARGIN + 10f, y + 68f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Job Card:", jobCard?.jobCardNumber ?: "JC-${booking.bookingNumber}", MARGIN + 10f, y + 84f, colWidth - 20f)

    // Right Box
    val rightX = MARGIN + colWidth + colGap
    paint.color = Color.WHITE
    canvas.drawRoundRect(RectF(rightX, y, contentRight, y + gridHeight), 8f, 8f, paint)
    paint.style = Paint.Style.STROKE
    paint.color = BORDER_COL
    canvas.drawRoundRect(RectF(rightX, y, contentRight, y + gridHeight), 8f, 8f, paint)
    paint.style = Paint.Style.FILL

    drawSectionTitle(canvas, paint, "VEHICLE & PAYMENT INFO", rightX + 10f, y + 18f)
    drawKeyVal(canvas, paint, "Vehicle:", "${booking.vehicle.make} ${booking.vehicle.model}".trim(), rightX + 10f, y + 36f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Reg No:", booking.vehicle.regNumber, rightX + 10f, y + 52f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Odometer:", "${jobCard?.odometerKm ?: booking.vehicle.odometerKm} KM", rightX + 10f, y + 68f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Mode:", invoice.paymentMode, rightX + 10f, y + 84f, colWidth - 20f)

    y += gridHeight + 14f

    // Itemized services and spares table
    paint.color = BRAND_DARK
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + 24f), 6f, 6f, paint)
    paint.color = Color.WHITE
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 9.5f
    canvas.drawText("#", MARGIN + 10f, y + 16f, paint)
    canvas.drawText("DESCRIPTION", MARGIN + 32f, y + 16f, paint)
    canvas.drawText("HSN/SAC", MARGIN + 275f, y + 16f, paint)
    canvas.drawText("QTY", MARGIN + 345f, y + 16f, paint)
    canvas.drawText("RATE", MARGIN + 395f, y + 16f, paint)
    paint.textAlign = Paint.Align.RIGHT
    canvas.drawText("AMOUNT", contentRight - 10f, y + 16f, paint)
    paint.textAlign = Paint.Align.LEFT

    y += 28f

    val lineItems = invoice.items.ifEmpty {
      listOf(
        InvoiceItemDetail(
          description = "Automotive General Service & Spares",
          quantity = 1.0,
          unitPrice = invoice.grandTotal,
          total = invoice.grandTotal,
          itemType = "LABOUR",
          hsnSac = "9987"
        )
      )
    }

    lineItems.take(10).forEachIndexed { idx, item ->
      paint.color = if (idx % 2 == 0) Color.WHITE else CARD_BG
      canvas.drawRect(RectF(MARGIN, y, contentRight, y + 22f), paint)

      paint.color = BRAND_DARK
      paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      paint.textSize = 9.5f
      canvas.drawText("${idx + 1}", MARGIN + 10f, y + 15f, paint)
      canvas.drawText(item.description.take(44), MARGIN + 32f, y + 15f, paint)
      canvas.drawText(item.hsnSac, MARGIN + 275f, y + 15f, paint)
      canvas.drawText(String.format(Locale.US, "%.1f", item.quantity), MARGIN + 345f, y + 15f, paint)
      canvas.drawText("Rs. ${item.unitPrice}", MARGIN + 395f, y + 15f, paint)
      paint.textAlign = Paint.Align.RIGHT
      paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      canvas.drawText("Rs. ${item.total}", contentRight - 10f, y + 15f, paint)
      paint.textAlign = Paint.Align.LEFT

      y += 22f
    }

    y += 12f

    // Tax breakdown and grand total
    val summaryH = 122f
    paint.color = if (invoice.isPaid) GREEN_BG else CARD_BG
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + summaryH), 8f, 8f, paint)
    paint.style = Paint.Style.STROKE
    paint.color = if (invoice.isPaid) GREEN_OK else BORDER_COL
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + summaryH), 8f, 8f, paint)
    paint.style = Paint.Style.FILL

    // Left Summary: Parts/Labour & Payment Confirmation
    paint.color = BRAND_DARK
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 10f
    canvas.drawText("TAX & PAYMENT SUMMARY", MARGIN + 12f, y + 20f, paint)

    paint.color = SLATE_MUTED
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 9.5f
    canvas.drawText("Spares & Consumables: Rs. ${invoice.partsTotal}", MARGIN + 12f, y + 38f, paint)
    canvas.drawText("Labour & Workshop Charges: Rs. ${invoice.labourTotal}", MARGIN + 12f, y + 54f, paint)
    canvas.drawText("Payment Method: ${invoice.paymentMode}", MARGIN + 12f, y + 70f, paint)

    paint.color = if (invoice.isPaid) GREEN_OK else BRAND_CRIMSON
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 11f
    canvas.drawText(
      if (invoice.isPaid) "PAID IN FULL • Balance Due: Rs. 0" else "Balance Due: Rs. ${invoice.balanceAmount}",
      MARGIN + 12f,
      y + 96f,
      paint
    )

    // Right Summary: Tax Breakdown & Grand Total
    val rightLabelX = contentRight - 205f
    fun drawSummaryLine(label: String, value: String, sy: Float, bold: Boolean = false, col: Int = BRAND_DARK) {
      paint.color = if (bold) col else SLATE_MUTED
      paint.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
      paint.textSize = if (bold) 12.5f else 9.5f
      canvas.drawText(label, rightLabelX, sy, paint)
      paint.textAlign = Paint.Align.RIGHT
      paint.color = col
      paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      canvas.drawText(value, contentRight - 12f, sy, paint)
      paint.textAlign = Paint.Align.LEFT
    }

    drawSummaryLine("Subtotal:", "Rs. ${invoice.subtotal}", y + 22f)
    if (invoice.discount > 0) {
      drawSummaryLine("Discount:", "-Rs. ${invoice.discount}", y + 38f, col = BRAND_CRIMSON)
    }
    if (invoice.igst > 0) {
      drawSummaryLine("IGST (18%):", "Rs. ${invoice.igst}", y + 54f)
    } else {
      drawSummaryLine("CGST (9% Central):", "Rs. ${invoice.cgst}", y + 54f)
      drawSummaryLine("SGST (9% State):", "Rs. ${invoice.sgst}", y + 70f)
    }

    paint.color = BORDER_COL
    paint.strokeWidth = 1f
    canvas.drawLine(rightLabelX, y + 80f, contentRight - 12f, y + 80f, paint)

    drawSummaryLine("GRAND TOTAL:", "Rs. ${invoice.grandTotal}", y + 100f, bold = true, col = BRAND_CRIMSON)

    // Warranty note and footer
    val footerTop = PAGE_HEIGHT - 96f
    paint.color = BORDER_COL
    paint.strokeWidth = 1f
    canvas.drawLine(MARGIN, footerTop, contentRight, footerTop, paint)

    paint.color = SLATE_MUTED
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 8.5f
    canvas.drawText(
      "Warranty: 6 Months / 5,000 KM on OEM replacement parts. Computer-generated Tax Invoice via NandhiApp.",
      MARGIN,
      footerTop + 16f,
      paint
    )

    paint.color = BRAND_DARK
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 9.5f
    canvas.drawText("Customer Acknowledgement", MARGIN, footerTop + 44f, paint)
    paint.textAlign = Paint.Align.RIGHT
    canvas.drawText("Authorised Workshop Signatory", contentRight, footerTop + 44f, paint)
    paint.textAlign = Paint.Align.LEFT

    paint.color = SLATE_MUTED
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 8.5f
    canvas.drawText(
      "Powered by NandhiApp® Workshop Management Suite • www.nandhiapp.co.in • Support: 77080 44044",
      MARGIN,
      PAGE_HEIGHT - 20f,
      paint
    )
  }

  private fun writePlainInvoicePdfFallback(
    outFile: File,
    booking: Booking,
    workshop: Workshop?,
    jobCard: JobCard?,
    invoice: Invoice
  ) {
    fun escPdf(s: String): String = s
      .replace("\\", "\\\\")
      .replace("(", "\\(")
      .replace(")", "\\)")
      .filter { it.code in 32..126 }

    val wsName = workshop?.name?.ifBlank { booking.workshopName } ?: booking.workshopName
    val lines = buildList {
      add("NandhiApp - OFFICIAL GST TAX INVOICE")
      add("Workshop: $wsName | GSTIN: ${invoice.workshopGstin}")
      add("Invoice #: ${invoice.invoiceNumber} | Date: ${invoice.date} | Booking #: ${booking.bookingNumber}")
      add("Job Card: ${jobCard?.jobCardNumber ?: "JC-${booking.bookingNumber}"}")
      add("Customer: ${booking.customerName} (${booking.customerPhone})")
      add("Vehicle: ${booking.vehicle.make} ${booking.vehicle.model} | Reg: ${booking.vehicle.regNumber}")
      invoice.items.forEach { add(" - ${it.description} (${it.hsnSac}): Rs. ${it.total}") }
      add("CGST (9%): Rs. ${invoice.cgst} | SGST (9%): Rs. ${invoice.sgst}")
      add("Grand Total: Rs. ${invoice.grandTotal} | Status: ${if (invoice.isPaid) "PAID (${invoice.paymentMode})" else "PENDING"}")
    }

    val streamBody = buildString {
      append("BT\n/F1 11 Tf\n")
      var y = 800
      lines.forEach { line ->
        append("1 0 0 1 40 ").append(y).append(" Tm (").append(escPdf(line)).append(") Tj\n")
        y -= 18
      }
      append("ET\n")
    }

    val obj1 = "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"
    val obj2 = "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n"
    val obj3 = "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n"
    val obj4 = "4 0 obj\n<< /Length ${streamBody.toByteArray(Charsets.US_ASCII).size} >>\nstream\n$streamBody\nendstream\nendobj\n"
    val obj5 = "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"

    val header = "%PDF-1.4\n"
    val offsets = mutableListOf<Int>()
    val sb = StringBuilder(header)
    for (obj in listOf(obj1, obj2, obj3, obj4, obj5)) {
      offsets.add(sb.toString().toByteArray(Charsets.US_ASCII).size)
      sb.append(obj)
    }
    val xrefOffset = sb.toString().toByteArray(Charsets.US_ASCII).size
    sb.append("xref\n0 6\n0000000000 65535 f \n")
    offsets.forEach { off ->
      sb.append(String.format(Locale.US, "%010d 00000 n \n", off))
    }
    sb.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
    outFile.writeBytes(sb.toString().toByteArray(Charsets.US_ASCII))
  }

  private fun drawSectionTitle(canvas: Canvas, paint: Paint, title: String, x: Float, y: Float) {
    paint.color = BRAND_CRIMSON
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 9.5f
    canvas.drawText(title, x, y, paint)
  }

  private fun drawKeyVal(canvas: Canvas, paint: Paint, label: String, value: String, x: Float, y: Float, maxW: Float) {
    paint.color = SLATE_MUTED
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 9.5f
    canvas.drawText(label, x, y, paint)

    paint.color = BRAND_DARK
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    val labelW = paint.measureText("$label ") + 6f
    val maxChars = ((maxW - labelW) / 5.3f).toInt().coerceAtLeast(10)
    canvas.drawText(value.take(maxChars), x + labelW, y, paint)
  }

  private fun decodeResourceLogo(context: Context, resId: Int): Bitmap? = try {
    BitmapFactory.decodeResource(context.resources, resId)
  } catch (_: Throwable) {
    null
  }

  private fun decodeWorkshopLogo(base64Str: String?): Bitmap? {
    if (base64Str.isNullOrBlank()) return null
    return try {
      val clean = if (base64Str.contains(",")) base64Str.substringAfter(",") else base64Str
      val bytes = Base64.decode(clean, Base64.DEFAULT)
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Throwable) {
      null
    }
  }

  fun generateAndShareInvoicePdf(
    context: Context,
    invoice: Invoice,
    jobCard: JobCard?,
    workshop: Workshop?
  ) {
    try {
      val document = PdfDocument()
      val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // Standard A4 points
      val page = document.startPage(pageInfo)
      val canvas: Canvas = page.canvas

      val textPaint = Paint().apply {
        isAntiAlias = true
        color = Color.DKGRAY
        textSize = 10f
      }

      val boldPaint = Paint().apply {
        isAntiAlias = true
        color = Color.BLACK
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 11f
      }

      val titlePaint = Paint().apply {
        isAntiAlias = true
        color = Color.rgb(204, 0, 0) // Nandhi Red
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 18f
      }

      val headerPaint = Paint().apply {
        isAntiAlias = true
        color = Color.rgb(30, 41, 59)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 12f
      }

      val linePaint = Paint().apply {
        color = Color.LTGRAY
        strokeWidth = 1f
      }

      var y = 45f

      // Workshop Header
      val wsName = workshop?.name ?: "NANDHI AUTOMOTIVE WORKSHOP"
      canvas.drawText(wsName, 36f, y, titlePaint)
      y += 18f
      val wsAddress = workshop?.address ?: "Avinashi Road, Peelamedu, Coimbatore - 641004"
      canvas.drawText(wsAddress, 36f, y, textPaint)
      y += 14f
      val wsContact = "Phone: ${workshop?.phone ?: "0422-2983741"} | Email: ${workshop?.email ?: "support@nandhiapp.co.in"}"
      canvas.drawText(wsContact, 36f, y, textPaint)
      y += 14f
      val wsGstin = if (invoice.workshopGstin.isNotBlank() && invoice.workshopGstin != "UNREGISTERED") {
        "Workshop GSTIN: ${invoice.workshopGstin}"
      } else if (workshop?.isGstUnregistered == true || invoice.workshopGstin == "UNREGISTERED") {
        "Workshop Status: Unregistered Dealer (Composition Scheme)"
      } else {
        "Workshop GSTIN: ${workshop?.gstNumber?.takeIf { it.isNotBlank() } ?: "Pending Verification"}"
      }
      canvas.drawText(wsGstin, 36f, y, boldPaint)

      // Right-side Invoice Meta
      y = 45f
      val invTitle = "TAX INVOICE"
      canvas.drawText(invTitle, 430f, y, headerPaint)
      y += 18f
      canvas.drawText("Invoice #: ${invoice.invoiceNumber}", 430f, y, boldPaint)
      y += 14f
      canvas.drawText("Date: ${invoice.date}", 430f, y, textPaint)
      y += 14f
      canvas.drawText("Job Card: ${jobCard?.jobCardNumber ?: "N/A"}", 430f, y, textPaint)
      y += 14f
      canvas.drawText("Status: ${if (invoice.isPaid) "PAID" else "PAYMENT PENDING"}", 430f, y, boldPaint)

      // Divider
      y = 120f
      canvas.drawLine(36f, y, 559f, y, linePaint)
      y += 18f

      // Billed To / Vehicle Details
      canvas.drawText("BILLED TO / CUSTOMER DETAILS", 36f, y, headerPaint)
      canvas.drawText("VEHICLE DETAILS", 320f, y, headerPaint)
      y += 16f

      val custName = jobCard?.customerName ?: "Valued Customer"
      val custPhone = jobCard?.customerPhone ?: "N/A"
      canvas.drawText("Name: $custName", 36f, y, boldPaint)
      val vehMakeModel = jobCard?.vehicleMakeModel ?: "Passenger Vehicle"
      canvas.drawText("Vehicle: $vehMakeModel", 320f, y, textPaint)
      y += 14f

      canvas.drawText("Phone: $custPhone", 36f, y, textPaint)
      val vehReg = jobCard?.vehicleRegNumber ?: "TN 38 AA 1234"
      canvas.drawText("Reg No: $vehReg", 320f, y, boldPaint)
      y += 14f

      if (invoice.customerGstin.isNotBlank()) {
        canvas.drawText("Customer GSTIN: ${invoice.customerGstin}", 36f, y, boldPaint)
      } else {
        canvas.drawText("Type: Individual B2C", 36f, y, textPaint)
      }
      val odo = "${jobCard?.odometerKm ?: 32000} KM"
      canvas.drawText("Odometer: $odo", 320f, y, textPaint)

      // Divider
      y += 20f
      canvas.drawLine(36f, y, 559f, y, linePaint)
      y += 16f

      // Items Table Header
      canvas.drawText("#", 36f, y, boldPaint)
      canvas.drawText("Item / Description", 60f, y, boldPaint)
      canvas.drawText("HSN/SAC", 270f, y, boldPaint)
      canvas.drawText("Qty/Hrs", 350f, y, boldPaint)
      canvas.drawText("Rate", 430f, y, boldPaint)
      canvas.drawText("Total", 500f, y, boldPaint)
      y += 8f
      canvas.drawLine(36f, y, 559f, y, linePaint)
      y += 16f

      // Items List
      var index = 1
      if (invoice.items.isNotEmpty()) {
        invoice.items.forEach { item ->
          canvas.drawText("$index", 36f, y, textPaint)
          val desc = if (item.description.length > 32) item.description.take(30) + ".." else item.description
          canvas.drawText(desc, 60f, y, textPaint)
          canvas.drawText(item.hsnSac, 270f, y, textPaint)
          canvas.drawText(String.format(Locale.US, "%.1f", item.quantity), 350f, y, textPaint)
          canvas.drawText(formatINR(item.unitPrice), 430f, y, textPaint)
          canvas.drawText(formatINR(item.total), 500f, y, boldPaint)
          y += 16f
          index++
        }
      } else {
        canvas.drawText("1", 36f, y, textPaint)
        canvas.drawText("Automotive General Service & Spares", 60f, y, textPaint)
        canvas.drawText("9987", 270f, y, textPaint)
        canvas.drawText("1.0", 350f, y, textPaint)
        canvas.drawText(formatINR(invoice.partsTotal + invoice.labourTotal), 430f, y, textPaint)
        canvas.drawText(formatINR(invoice.partsTotal + invoice.labourTotal), 500f, y, boldPaint)
        y += 16f
      }

      y += 10f
      canvas.drawLine(36f, y, 559f, y, linePaint)
      y += 18f

      // Totals & Tax Split Table
      canvas.drawText("Parts Total: ${formatINR(invoice.partsTotal)}", 36f, y, textPaint)
      canvas.drawText("Subtotal:", 370f, y, boldPaint)
      canvas.drawText(formatINR(invoice.subtotal), 490f, y, boldPaint)
      y += 15f

      canvas.drawText("Labour Total: ${formatINR(invoice.labourTotal)}", 36f, y, textPaint)
      if (invoice.discount > 0) {
        canvas.drawText("Discount:", 370f, y, textPaint)
        canvas.drawText("- ${formatINR(invoice.discount)}", 490f, y, textPaint)
        y += 15f
      }

      if (invoice.igst > 0) {
        canvas.drawText("IGST (18% Inter-state):", 370f, y, textPaint)
        canvas.drawText(formatINR(invoice.igst), 490f, y, textPaint)
        y += 15f
      } else {
        canvas.drawText("CGST (9% Central):", 370f, y, textPaint)
        canvas.drawText(formatINR(invoice.cgst), 490f, y, textPaint)
        y += 15f

        canvas.drawText("SGST (9% State Tamil Nadu):", 370f, y, textPaint)
        canvas.drawText(formatINR(invoice.sgst), 490f, y, textPaint)
        y += 15f
      }

      canvas.drawLine(350f, y, 559f, y, linePaint)
      y += 18f
      canvas.drawText("GRAND TOTAL:", 370f, y, headerPaint)
      canvas.drawText(formatINR(invoice.grandTotal), 480f, y, headerPaint)
      y += 18f

      canvas.drawText("Amount Paid: ${formatINR(invoice.paidAmount)}", 370f, y, boldPaint)
      y += 15f
      val balanceColor = if (invoice.balanceAmount > 0) Color.rgb(204, 0, 0) else Color.rgb(22, 101, 52)
      val balancePaint = Paint().apply {
        isAntiAlias = true
        color = balanceColor
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 12f
      }
      canvas.drawText("Balance Due: ${formatINR(invoice.balanceAmount)}", 370f, y, balancePaint)

      // Disclaimer Note
      y += 40f
      canvas.drawLine(36f, y, 559f, y, linePaint)
      y += 18f
      val disclaimer = "Note: Computer-generated bill generated via NandhiApp Workshop Suite. Verify tax calculations with your Chartered Accountant (CA)."
      canvas.drawText(disclaimer, 36f, y, textPaint)
      y += 14f
      val terms = "Warranty: 6 Months / 5,000 KM on OEM replacement spare parts. Electronic modules carry standard manufacturer policy."
      canvas.drawText(terms, 36f, y, textPaint)

      // Footer
      y = 800f
      canvas.drawText("Authorised Workshop Signatory", 400f, y, boldPaint)
      canvas.drawText("Thank you for your business! NandhiApp Certified Network.", 36f, y, textPaint)

      document.finishPage(page)

      // Save PDF to cache directory
      val invoicesDir = File(context.cacheDir, "invoices")
      if (!invoicesDir.exists()) invoicesDir.mkdirs()
      val pdfFile = File(invoicesDir, "Invoice_${invoice.invoiceNumber}.pdf")
      val outputStream = FileOutputStream(pdfFile)
      document.writeTo(outputStream)
      outputStream.close()
      document.close()

      // Share intent (prefer WhatsApp like Job Card PDF, fallback to chooser)
      val fileUri: Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        pdfFile
      )

      fun buildIntent(pkg: String?): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, fileUri)
        putExtra(Intent.EXTRA_SUBJECT, "Tax Invoice #${invoice.invoiceNumber} - $wsName")
        putExtra(Intent.EXTRA_TEXT, "Please find attached your Tax Invoice #${invoice.invoiceNumber} from $wsName. Grand Total: ${formatINR(invoice.grandTotal)}.")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (!pkg.isNullOrBlank()) setPackage(pkg)
      }

      val pm = context.packageManager
      for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        val intent = buildIntent(pkg)
        if (intent.resolveActivity(pm) != null) {
          try {
            context.startActivity(intent)
            return
          } catch (_: Exception) {
          }
        }
      }

      val chooser = Intent.createChooser(buildIntent(null), "Share Invoice #${invoice.invoiceNumber}")
      chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      context.startActivity(chooser)
    } catch (e: Exception) {
      Toast.makeText(context, "Error generating Invoice PDF: ${e.message}", Toast.LENGTH_LONG).show()
    }
  }
}
