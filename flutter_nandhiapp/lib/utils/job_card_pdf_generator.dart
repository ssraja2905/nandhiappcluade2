import 'dart:convert';
import 'dart:typed_data';
import '../models/models.dart';
import 'platform_bridge.dart';

class JobCardPdfPayload {
  final String jobCardNumber;
  final String customerName;
  final String customerPhone;
  final String vehicleMakeModel;
  final String regNumber;
  final String vin;
  final String engineNo;
  final String odometerKm;
  final String fuelLevel;
  final String advisorName;
  final String technicianName;
  final String complaints;
  final bool spareWheelPresent;
  final bool toolkitPresent;
  final bool floorMatsPresent;
  final bool audioSystemPresent;
  final String inspectionNotes;

  const JobCardPdfPayload({
    required this.jobCardNumber,
    required this.customerName,
    required this.customerPhone,
    required this.vehicleMakeModel,
    required this.regNumber,
    required this.vin,
    required this.engineNo,
    required this.odometerKm,
    required this.fuelLevel,
    required this.advisorName,
    required this.technicianName,
    required this.complaints,
    required this.spareWheelPresent,
    required this.toolkitPresent,
    required this.floorMatsPresent,
    required this.audioSystemPresent,
    required this.inspectionNotes,
  });
}

/// Generates an official NandhiApp-branded A4 PDF 1.4 letterhead document
/// for Automobile Job Cards with workshop logo/details, inspection checks,
/// and service/billing summary, ready for iOS Share Sheet & WhatsApp.
class JobCardPdfGenerator {
  static JobCardPdfPayload buildPayload(Booking booking, JobCard? jobCard) {
    return JobCardPdfPayload(
      jobCardNumber: jobCard?.jobCardNumber ?? 'JC-${booking.bookingNumber}',
      customerName: booking.customerName,
      customerPhone: booking.customerPhone,
      vehicleMakeModel: '${booking.vehicle.make} ${booking.vehicle.model}'.trim(),
      regNumber: booking.vehicle.regNumber,
      vin: jobCard?.vinNumber ?? '',
      engineNo: jobCard?.engineNumber ?? '',
      odometerKm: (jobCard?.odometerKm ?? booking.vehicle.odometerKm).toString(),
      fuelLevel: (jobCard?.fuelLevelGauge.isNotEmpty == true ? jobCard!.fuelLevelGauge : jobCard?.fuelLevel) ?? '1/2',
      advisorName: (jobCard?.serviceAdvisorName.isNotEmpty == true ? jobCard!.serviceAdvisorName : booking.serviceAdvisor) ?? 'Assigned at Bay',
      technicianName: (jobCard?.assignedTechnician.isNotEmpty == true ? jobCard!.assignedTechnician : booking.technicianName) ?? 'Assigned at Bay',
      complaints: (jobCard?.customerComplaints.isNotEmpty == true ? jobCard!.customerComplaints : booking.customerNotes),
      spareWheelPresent: jobCard?.spareWheelPresent ?? true,
      toolkitPresent: jobCard?.toolkitPresent ?? true,
      floorMatsPresent: jobCard?.floorMatsPresent ?? true,
      audioSystemPresent: jobCard?.musicSystemPresent ?? true,
      inspectionNotes: (jobCard?.scratchesReport.isNotEmpty == true ? jobCard!.scratchesReport : 'Standard check completed'),
    );
  }

  static String _escPdf(String s) {
    final clean = s.replaceAll('₹', 'Rs.').replaceAll('•', '|');
    final buf = StringBuffer();
    for (final code in clean.codeUnits) {
      if (code < 32 || code > 126) continue;
      final ch = String.fromCharCode(code);
      if (ch == r'\' || ch == '(' || ch == ')') buf.write(r'\');
      buf.write(ch);
    }
    return buf.toString();
  }

  static String _toSafeAscii(String raw) {
    final buf = StringBuffer();
    for (final code in raw.codeUnits) {
      if (code == 10 || code == 13 || (code >= 32 && code <= 126)) {
        buf.writeCharCode(code);
      } else if (code == 8226) {
        buf.write('|');
      }
    }
    return buf.toString();
  }

  static Uint8List generateJobCardPdfBytes({
    required Booking booking,
    required Workshop? workshop,
    required JobCard? jobCard,
    required JobCardPdfPayload payload,
  }) {
    final wsName = workshop?.name.isNotEmpty == true ? workshop!.name : booking.workshopName;
    final wsPhone = workshop?.phone.isNotEmpty == true ? workshop!.phone : booking.workshopPhone;
    final wsAddr = [
      if (workshop?.address.isNotEmpty == true) workshop!.address,
      workshop?.locality ?? booking.workshopLocality,
      if (workshop?.city.isNotEmpty == true) workshop!.city,
    ].where((e) => e.isNotEmpty).join(', ');
    final wsGst = workshop?.gstNumber ?? '';

    final stream = StringBuffer();

    // Header dark slate banner + crimson accent bar
    stream.writeln('0.06 0.09 0.16 rg 0 746 595 96 re f');
    stream.writeln('0.85 0.12 0.16 rg 0 742 595 6 re f');

    // Brand Title in White
    stream.writeln('BT /F2 19 Tf 1 1 1 rg 1 0 0 1 32 802 Tm (NandhiApp) Tj ET');
    stream.writeln('BT /F1 9 Tf 0.8 0.84 0.9 rg 1 0 0 1 32 786 Tm (EVERYTHING AUTOMOTIVE. ONE APP) Tj ET');
    stream.writeln('BT /F2 9.5 Tf 1 0.82 0.83 rg 1 0 0 1 32 770 Tm (OFFICIAL DIGITAL WORKSHOP JOB CARD LETTERHEAD) Tj ET');

    // Job Card # Top Right
    stream.writeln('BT /F2 13 Tf 1 1 1 rg 1 0 0 1 420 802 Tm (${_escPdf(payload.jobCardNumber)}) Tj ET');
    stream.writeln('BT /F1 9 Tf 0.85 0.88 0.94 rg 1 0 0 1 420 785 Tm (Status: ${_escPdf(booking.status.display)}) Tj ET');
    stream.writeln('BT /F1 8.5 Tf 0.8 0.84 0.9 rg 1 0 0 1 420 770 Tm (${_escPdf(booking.scheduledDate)}) Tj ET');

    // Workshop Box
    stream.writeln('0.97 0.98 0.99 rg 32 664 531 64 re f');
    stream.writeln('0.88 0.91 0.94 RG 1 w 32 664 531 64 re S');
    stream.writeln('BT /F2 12 Tf 0.06 0.09 0.16 rg 1 0 0 1 44 708 Tm (${_escPdf(wsName)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 44 692 Tm (${_escPdf(wsAddr.length > 78 ? wsAddr.substring(0, 78) : wsAddr)}) Tj ET');
    final contact = 'Phone: $wsPhone${wsGst.isNotEmpty ? '  |  GSTIN: $wsGst' : ''}';
    stream.writeln('BT /F1 9 Tf 0.35 0.42 0.52 rg 1 0 0 1 44 676 Tm (${_escPdf(contact)}) Tj ET');

    // Two-column Customer & Vehicle specs
    stream.writeln('0.99 0.99 1.0 rg 32 544 258 106 re f 0.88 0.91 0.94 RG 32 544 258 106 re S');
    stream.writeln('0.99 0.99 1.0 rg 305 544 258 106 re f 0.88 0.91 0.94 RG 305 544 258 106 re S');

    stream.writeln('BT /F2 9 Tf 0.85 0.12 0.16 rg 1 0 0 1 42 634 Tm (CUSTOMER & ADVISOR) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 616 Tm (Name: ${_escPdf(payload.customerName)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 599 Tm (Phone: ${_escPdf(payload.customerPhone)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 582 Tm (Booking #: ${_escPdf(booking.bookingNumber)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 565 Tm (Advisor: ${_escPdf(payload.advisorName)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 550 Tm (Tech: ${_escPdf(payload.technicianName)}) Tj ET');

    stream.writeln('BT /F2 9 Tf 0.85 0.12 0.16 rg 1 0 0 1 315 634 Tm (VEHICLE SPECIFICATION) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 315 616 Tm (Model: ${_escPdf(payload.vehicleMakeModel)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 315 599 Tm (Reg No: ${_escPdf(payload.regNumber)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 315 582 Tm (Odo: ${_escPdf(payload.odometerKm)} KM | Fuel: ${_escPdf(payload.fuelLevel)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 315 565 Tm (VIN: ${_escPdf(payload.vin.isEmpty ? "-" : payload.vin)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 315 550 Tm (Engine: ${_escPdf(payload.engineNo.isEmpty ? "-" : payload.engineNo)}) Tj ET');

    // Inventory & Inspection Box
    stream.writeln('0.97 0.98 0.99 rg 32 438 531 92 re f 0.88 0.91 0.94 RG 32 438 531 92 re S');
    stream.writeln('BT /F2 9 Tf 0.85 0.12 0.16 rg 1 0 0 1 42 514 Tm (PRE-SERVICE 40-POINT INVENTORY CHECK) Tj ET');
    final invLine = 'Spare Wheel: ${payload.spareWheelPresent ? "YES" : "NO"}   |   Toolkit: ${payload.toolkitPresent ? "YES" : "NO"}   |   Floor Mats: ${payload.floorMatsPresent ? "YES" : "NO"}   |   Audio: ${payload.audioSystemPresent ? "YES" : "NO"}';
    stream.writeln('BT /F2 9 Tf 0.09 0.64 0.29 rg 1 0 0 1 42 496 Tm (${_escPdf(invLine)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.2 0.25 0.33 rg 1 0 0 1 42 476 Tm (Body Check: ${_escPdf(payload.inspectionNotes)}) Tj ET');
    stream.writeln('BT /F1 9.5 Tf 0.2 0.25 0.33 rg 1 0 0 1 42 456 Tm (Complaints: ${_escPdf(payload.complaints.isEmpty ? "Periodic Inspection & Service" : payload.complaints)}) Tj ET');

    // Table Header
    stream.writeln('0.06 0.09 0.16 rg 32 400 531 24 re f');
    stream.writeln('BT /F2 9.5 Tf 1 1 1 rg 1 0 0 1 42 408 Tm (#   SERVICE / SPARES DESCRIPTION) Tj ET');
    stream.writeln('BT /F2 9.5 Tf 1 1 1 rg 1 0 0 1 475 408 Tm (ESTIMATE (INR)) Tj ET');

    var y = 380;
    final rows = <(String, int)>[
      ...booking.services.map((s) => (s.name, s.effectivePrice)),
      if (jobCard != null) ...jobCard.partsUsed.map((p) => ('Part: ${p.partName} (x${p.quantity})', p.totalPrice)),
      if (jobCard != null) ...jobCard.laborItems.map((l) => ('Labour: ${l.description}', l.charge)),
    ];
    if (rows.isEmpty) {
      rows.add(('General Inspection & Service', jobCard?.calculatedTotalCost ?? booking.totalAmount));
    }
    var idx = 1;
    for (final (label, amt) in rows.take(9)) {
      final cleanLabel = label.length > 62 ? '${label.substring(0, 62)}...' : label;
      stream.writeln('BT /F1 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 42 $y Tm ($idx. ${_escPdf(cleanLabel)}) Tj ET');
      stream.writeln('BT /F2 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 485 $y Tm (Rs. $amt) Tj ET');
      y -= 20;
      idx++;
    }

    final effectiveTotal = (jobCard != null && jobCard.calculatedTotalCost > 0)
        ? jobCard.calculatedTotalCost
        : booking.totalAmount;

    // Totals Card
    final boxTop = (y - 68).clamp(110, 340);
    stream.writeln('0.97 0.98 0.99 rg 32 $boxTop 531 58 re f 0.88 0.91 0.94 RG 32 $boxTop 531 58 re S');
    stream.writeln('BT /F1 9.5 Tf 0.35 0.42 0.52 rg 1 0 0 1 44 ${boxTop + 38} Tm (Subtotal: Rs. ${booking.subtotal > 0 ? booking.subtotal : effectiveTotal}  |  Discount: -Rs. ${booking.discountAmount}) Tj ET');
    stream.writeln('BT /F2 10 Tf 0.06 0.09 0.16 rg 1 0 0 1 44 ${boxTop + 18} Tm (Payment: ${booking.isPaid ? "PAID" : "Payable"} via ${_escPdf(booking.paymentMethod.isEmpty ? "UPI / Cash" : booking.paymentMethod)}) Tj ET');
    stream.writeln('BT /F2 14 Tf 0.85 0.12 0.16 rg 1 0 0 1 430 ${boxTop + 26} Tm (Total: Rs. $effectiveTotal) Tj ET');

    // Signature & Footer
    stream.writeln('0.85 0.88 0.92 RG 1 w 32 76 m 563 76 l S');
    stream.writeln('BT /F2 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 32 54 Tm (Workshop / Advisor Signature) Tj ET');
    stream.writeln('BT /F2 9.5 Tf 0.06 0.09 0.16 rg 1 0 0 1 410 54 Tm (Customer Acceptance Signature) Tj ET');
    stream.writeln('BT /F1 8.5 Tf 0.45 0.5 0.58 rg 1 0 0 1 32 24 Tm (Powered by NandhiApp Workshop Management Suite | www.nandhiapp.co.in | Support: 77080 44044) Tj ET');

    final contentStr = _toSafeAscii(stream.toString());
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

  static Future<bool> shareJobCardPdfViaWhatsApp({
    required Booking booking,
    required Workshop? workshop,
    required JobCard? jobCard,
    required JobCardPdfPayload payload,
    required String whatsappMessageText,
  }) async {
    final pdfBytes = generateJobCardPdfBytes(
      booking: booking,
      workshop: workshop,
      jobCard: jobCard,
      payload: payload,
    );
    final safeNo = booking.bookingNumber.replaceAll(RegExp(r'[^A-Za-z0-9_-]'), '_');
    final shared = await PlatformBridge.shareFile(
      filename: 'NandhiApp_JobCard_$safeNo.pdf',
      bytes: pdfBytes,
      text: whatsappMessageText,
      preferWhatsApp: true,
    );
    if (!shared) {
      return PlatformBridge.openWhatsApp(
        phone: booking.customerPhone,
        message: whatsappMessageText,
      );
    }
    return shared;
  }
}
