package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.Booking
import com.example.data.model.JobCard
import com.example.data.model.Workshop
import java.io.File
import java.io.FileOutputStream

data class JobCardPdfPayload(
  val jobCardNumber: String,
  val customerName: String,
  val customerPhone: String,
  val vehicleMakeModel: String,
  val regNumber: String,
  val vin: String,
  val engineNo: String,
  val odometerKm: String,
  val fuelLevel: String,
  val advisorName: String,
  val technicianName: String,
  val complaints: String,
  val spareWheelPresent: Boolean,
  val toolkitPresent: Boolean,
  val floorMatsPresent: Boolean,
  val audioSystemPresent: Boolean,
  val inspectionNotes: String
)

// Generates an A4 job card PDF with workshop branding, checklist, and billing summary for sharing.
object JobCardPdfGenerator {

  private const val PAGE_WIDTH = 595
  private const val PAGE_HEIGHT = 842
  private const val MARGIN = 32f

  private val BRAND_DARK = Color.rgb(15, 23, 42)
  private val BRAND_CRIMSON = Color.rgb(217, 30, 42)
  private val SLATE_MUTED = Color.rgb(100, 116, 139)
  private val CARD_BG = Color.rgb(248, 250, 252)
  private val BORDER_COL = Color.rgb(226, 232, 240)
  private val GREEN_OK = Color.rgb(22, 163, 74)

  fun buildPayload(booking: Booking, jobCard: JobCard?): JobCardPdfPayload = JobCardPdfPayload(
    jobCardNumber = jobCard?.jobCardNumber ?: "JC-${booking.bookingNumber}",
    customerName = booking.customerName,
    customerPhone = booking.customerPhone,
    vehicleMakeModel = "${booking.vehicle.make} ${booking.vehicle.model}".trim(),
    regNumber = booking.vehicle.regNumber,
    vin = jobCard?.vinNumber.orEmpty(),
    engineNo = jobCard?.engineNumber.orEmpty(),
    odometerKm = (jobCard?.odometerKm ?: booking.vehicle.odometerKm).toString(),
    fuelLevel = jobCard?.fuelLevelGauge?.ifBlank { jobCard.fuelLevel } ?: "1/2",
    advisorName = jobCard?.serviceAdvisorName?.ifBlank { booking.serviceAdvisor.orEmpty() }
      ?: booking.serviceAdvisor.orEmpty(),
    technicianName = jobCard?.assignedTechnician?.ifBlank { booking.technicianName.orEmpty() }
      ?: booking.technicianName.orEmpty(),
    complaints = jobCard?.customerComplaints?.ifBlank { booking.customerNotes } ?: booking.customerNotes,
    spareWheelPresent = jobCard?.spareWheelPresent ?: true,
    toolkitPresent = jobCard?.toolkitPresent ?: true,
    floorMatsPresent = jobCard?.floorMatsPresent ?: true,
    audioSystemPresent = jobCard?.musicSystemPresent ?: true,
    inspectionNotes = jobCard?.scratchesReport?.ifBlank { jobCard.conditionNotes } ?: "Standard check completed"
  )

  fun generateJobCardPdfFile(
    context: Context,
    booking: Booking,
    workshop: Workshop?,
    jobCard: JobCard?,
    payload: JobCardPdfPayload
  ): File {
    val dir = File(context.cacheDir, "jobcards").apply { mkdirs() }
    val safeNo = booking.bookingNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
    val outFile = File(dir, "NandhiApp_JobCard_$safeNo.pdf")

    val doc = PdfDocument()
    try {
      val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
      val page = doc.startPage(pageInfo)
      val canvas = page.canvas

      drawLetterheadPage(
        context = context,
        canvas = canvas,
        booking = booking,
        workshop = workshop,
        jobCard = jobCard,
        payload = payload
      )

      doc.finishPage(page)
      FileOutputStream(outFile).use { fos ->
        doc.writeTo(fos)
      }
      return outFile
    } catch (_: Throwable) {
      // Fallback pure-Kotlin PDF writer for headless JVM tests or devices without PdfDocument.
      writePlainPdfFallback(outFile, booking, workshop, jobCard, payload)
      return outFile
    } finally {
      try {
        doc.close()
      } catch (_: Throwable) {
      }
    }
  }

  private fun writePlainPdfFallback(
    outFile: File,
    booking: Booking,
    workshop: Workshop?,
    jobCard: JobCard?,
    payload: JobCardPdfPayload
  ) {
    fun escPdf(s: String): String = s
      .replace("\\", "\\\\")
      .replace("(", "\\(")
      .replace(")", "\\)")
      .filter { it.code in 32..126 }

    val wsName = workshop?.name?.ifBlank { booking.workshopName } ?: booking.workshopName
    val lines = buildList {
      add("NandhiApp - OFFICIAL DIGITAL WORKSHOP JOB CARD")
      add("Workshop: $wsName | Phone: ${workshop?.phone ?: booking.workshopPhone}")
      add("Job Card #: ${payload.jobCardNumber} | Booking #: ${booking.bookingNumber}")
      add("Customer: ${payload.customerName} (${payload.customerPhone})")
      add("Vehicle: ${payload.vehicleMakeModel} | Reg: ${payload.regNumber} | Odo: ${payload.odometerKm} KM")
      add("Advisor: ${payload.advisorName} | Technician: ${payload.technicianName}")
      add("Complaints: ${payload.complaints}")
      add("Inspection: ${payload.inspectionNotes}")
      booking.services.forEach { add(" - ${it.name}: Rs. ${it.effectivePrice}") }
      jobCard?.partsUsed?.forEach { add(" - Part ${it.partName} x${it.quantity}: Rs. ${it.totalPrice}") }
      add("Total Amount: Rs. ${booking.totalAmount} | Payment: ${if (booking.isPaid) "PAID" else booking.paymentMethod}")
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
      sb.append(String.format(java.util.Locale.US, "%010d 00000 n \n", off))
    }
    sb.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
    outFile.writeBytes(sb.toString().toByteArray(Charsets.US_ASCII))
  }

  fun shareJobCardPdfViaWhatsApp(
    context: Context,
    booking: Booking,
    workshop: Workshop?,
    jobCard: JobCard?,
    payload: JobCardPdfPayload,
    whatsappMessageText: String
  ) {
    val pdfFile = generateJobCardPdfFile(context, booking, workshop, jobCard, payload)
    val authority = "${context.packageName}.fileprovider"
    val pdfUri: Uri = FileProvider.getUriForFile(context, authority, pdfFile)

    fun buildSendIntent(targetPackage: String?): Intent = Intent(Intent.ACTION_SEND).apply {
      type = "application/pdf"
      putExtra(Intent.EXTRA_STREAM, pdfUri)
      putExtra(Intent.EXTRA_TEXT, whatsappMessageText)
      putExtra(Intent.EXTRA_SUBJECT, "Official Job Card ${payload.jobCardNumber} - ${booking.workshopName}")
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

    val chooser = Intent.createChooser(buildSendIntent(null), "Send Job Card PDF via WhatsApp")
    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(chooser)
  }

  private fun drawLetterheadPage(
    context: Context,
    canvas: Canvas,
    booking: Booking,
    workshop: Workshop?,
    jobCard: JobCard?,
    payload: JobCardPdfPayload
  ) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val contentRight = PAGE_WIDTH - MARGIN

    // Letterhead banner
    paint.color = BRAND_DARK
    canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 96f, paint)
    paint.color = BRAND_CRIMSON
    canvas.drawRect(0f, 92f, PAGE_WIDTH.toFloat(), 98f, paint)

    // Load NandhiApp Brand Emblem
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
    canvas.drawText("OFFICIAL DIGITAL WORKSHOP JOB CARD", MARGIN + 62f, 70f, paint)

    // Right side of letterhead: RO / Job Card # and Date
    paint.textAlign = Paint.Align.RIGHT
    paint.color = Color.WHITE
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 14f
    canvas.drawText(payload.jobCardNumber, contentRight, 38f, paint)

    paint.color = Color.rgb(248, 113, 113)
    paint.textSize = 10f
    canvas.drawText("STATUS: ${booking.status.display.uppercase()}", contentRight, 55f, paint)

    paint.color = Color.rgb(203, 213, 225)
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 9.5f
    canvas.drawText("Scheduled: ${booking.scheduledDate} (${booking.scheduledTimeSlot})", contentRight, 70f, paint)
    paint.textAlign = Paint.Align.LEFT

    var y = 114f

    // Workshop header details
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

    paint.color = BRAND_DARK
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 13f
    canvas.drawText(workshop?.name?.ifBlank { booking.workshopName } ?: booking.workshopName, textStartX, y + 22f, paint)

    paint.color = SLATE_MUTED
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 9.5f
    val wsAddr = listOfNotNull(
      workshop?.address?.ifBlank { null },
      workshop?.locality?.ifBlank { booking.workshopLocality },
      workshop?.city?.ifBlank { null }
    ).distinct().joinToString(", ")
    canvas.drawText(wsAddr.take(78), textStartX, y + 36f, paint)

    val wsContactLine = buildString {
      append("Phone: ${workshop?.phone?.ifBlank { booking.workshopPhone } ?: booking.workshopPhone}")
      val gst = workshop?.gstNumber.orEmpty()
      if (gst.isNotBlank()) append("  •  GSTIN: $gst")
    }
    canvas.drawText(wsContactLine, textStartX, y + 50f, paint)

    y += wsBoxHeight + 14f

    // Customer and vehicle details
    val colGap = 12f
    val colWidth = (contentRight - MARGIN - colGap) / 2f
    val gridHeight = 112f

    // Left Box: Customer & Personnel
    paint.color = Color.WHITE
    canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + colWidth, y + gridHeight), 8f, 8f, paint)
    paint.style = Paint.Style.STROKE
    paint.color = BORDER_COL
    canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + colWidth, y + gridHeight), 8f, 8f, paint)
    paint.style = Paint.Style.FILL

    drawSectionTitle(canvas, paint, "CUSTOMER & ADVISOR", MARGIN + 10f, y + 18f)
    drawKeyVal(canvas, paint, "Customer:", payload.customerName, MARGIN + 10f, y + 36f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Phone:", payload.customerPhone, MARGIN + 10f, y + 52f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Booking #:", booking.bookingNumber, MARGIN + 10f, y + 68f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Advisor:", payload.advisorName.ifBlank { "Assigned at Bay" }, MARGIN + 10f, y + 84f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Technician:", payload.technicianName.ifBlank { "Assigned at Bay" }, MARGIN + 10f, y + 100f, colWidth - 20f)

    // Right Box: Vehicle Specs
    val rightX = MARGIN + colWidth + colGap
    paint.color = Color.WHITE
    canvas.drawRoundRect(RectF(rightX, y, contentRight, y + gridHeight), 8f, 8f, paint)
    paint.style = Paint.Style.STROKE
    paint.color = BORDER_COL
    canvas.drawRoundRect(RectF(rightX, y, contentRight, y + gridHeight), 8f, 8f, paint)
    paint.style = Paint.Style.FILL

    drawSectionTitle(canvas, paint, "VEHICLE SPECIFICATION", rightX + 10f, y + 18f)
    drawKeyVal(canvas, paint, "Vehicle:", payload.vehicleMakeModel, rightX + 10f, y + 36f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Reg No:", payload.regNumber, rightX + 10f, y + 52f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Odometer:", "${payload.odometerKm} KM • Fuel: ${payload.fuelLevel}", rightX + 10f, y + 68f, colWidth - 20f)
    drawKeyVal(canvas, paint, "VIN:", payload.vin.ifBlank { "—" }, rightX + 10f, y + 84f, colWidth - 20f)
    drawKeyVal(canvas, paint, "Engine No:", payload.engineNo.ifBlank { "—" }, rightX + 10f, y + 100f, colWidth - 20f)

    y += gridHeight + 14f

    // 40-point checklist and inspection notes
    val checkHeight = 96f
    paint.color = CARD_BG
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + checkHeight), 8f, 8f, paint)
    paint.style = Paint.Style.STROKE
    paint.color = BORDER_COL
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + checkHeight), 8f, 8f, paint)
    paint.style = Paint.Style.FILL

    drawSectionTitle(canvas, paint, "PRE-SERVICE INSPECTION & INVENTORY CHECK", MARGIN + 10f, y + 18f)

    fun badge(label: String, ok: Boolean, bx: Float, by: Float) {
      paint.color = if (ok) GREEN_OK else BRAND_CRIMSON
      paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      paint.textSize = 9.5f
      canvas.drawText("${if (ok) "✓" else "✕"} $label", bx, by, paint)
    }

    badge("Spare Wheel & Jack", payload.spareWheelPresent, MARGIN + 10f, y + 36f)
    badge("Toolkit & Spanner", payload.toolkitPresent, MARGIN + 160f, y + 36f)
    badge("Floor Mats", payload.floorMatsPresent, MARGIN + 300f, y + 36f)
    badge("Audio / Infotainment", payload.audioSystemPresent, MARGIN + 400f, y + 36f)

    paint.color = BRAND_DARK
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 9.5f
    canvas.drawText("Body Inspection:", MARGIN + 10f, y + 54f, paint)
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.color = SLATE_MUTED
    canvas.drawText(payload.inspectionNotes.ifBlank { "Standard check completed" }.take(86), MARGIN + 98f, y + 54f, paint)

    paint.color = BRAND_DARK
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    canvas.drawText("Complaints / Scope:", MARGIN + 10f, y + 72f, paint)
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.color = SLATE_MUTED
    val complaintsClean = payload.complaints.ifBlank { "Periodic Inspection & Service" }
    canvas.drawText(complaintsClean.take(82), MARGIN + 112f, y + 72f, paint)
    if (complaintsClean.length > 82) {
      canvas.drawText(complaintsClean.drop(82).take(95), MARGIN + 10f, y + 86f, paint)
    }

    y += checkHeight + 14f

    // Services and parts table
    paint.color = BRAND_DARK
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + 24f), 6f, 6f, paint)
    paint.color = Color.WHITE
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 10f
    canvas.drawText("#", MARGIN + 10f, y + 16f, paint)
    canvas.drawText("SERVICE / SPARES DESCRIPTION", MARGIN + 34f, y + 16f, paint)
    paint.textAlign = Paint.Align.RIGHT
    canvas.drawText("ESTIMATE (INR)", contentRight - 10f, y + 16f, paint)
    paint.textAlign = Paint.Align.LEFT

    y += 28f

    val rows = buildList {
      booking.services.forEach { s -> add(s.name to s.effectivePrice) }
      jobCard?.partsUsed?.forEach { part -> add("Part: ${part.partName} (x${part.quantity})" to part.totalPrice) }
    }
    val visibleRows = rows.take(9)
    visibleRows.forEachIndexed { idx, (label, amt) ->
      paint.color = if (idx % 2 == 0) Color.WHITE else CARD_BG
      canvas.drawRect(RectF(MARGIN, y, contentRight, y + 22f), paint)

      paint.color = BRAND_DARK
      paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      paint.textSize = 9.5f
      canvas.drawText("${idx + 1}", MARGIN + 10f, y + 15f, paint)
      canvas.drawText(label.take(66), MARGIN + 34f, y + 15f, paint)
      paint.textAlign = Paint.Align.RIGHT
      paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      canvas.drawText("Rs. $amt", contentRight - 10f, y + 15f, paint)
      paint.textAlign = Paint.Align.LEFT

      y += 22f
    }

    y += 10f

    // Totals Summary Card
    val summaryH = 68f
    paint.color = CARD_BG
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + summaryH), 8f, 8f, paint)
    paint.style = Paint.Style.STROKE
    paint.color = BORDER_COL
    canvas.drawRoundRect(RectF(MARGIN, y, contentRight, y + summaryH), 8f, 8f, paint)
    paint.style = Paint.Style.FILL

    paint.color = SLATE_MUTED
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 10f
    canvas.drawText("Subtotal: Rs. ${booking.subtotal}   |   Discount: -Rs. ${booking.discountAmount}", MARGIN + 12f, y + 20f, paint)

    paint.color = if (booking.isPaid) GREEN_OK else BRAND_CRIMSON
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    canvas.drawText(
      "Payment Status: ${if (booking.isPaid) "PAID (${booking.paymentMethod})" else "Payable at Delivery (${booking.paymentMethod})"}",
      MARGIN + 12f,
      y + 38f,
      paint
    )

    paint.textAlign = Paint.Align.RIGHT
    paint.color = BRAND_CRIMSON
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 15f
    canvas.drawText("Total: Rs. ${booking.totalAmount}", contentRight - 12f, y + 34f, paint)
    paint.textAlign = Paint.Align.LEFT

    paint.color = SLATE_MUTED
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 9f
    canvas.drawText("Promised Delivery: ${booking.scheduledDate} ${booking.scheduledTimeSlot}", MARGIN + 12f, y + 54f, paint)

    // Signature and footer
    val footerTop = PAGE_HEIGHT - 84f
    paint.color = BORDER_COL
    paint.strokeWidth = 1f
    canvas.drawLine(MARGIN, footerTop, contentRight, footerTop, paint)

    paint.color = BRAND_DARK
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = 9.5f
    canvas.drawText("Workshop / Advisor Signature", MARGIN, footerTop + 26f, paint)
    paint.textAlign = Paint.Align.RIGHT
    canvas.drawText("Customer Acceptance Signature", contentRight, footerTop + 26f, paint)
    paint.textAlign = Paint.Align.LEFT

    paint.color = SLATE_MUTED
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    paint.textSize = 8.5f
    canvas.drawText(
      "Powered by NandhiApp® Workshop Management Suite • www.nandhiapp.co.in • Support: 77080 44044",
      MARGIN,
      PAGE_HEIGHT - 22f,
      paint
    )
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
}
