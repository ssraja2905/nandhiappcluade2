import 'dart:convert';
import 'dart:typed_data';
import '../models/models.dart';
import 'platform_bridge.dart';

/// Generates an official NandhiApp-branded A4 PDF 1.4 Tax Invoice letterhead
/// matching the Job Card PDF styling, ready to share on WhatsApp (Android & iOS).
class BookingInvoicePdfGenerator {
  /// Returns true once the workshop completes service AND payment process is completed.
  static bool isInvoiceReady(Booking booking) {
    final serviceDone = booking.status == BookingStatus.serviceCompleted ||
        booking.status == BookingStatus.readyForPickup ||
        booking.status == BookingStatus.delivered;
    return serviceDone && booking.isPaid;
  }

  static Invoice buildInvoiceForBooking(Booking booking, Workshop? workshop) {
    final existing = booking.invoice;
    final grandTotal = (existing?.grandTotal ?? booking.totalAmount).clamp(0, 100000000);
    final discount = (existing?.discountTotal ?? booking.discountAmount).clamp(0, grandTotal);
    final gstAmount = (existing != null && existing.gstAmount > 0)
        ? existing.gstAmount
        : (grandTotal - (grandTotal * 100 ~/ 118));
    final taxableBase = (grandTotal - gstAmount).clamp(0, grandTotal);
    final partsTotal = (existing != null && existing.partsTotal > 0)
        ? existing.partsTotal
        : (taxableBase * 0.40).round();
    final labourTotal = (existing != null && existing.labourTotal > 0)
        ? existing.labourTotal
        : (taxableBase - partsTotal).clamp(0, taxableBase);
    final gstin = (existing?.workshopGstin.isNotEmpty == true)
        ? existing!.workshopGstin
        : ((workshop?.gstNumber.isNotEmpty == true) ? workshop!.gstNumber : '33AABCN1234F1Z5');

    return Invoice(
      invoiceNumber: (existing?.invoiceNumber.isNotEmpty == true)
          ? existing!.invoiceNumber
          : 'INV-${booking.bookingNumber}',
      date: (existing?.date.isNotEmpty == true) ? existing!.date : booking.scheduledDate,
      partsTotal: partsTotal,
      labourTotal: labourTotal,
      discountTotal: discount,
      gstAmount: gstAmount,
      grandTotal: grandTotal,
      paymentMode: booking.paymentMethod.isNotEmpty
          ? booking.paymentMethod
          : (existing?.paymentMode ?? 'Online / UPI'),
      isPaid: booking.isPaid || (existing?.isPaid == true),
      workshopGstin: gstin,
    );
  }

  static String buildWhatsAppInvoiceMessage(Booking booking, Invoice invoice, {JobCard? jobCard}) {
    final serviceLines = <String>[
      ...booking.services.map((s) => '• ${s.name} - Rs. ${s.effectivePrice}'),
      if (jobCard != null) ...jobCard.partsUsed.map((p) => '• Part: ${p.partName} (x${p.quantity}) - Rs. ${p.totalPrice}'),
    ];
    final itemsText = serviceLines.isEmpty
        ? '• Automotive Service & Spares - Rs. ${invoice.grandTotal}'
        : serviceLines.join('\n');

    return '🧾 *${booking.workshopName.toUpperCase()}*\n'
        '✅ *TAX INVOICE #${invoice.invoiceNumber}*\n'
        '=================================\n'
        '*Booking #:* ${booking.bookingNumber}\n'
        '*Customer:* ${booking.customerName}\n'
        '*Vehicle:* ${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})\n'
        '*Invoice Date:* ${invoice.date}\n\n'
        '*Services & Spares:*\n'
        '$itemsText\n\n'
        '*GST (CGST 9% + SGST 9%):* Rs. ${invoice.gstAmount} (incl.)\n'
        '${invoice.discountTotal > 0 ? '*Discount:* -Rs. ${invoice.discountTotal}\n' : ''}'
        '*Grand Total:* Rs. ${invoice.grandTotal}\n'
        '*Payment Status:* ${invoice.isPaid ? 'PAID via ${invoice.paymentMode}' : 'PAYMENT PENDING'}\n\n'
        '_Official NandhiApp Tax Invoice PDF attached. Thank you for servicing with ${booking.workshopName}! Contact ${booking.workshopPhone} for any support._';
  }

  static String _escPdf(String s) {
    final clean = s.replaceAll('₹', 'Rs.');
    final buf = StringBuffer();
    for (final code in clean.codeUnits) {
      if (code < 32 || code > 126) continue;
      final ch = String.fromCharCode(code);
      if (ch == r'\' || ch == '(' || ch == ')') buf.write(r'\');
      buf.write(ch);
    }
    return buf.toString();
  }

  static Uint8List generateBookingInvoicePdfBytes({
    required Booking booking,
    required Workshop? workshop,
    required JobCard? jobCard,
    required Invoice invoice,
  }) {
    final wsName = workshop?.name.isNotEmpty == true ? workshop!.name : booking.workshopName;
    final wsPhone = workshop?.phone.isNotEmpty == true ? workshop!.phone : booking.workshopPhone;
    final wsAddr = [
      if (workshop?.address.isNotEmpty == true) workshop!.address,
      workshop?.locality ?? booking.workshopLocality,
      if (workshop?.city.isNotEmpty == true) workshop!.city,
    ].where((e) => e.isNotEmpty).join(', ');
    final jobCardNo = jobCard?.jobCardNumber ?? 'JC-${booking.bookingNumber}';

    final stream = StringBuffer();

    // 1. Header dark slate banner + crimson accent bar
    stream.writeln('0.06 0.09 0.16 rg 0 746 595 96 re f');
    stream.writeln('0.85 0.12 0.16 rg 0 742 595 6 re f');

    // Brand Title in White
    stream.writeln('BT /F2 19 Tf 1 1 1 rg 1 0 0 1 32 802 Tm (NandhiApp) Tj ET');
    stream.writeln('BT /F1 9 Tf 0.8 0.84 0.9 rg 1 0 0 1 32 786 Tm (EVERYTHING AUTOMOTIVE. ONE APP) Tj ET');
    stream.writeln('BT /F2 9.5 Tf 1 0.82 0.83 rg 1 0 0 1 32 770 Tm (OFFICIAL GST TAX INVOICE & PAID RECEIPT) Tj ET');

    // Invoice # Top Right
    stream.writeln('BT /F2 13 Tf 1 1 1 rg 1 0 0 1 405 802 Tm (${_escPdf(invoice.invoiceNumber)}) Tj ET');
    if (invoice.isPaid) {
      stream.writeln('BT /F2 9.5 Tf 0.29 0.87 0.5 rg 1 0 0 1 405 785 Tm (STATUS: PAID RECEIPT) Tj ET');
    } else {
      stream.writeln('BT /F2 9.5 Tf 0.98 0.75 0.14 rg 1 0 0 1 405 785 Tm (STATUS: PAYMENT PENDING) Tj ET');
    }
    stream.writeln('BT /F1 8.5 Tf 0.8 0.84 0.9 rg 1 0 0 1 405 770 Tm (Date: ${_escPdf(invoice.date)}) Tj ET');

    // 2. Workshop Box
    stream.writeln('0.97 0.98 0.99 rg 32 664 531 64 re f');
    stream.writeln('0.88 0.91 0.94 RG 1 w 32 664 531 64 re S');
    stream.writeln('BT /F2 12 Tf 0.06 0.09 0.16 rg 1 0 0 1 44 708 Tm (${_escPdf(wsName)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 44 692 Tm (${_escPdf(wsAddr.length > 78 ? wsAddr.substring(0, 78) : wsAddr)}) Tj ET');
    final contact = 'Phone: $wsPhone  |  GSTIN: ${invoice.workshopGstin}';
    stream.writeln('BT /F1 9 Tf 0.35 0.42 0.52 rg 1 0 0 1 44 676 Tm (${_escPdf(contact)}) Tj ET');

    // 3. Two-column Customer & Vehicle Info
    stream.writeln('0.99 0.99 1.0 rg 32 548 258 102 re f 0.88 0.91 0.94 RG 32 548 258 102 re S');
    stream.writeln('0.99 0.99 1.0 rg 305 548 258 102 re f 0.88 0.91 0.94 RG 305 548 258 102 re S');

    stream.writeln('BT /F2 9 Tf 0.85 0.12 0.16 rg 1 0 0 1 42 634 Tm (BILLED TO / CUSTOMER) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 616 Tm (Name: ${_escPdf(booking.customerName)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 599 Tm (Phone: ${_escPdf(booking.customerPhone)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 582 Tm (Booking #: ${_escPdf(booking.bookingNumber)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 565 Tm (Job Card: ${_escPdf(jobCardNo)}) Tj ET');

    stream.writeln('BT /F2 9 Tf 0.85 0.12 0.16 rg 1 0 0 1 315 634 Tm (VEHICLE & PAYMENT INFO) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 315 616 Tm (Vehicle: ${_escPdf('${booking.vehicle.make} ${booking.vehicle.model}'.trim())}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 315 599 Tm (Reg No: ${_escPdf(booking.vehicle.regNumber)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 315 582 Tm (Odometer: ${jobCard?.odometerKm ?? booking.vehicle.odometerKm} KM) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 315 565 Tm (Mode: ${_escPdf(invoice.paymentMode)}) Tj ET');

    // 4. Itemized Table Header
    stream.writeln('0.06 0.09 0.16 rg 32 508 531 24 re f');
    stream.writeln('BT /F2 9.5 Tf 1 1 1 rg 1 0 0 1 42 516 Tm (#   SERVICE / SPARES DESCRIPTION) Tj ET');
    stream.writeln('BT /F2 9.5 Tf 1 1 1 rg 1 0 0 1 355 516 Tm (HSN/SAC) Tj ET');
    stream.writeln('BT /F2 9.5 Tf 1 1 1 rg 1 0 0 1 475 516 Tm (AMOUNT (INR)) Tj ET');

    final rows = <(String, String, int)>[
      ...booking.services.map((s) => (s.name, '9987', s.effectivePrice)),
      if (jobCard != null) ...jobCard.partsUsed.map((p) => ('Part: ${p.partName} (x${p.quantity})', '8708', p.totalPrice)),
    ];
    if (rows.isEmpty) {
      rows.add(('Automotive General Service & Spares', '9987', invoice.grandTotal));
    }

    var y = 488;
    var idx = 1;
    for (final (label, hsn, amt) in rows.take(10)) {
      if (idx.isEven) {
        stream.writeln('0.97 0.98 0.99 rg 32 ${y - 6} 531 20 re f');
      }
      final cleanLabel = label.length > 48 ? '${label.substring(0, 48)}...' : label;
      stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 $y Tm ($idx. ${_escPdf(cleanLabel)}) Tj ET');
      stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 360 $y Tm ($hsn) Tj ET');
      stream.writeln('BT /F2 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 482 $y Tm (Rs. $amt) Tj ET');
      y -= 21;
      idx++;
    }

    // 5. Tax & Payment Summary Box
    final boxBottom = (y - 122).clamp(112, 340);
    if (invoice.isPaid) {
      stream.writeln('0.93 0.99 0.96 rg 32 $boxBottom 531 112 re f 0.09 0.64 0.29 RG 32 $boxBottom 531 112 re S');
    } else {
      stream.writeln('0.97 0.98 0.99 rg 32 $boxBottom 531 112 re f 0.88 0.91 0.94 RG 32 $boxBottom 531 112 re S');
    }

    stream.writeln('BT /F2 10 Tf 0.06 0.09 0.16 rg 1 0 0 1 44 ${boxBottom + 92} Tm (TAX & PAYMENT SUMMARY) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 44 ${boxBottom + 74} Tm (Spares & Consumables: Rs. ${invoice.partsTotal}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 44 ${boxBottom + 58} Tm (Service & Labour: Rs. ${invoice.labourTotal}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 44 ${boxBottom + 42} Tm (Payment Mode: ${_escPdf(invoice.paymentMode)}) Tj ET');
    if (invoice.isPaid) {
      stream.writeln('BT /F2 10.5 Tf 0.09 0.64 0.29 rg 1 0 0 1 44 ${boxBottom + 18} Tm (PAID IN FULL | Balance Due: Rs. 0) Tj ET');
    } else {
      stream.writeln('BT /F2 10.5 Tf 0.85 0.12 0.16 rg 1 0 0 1 44 ${boxBottom + 18} Tm (Balance Due: Rs. ${invoice.grandTotal}) Tj ET');
    }

    stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 360 ${boxBottom + 92} Tm (Subtotal: Rs. ${invoice.subtotal}) Tj ET');
    if (invoice.discountTotal > 0) {
      stream.writeln('BT /F1 9.5 Tf 0.85 0.12 0.16 rg 1 0 0 1 360 ${boxBottom + 76} Tm (Discount: -Rs. ${invoice.discountTotal}) Tj ET');
    }
    stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 360 ${boxBottom + 60} Tm (CGST (9%): Rs. ${invoice.cgst}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 360 ${boxBottom + 44} Tm (SGST (9%): Rs. ${invoice.sgst}) Tj ET');
    stream.writeln('BT /F2 13.5 Tf 0.85 0.12 0.16 rg 1 0 0 1 360 ${boxBottom + 18} Tm (GRAND TOTAL: Rs. ${invoice.grandTotal}) Tj ET');

    // 6. Warranty & Signature Footer
    stream.writeln('0.85 0.88 0.92 RG 1 w 32 88 m 563 88 l S');
    stream.writeln('BT /F1 8.5 Tf 0.45 0.5 0.58 rg 1 0 0 1 32 72 Tm (Warranty: 6 Months / 5,000 KM on OEM parts. Computer-generated GST Tax Invoice via NandhiApp.) Tj ET');
    stream.writeln('BT /F2 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 32 46 Tm (Customer Acknowledgement) Tj ET');
    stream.writeln('BT /F2 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 405 46 Tm (Authorised Workshop Signatory) Tj ET');
    stream.writeln('BT /F1 8.5 Tf 0.45 0.5 0.58 rg 1 0 0 1 32 22 Tm (Powered by NandhiApp Workshop Management Suite | www.nandhiapp.co.in | Support: 77080 44044) Tj ET');

    final contentStr = stream.toString();
    final contentBytes = ascii.encode(contentStr);

    const obj1 = '1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n';
    const obj2 = '2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n';
    const obj3 = '3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R /F2 6 0 R >> >> >>\nendobj\n';
    final obj4 = '4 0 obj\n<< /Length ${contentBytes.length} >>\nstream\n$contentStr\nendstream\nendobj\n';
    const obj5 = '5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n';
    const obj6 = '6 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>\nendobj\n';

    final out = StringBuffer('%PDF-1.4\n');
    final offsets = <int>[];
    for (final obj in [obj1, obj2, obj3, obj4, obj5, obj6]) {
      offsets.add(ascii.encode(out.toString()).length);
      out.write(obj);
    }
    final xrefOffset = ascii.encode(out.toString()).length;
    out.write('xref\n0 7\n0000000000 65535 f \n');
    for (final off in offsets) {
      out.write('${off.toString().padLeft(10, '0')} 00000 n \n');
    }
    out.write('trailer\n<< /Size 7 /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n');
    return Uint8List.fromList(ascii.encode(out.toString()));
  }

  static Future<bool> shareBookingInvoicePdfViaWhatsApp({
    required Booking booking,
    required Workshop? workshop,
    required JobCard? jobCard,
    Invoice? invoice,
  }) async {
    final resolvedInvoice = invoice ?? buildInvoiceForBooking(booking, workshop);
    final pdfBytes = generateBookingInvoicePdfBytes(
      booking: booking,
      workshop: workshop,
      jobCard: jobCard,
      invoice: resolvedInvoice,
    );
    final whatsappText = buildWhatsAppInvoiceMessage(booking, resolvedInvoice, jobCard: jobCard);
    final safeNo = resolvedInvoice.invoiceNumber.replaceAll(RegExp(r'[^A-Za-z0-9_-]'), '_');

    final shared = await PlatformBridge.shareFile(
      filename: 'NandhiApp_Invoice_$safeNo.pdf',
      bytes: pdfBytes,
      text: whatsappText,
      preferWhatsApp: true,
    );
    if (!shared) {
      return PlatformBridge.openWhatsApp(
        phone: booking.customerPhone,
        message: whatsappText,
      );
    }
    return shared;
  }
}
