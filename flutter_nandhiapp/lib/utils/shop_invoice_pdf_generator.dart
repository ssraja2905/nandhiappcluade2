import 'dart:convert';
import 'dart:typed_data';
import '../models/models.dart';

/// PDF 1.4 tax invoice generator for shop orders.
class ShopInvoicePdfGenerator {
  static String _esc(String raw) {
    final ascii = raw.replaceAll('₹', 'Rs.').replaceAll(RegExp(r'[^\x20-\x7E]'), ' ');
    return ascii
        .replaceAll(r'\', r'\\')
        .replaceAll('(', r'\(')
        .replaceAll(')', r'\)');
  }

  static Uint8List generateOrderInvoicePdf(ShopOrder order, ShopConfig config) {
    final buf = StringBuffer();
    void line(String text, double x, double y, {int size = 10, bool bold = false}) {
      final font = bold ? '/F2' : '/F1';
      buf.writeln('BT $font $size Tf $x $y Td (${_esc(text)}) Tj ET');
    }

    // Header navy banner
    buf.writeln('0.06 0.09 0.16 rg 36 740 523 68 re f');
    buf.writeln('1 1 1 rg');
    line('NandhiApp', 50, 782, size: 20, bold: true);
    line('Everything Automotive. One App - Tax Invoice', 50, 764, size: 10);
    line('INV: ${order.invoiceNumber.isNotEmpty ? order.invoiceNumber : order.orderNumber}', 390, 782, size: 11, bold: true);
    line('Order: ${order.orderNumber}', 390, 764, size: 9);

    // Accent strip
    buf.writeln('0.90 0.04 0.08 rg 36 736 523 4 re f');

    buf.writeln('0.06 0.09 0.16 rg');
    line('Sold By: ${config.sellerLegalName}', 40, 712, size: 10, bold: true);
    line('GSTIN: ${config.sellerGstin} | ${config.sellerAddress}', 40, 698, size: 9);

    line('Billed & Shipped To:', 40, 672, size: 10, bold: true);
    line('${order.customerName} (${order.customerPhone})', 40, 658, size: 9);
    if (order.deliveryAddress != null) {
      final addr = order.deliveryAddress!.formattedFull();
      final part1 = addr.length > 82 ? addr.substring(0, 82) : addr;
      line(part1, 40, 645, size: 9);
      if (addr.length > 82) {
        line(addr.substring(82), 40, 633, size: 9);
      }
    }

    // Items table header
    buf.writeln('0.94 0.96 0.98 rg 36 600 523 20 re f');
    buf.writeln('0.06 0.09 0.16 rg');
    line('ITEM / SKU', 44, 606, size: 9, bold: true);
    line('QTY', 340, 606, size: 9, bold: true);
    line('RATE', 390, 606, size: 9, bold: true);
    line('GST', 448, 606, size: 9, bold: true);
    line('AMOUNT', 500, 606, size: 9, bold: true);

    var y = 582.0;
    for (final item in order.items) {
      if (y < 140) break;
      final title = item.name.length > 44 ? '${item.name.substring(0, 41)}...' : item.name;
      line('$title (${item.productCode})', 44, y, size: 9, bold: true);
      line('${item.quantity}', 344, y, size: 9);
      line('Rs.${item.unitPrice.toStringAsFixed(0)}', 390, y, size: 9);
      line('${item.gstRate.toStringAsFixed(0)}%', 450, y, size: 9);
      line('Rs.${item.lineTotal.toStringAsFixed(2)}', 500, y, size: 9, bold: true);
      y -= 18;
    }

    // Summary Box
    final boxY = y - 24;
    buf.writeln('0.96 0.97 0.99 rg 310 ${boxY - 92} 248 106 re f');
    buf.writeln('0.06 0.09 0.16 rg');
    line('Subtotal:', 324, boxY - 6, size: 9);
    line('Rs.${order.subtotal.toStringAsFixed(2)}', 475, boxY - 6, size: 9);
    line('Discount (${order.couponCode ?? "None"}):', 324, boxY - 22, size: 9);
    line('-Rs.${order.discountAmount.toStringAsFixed(2)}', 475, boxY - 22, size: 9);
    line('CGST + SGST:', 324, boxY - 38, size: 9);
    line('Rs.${order.gstAmount.toStringAsFixed(2)}', 475, boxY - 38, size: 9);
    line('Delivery (${order.deliveryMethod.title}):', 324, boxY - 54, size: 9);
    line('Rs.${order.deliveryCharge.toStringAsFixed(2)}', 475, boxY - 54, size: 9);
    line('GRAND TOTAL:', 324, boxY - 76, size: 11, bold: true);
    line('Rs.${order.totalAmount.toStringAsFixed(2)}', 472, boxY - 76, size: 11, bold: true);

    line('Payment Status: ${order.paymentStatus.display} | Ref: ${order.razorpayPaymentId}', 40, 72, size: 9, bold: true);
    line('This is a computer-generated GST tax invoice by NandhiApp Automotive Marketplace.', 40, 52, size: 8);

    final streamStr = buf.toString();
    final streamLen = utf8.encode(streamStr).length;

    final objects = <String>[
      '1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n',
      '2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n',
      '3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R /F2 5 0 R >> >> /Contents 6 0 R >>\nendobj\n',
      '4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n',
      '5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>\nendobj\n',
      '6 0 obj\n<< /Length $streamLen >>\nstream\n$streamStr\nendstream\nendobj\n',
    ];

    final out = StringBuffer('%PDF-1.4\n');
    final offsets = <int>[0];
    for (final obj in objects) {
      offsets.add(utf8.encode(out.toString()).length);
      out.write(obj);
    }
    final xrefStart = utf8.encode(out.toString()).length;
    out.writeln('xref');
    out.writeln('0 ${objects.length + 1}');
    out.writeln('0000000000 65535 f ');
    for (var i = 1; i < offsets.length; i++) {
      out.writeln('${offsets[i].toString().padLeft(10, '0')} 00000 n ');
    }
    out.writeln('trailer');
    out.writeln('<< /Size ${objects.length + 1} /Root 1 0 R >>');
    out.writeln('startxref');
    out.writeln('$xrefStart');
    out.write('%%EOF');
    return Uint8List.fromList(utf8.encode(out.toString()));
  }
}
