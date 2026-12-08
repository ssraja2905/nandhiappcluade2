import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';
import '../models/models.dart';

class ExcelColumnSpec {
  final String header;
  final bool required;
  final String formatHint;
  final String sampleValue;

  const ExcelColumnSpec({
    required this.header,
    required this.required,
    required this.formatHint,
    required this.sampleValue,
  });
}

class ExcelImportResult {
  final List<Product> products;
  final List<String> errors;
  final int totalRowsRead;

  const ExcelImportResult({
    required this.products,
    required this.errors,
    required this.totalRowsRead,
  });
}

/// Pure-Dart OOXML (.xlsx) & CSV Utility matching Android ProductExcelHelper.kt
/// Zero external package dependencies — uses built-in dart:io ZLibCodec + CRC32.
class ProductExcelHelper {
  static const List<ExcelColumnSpec> columns = [
    ExcelColumnSpec(header: 'productCode', required: true, formatHint: 'Unique SKU (e.g. NAN-OIL-001)', sampleValue: 'NAN-OIL-001'),
    ExcelColumnSpec(header: 'name', required: true, formatHint: 'Product display title', sampleValue: 'Castrol EDGE 5W-30 Fully Synthetic (4L)'),
    ExcelColumnSpec(header: 'brand', required: false, formatHint: 'Manufacturer / brand', sampleValue: 'Castrol'),
    ExcelColumnSpec(header: 'categoryName', required: false, formatHint: 'Category name or ID', sampleValue: 'Engine Oil'),
    ExcelColumnSpec(header: 'price', required: true, formatHint: 'Selling price in INR', sampleValue: '2499'),
    ExcelColumnSpec(header: 'mrp', required: false, formatHint: 'Maximum retail price (>= price)', sampleValue: '3100'),
    ExcelColumnSpec(header: 'gstRate', required: false, formatHint: '0, 5, 12, 18, or 28', sampleValue: '18'),
    ExcelColumnSpec(header: 'priceIncludesGst', required: false, formatHint: 'TRUE or FALSE', sampleValue: 'TRUE'),
    ExcelColumnSpec(header: 'hsnCode', required: false, formatHint: 'GST HSN code', sampleValue: '27101980'),
    ExcelColumnSpec(header: 'stockQty', required: true, formatHint: 'Available inventory units', sampleValue: '25'),
    ExcelColumnSpec(header: 'lowStockThreshold', required: false, formatHint: 'Low-stock alert threshold', sampleValue: '5'),
    ExcelColumnSpec(header: 'maxOrderQuantity', required: false, formatHint: 'Max units per order', sampleValue: '10'),
    ExcelColumnSpec(header: 'status', required: false, formatHint: 'ACTIVE, DRAFT, or INACTIVE', sampleValue: 'ACTIVE'),
    ExcelColumnSpec(header: 'shortDescription', required: false, formatHint: 'Short card summary', sampleValue: 'High-performance Titanium FST engine oil'),
    ExcelColumnSpec(header: 'description', required: false, formatHint: 'Detailed product specs', sampleValue: 'Recommended for turbocharged petrol & diesel engines.'),
    ExcelColumnSpec(header: 'isFeatured', required: false, formatHint: 'TRUE or FALSE', sampleValue: 'TRUE'),
    ExcelColumnSpec(header: 'isDeal', required: false, formatHint: 'TRUE or FALSE', sampleValue: 'TRUE'),
    ExcelColumnSpec(header: 'isBestSeller', required: false, formatHint: 'TRUE or FALSE', sampleValue: 'FALSE'),
    ExcelColumnSpec(header: 'isNewArrival', required: false, formatHint: 'TRUE or FALSE', sampleValue: 'FALSE'),
  ];

  static const List<List<String>> sampleRows = [
    [
      'NAN-OIL-001',
      'Castrol EDGE 5W-30 Fully Synthetic (4L)',
      'Castrol',
      'Engine Oil',
      '2499',
      '3100',
      '18',
      'TRUE',
      '27101980',
      '25',
      '5',
      '10',
      'ACTIVE',
      'High-performance Titanium FST engine oil',
      'Recommended for modern petrol and diesel passenger vehicles.',
      'TRUE',
      'TRUE',
      'TRUE',
      'FALSE',
    ],
    [
      'NAN-BRK-002',
      'Bosch Front Ceramic Brake Pad Set',
      'Bosch',
      'Spares & Filters',
      '1650',
      '2150',
      '28',
      'TRUE',
      '87083000',
      '14',
      '4',
      '6',
      'ACTIVE',
      'Low-dust quiet ceramic OEM front brake pads',
      'Precision chamfered ceramic friction material for city and highway braking.',
      'FALSE',
      'TRUE',
      'FALSE',
      'TRUE',
    ],
  ];

  static Uint8List buildSampleTemplateXlsx() {
    final header = columns.map((c) => c.header).toList();
    return _writeXlsxTable([header, ...sampleRows], sheetName: 'ProductTemplate');
  }

  static Uint8List buildProductsXlsx(List<Product> products, List<ProductCategory> categories) {
    final header = columns.map((c) => c.header).toList();
    final catById = {for (final c in categories) c.id: c};
    final rows = products.map((p) {
      final catName = p.categoryName.isNotEmpty ? p.categoryName : (catById[p.categoryId]?.name ?? '');
      return [
        p.productCode,
        p.name,
        p.brand,
        catName,
        _formatNum(p.price),
        _formatNum(p.mrp),
        p.gstRate.toString(),
        p.priceIncludesGst ? 'TRUE' : 'FALSE',
        p.hsnCode,
        p.stockQty.toString(),
        p.lowStockThreshold.toString(),
        p.maxOrderQuantity.toString(),
        p.status.name.toUpperCase(),
        p.shortDescription,
        p.description,
        p.isFeatured ? 'TRUE' : 'FALSE',
        p.isDeal ? 'TRUE' : 'FALSE',
        p.isBestSeller ? 'TRUE' : 'FALSE',
        p.isNewArrival ? 'TRUE' : 'FALSE',
      ];
    }).toList();
    final dataRows = rows.isEmpty ? sampleRows : rows;
    return _writeXlsxTable([header, ...dataRows], sheetName: 'NandhiProducts');
  }

  static String buildSampleCsv() {
    final allRows = [columns.map((c) => c.header).toList(), ...sampleRows];
    return allRows
        .map((r) => r.map((cell) => '"${cell.replaceAll('"', '""')}"').join(','))
        .join('\n');
  }

  static ExcelImportResult parseProductsFromBytes(
    Uint8List bytes,
    List<ProductCategory> existingCategories,
    List<Product> existingProducts, {
    String sellerType = 'ADMIN',
    String workshopId = '',
    String workshopName = '',
  }) {
    if (bytes.isEmpty) {
      return const ExcelImportResult(products: [], errors: ['Selected file is empty.'], totalRowsRead: 0);
    }

    final isZipXlsx = bytes.length >= 4 && bytes[0] == 0x50 && bytes[1] == 0x4B;
    List<List<String>> rows;
    try {
      rows = isZipXlsx ? _readXlsxRows(bytes) : _readCsvRows(utf8.decode(bytes, allowMalformed: true));
    } catch (e) {
      return ExcelImportResult(
        products: const [],
        errors: ['Unable to parse file: $e'],
        totalRowsRead: 0,
      );
    }

    if (rows.isEmpty) {
      return const ExcelImportResult(products: [], errors: ['No rows found in worksheet.'], totalRowsRead: 0);
    }

    final rawHeader = rows.first.map(_normalizeHeader).toList();
    final colIndex = <String, int>{};
    for (var i = 0; i < rawHeader.length; i++) {
      final h = rawHeader[i];
      if (h.isNotEmpty && !colIndex.containsKey(h)) colIndex[h] = i;
    }

    final hasName = colIndex.containsKey('name') || colIndex.containsKey('productname') || colIndex.containsKey('title');
    final hasPrice = colIndex.containsKey('price') || colIndex.containsKey('sellingprice');
    if (!hasName || !hasPrice) {
      return ExcelImportResult(
        products: const [],
        errors: const ["Missing required columns ('name' and 'price'). Check Sample Format."],
        totalRowsRead: rows.length - 1,
      );
    }

    final scopedProducts = existingProducts.where((p) =>
        workshopId.isNotEmpty ? p.workshopId == workshopId : !p.isWorkshopProduct);
    final existingByCode = {for (final p in scopedProducts) p.productCode.trim().toUpperCase(): p};
    final catByName = {for (final c in existingCategories) c.name.trim().toLowerCase(): c};
    final catById = {for (final c in existingCategories) c.id.trim().toLowerCase(): c};

    final parsed = <Product>[];
    final errors = <String>[];
    final nowMs = DateTime.now().millisecondsSinceEpoch;

    for (var rIdx = 0; rIdx < rows.length - 1; rIdx++) {
      final row = rows[rIdx + 1];
      final excelRowNum = rIdx + 2;
      if (row.every((c) => c.trim().isEmpty)) continue;

      String cell(List<String> keys) {
        for (final k in keys) {
          final i = colIndex[k];
          if (i != null && i < row.length) {
            final v = row[i].trim();
            if (v.isNotEmpty) return v;
          }
        }
        return '';
      }

      final name = cell(['name', 'productname', 'title']);
      final rawCode = cell(['productcode', 'sku', 'code']).toUpperCase();
      final priceStr = cell(['price', 'sellingprice']).replaceAll('₹', '').replaceAll(',', '').trim();
      final price = double.tryParse(priceStr);

      if (name.isEmpty) {
        errors.add('Row $excelRowNum: Product name is blank.');
        continue;
      }
      if (price == null || price <= 0) {
        errors.add('Row $excelRowNum ($name): Valid selling price > 0 is required.');
        continue;
      }

      final alphaPrefix = name.replaceAll(RegExp(r'[^A-Za-z0-9]'), '').toUpperCase();
      final prefix = alphaPrefix.length >= 4 ? alphaPrefix.substring(0, 4) : alphaPrefix.padRight(4, 'X');
      final productCode = rawCode.isNotEmpty ? rawCode : 'NAN-$prefix-$excelRowNum';

      final rawMrp = double.tryParse(cell(['mrp', 'listprice']).replaceAll('₹', '').replaceAll(',', '').trim());
      final mrp = (rawMrp != null && rawMrp > price) ? rawMrp : price;
      final gstCandidate = int.tryParse(cell(['gstrate', 'gst']));
      final gstRate = const [0, 5, 12, 18, 28].contains(gstCandidate) ? gstCandidate!.toDouble() : 18.0;
      final priceIncludesGst = _parseBool(cell(['priceincludesgst', 'inclusivegst']), true);
      final stockQty = (int.tryParse(cell(['stockqty', 'stock', 'qty', 'quantity'])) ?? 0).clamp(0, 1000000);
      final lowStock = (int.tryParse(cell(['lowstockthreshold', 'lowstock'])) ?? 5).clamp(0, 10000);
      final maxOrder = (int.tryParse(cell(['maxorderquantity', 'maxqty'])) ?? 10).clamp(1, 1000);
      final brand = cell(['brand', 'manufacturer']);
      final hsn = cell(['hsncode', 'hsn']).isNotEmpty ? cell(['hsncode', 'hsn']) : '8708';
      final shortDesc = cell(['shortdescription', 'summary']);
      final desc = cell(['description', 'details']).isNotEmpty ? cell(['description', 'details']) : shortDesc;
      final catInput = cell(['categoryname', 'category', 'categoryid']);
      final matchedCat = catByName[catInput.toLowerCase()] ?? catById[catInput.toLowerCase()];
      final categoryId = matchedCat?.id ?? (existingCategories.isNotEmpty ? existingCategories.first.id : '');
      final categoryName = matchedCat?.name ?? (catInput.isNotEmpty ? catInput : (existingCategories.isNotEmpty ? existingCategories.first.name : ''));

      final statusRaw = cell(['status']).toUpperCase();
      final status = ProductStatus.values.firstWhere(
        (s) => s.name.toUpperCase() == statusRaw,
        orElse: () => ProductStatus.active,
      );

      final existing = existingByCode[productCode];
      final slug = name.toLowerCase().replaceAll(RegExp(r'[^a-z0-9]+'), '-').replaceAll(RegExp(r'^-+|-+$'), '');

      parsed.add(
        Product(
          id: existing?.id ?? 'prod_${nowMs}_$rIdx',
          productCode: productCode,
          name: name,
          slug: existing?.slug.isNotEmpty == true ? existing!.slug : slug,
          brand: brand,
          categoryId: categoryId,
          categoryName: categoryName,
          shortDescription: shortDesc,
          description: desc,
          price: price,
          mrp: mrp,
          gstRate: gstRate,
          priceIncludesGst: priceIncludesGst,
          hsnCode: hsn,
          stockQty: stockQty,
          lowStockThreshold: lowStock,
          maxOrderQuantity: maxOrder,
          status: status,
          isFeatured: _parseBool(cell(['isfeatured', 'featured']), existing?.isFeatured ?? false),
          isDeal: _parseBool(cell(['isdeal', 'deal']), existing?.isDeal ?? false),
          isBestSeller: _parseBool(cell(['isbestseller', 'bestseller']), existing?.isBestSeller ?? false),
          isNewArrival: _parseBool(cell(['isnewarrival', 'newarrival']), existing?.isNewArrival ?? false),
          imageUrls: existing?.imageUrls ?? const [],
          thumbnailUrl: existing?.thumbnailUrl ?? '',
          specifications: existing?.specifications ?? const [],
          compatibleVehicles: existing?.compatibleVehicles ?? const [],
          warrantyText: existing?.warrantyText ?? '',
          returnPolicyText: existing?.returnPolicyText ?? '',
          deliveryEstimateText: existing?.deliveryEstimateText ?? '',
          ratingAvg: existing?.ratingAvg ?? 0.0,
          reviewCount: existing?.reviewCount ?? 0,
          createdAtMs: existing?.createdAtMs ?? (nowMs + rIdx),
          updatedAtMs: nowMs + rIdx,
          sellerType: sellerType,
          workshopId: workshopId,
          workshopName: workshopName,
        ),
      );
    }

    return ExcelImportResult(
      products: parsed,
      errors: errors,
      totalRowsRead: (rows.length - 1).clamp(0, 1000000),
    );
  }

  static String _formatNum(double value) =>
      value % 1.0 == 0.0 ? value.round().toString() : value.toStringAsFixed(2);

  static String _normalizeHeader(String raw) =>
      raw.trim().toLowerCase().replaceAll('_', '').replaceAll(' ', '').replaceAll('-', '');

  static bool _parseBool(String raw, bool defaultVal) {
    switch (raw.trim().toLowerCase()) {
      case 'true':
      case 'yes':
      case '1':
      case 'y':
        return true;
      case 'false':
      case 'no':
      case '0':
      case 'n':
        return false;
      default:
        return defaultVal;
    }
  }

  static List<List<String>> _readCsvRows(String text) {
    final rows = <List<String>>[];
    for (final rawLine in const LineSplitter().convert(text)) {
      if (rawLine.trim().isEmpty) continue;
      rows.add(_parseCsvLine(rawLine));
    }
    return rows;
  }

  static List<String> _parseCsvLine(String line) {
    final out = <String>[];
    final buf = StringBuffer();
    var inQuotes = false;
    for (var i = 0; i < line.length; i++) {
      final ch = line[i];
      if (ch == '"') {
        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
          buf.write('"');
          i++;
        } else {
          inQuotes = !inQuotes;
        }
      } else if (ch == ',' && !inQuotes) {
        out.add(buf.toString().trim());
        buf.clear();
      } else {
        buf.write(ch);
      }
    }
    out.add(buf.toString().trim());
    return out;
  }

  // OOXML (.xlsx) writer using raw DEFLATE ZIP archive

  static Uint8List _writeXlsxTable(List<List<String>> rows, {required String sheetName}) {
    final files = <String, Uint8List>{
      '[Content_Types].xml': Uint8List.fromList(utf8.encode(
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
        '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
        '<Default Extension="xml" ContentType="application/xml"/>'
        '<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>'
        '<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>'
        '<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>'
        '</Types>',
      )),
      '_rels/.rels': Uint8List.fromList(utf8.encode(
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>'
        '</Relationships>',
      )),
      'xl/workbook.xml': Uint8List.fromList(utf8.encode(
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">'
        '<sheets><sheet name="${_escapeXml(sheetName)}" sheetId="1" r:id="rId1"/></sheets>'
        '</workbook>',
      )),
      'xl/_rels/workbook.xml.rels': Uint8List.fromList(utf8.encode(
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>'
        '<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>'
        '</Relationships>',
      )),
      'xl/styles.xml': Uint8List.fromList(utf8.encode(
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
        '<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font>'
        '<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font></fonts>'
        '<fills count="3"><fill><patternFill patternType="none"/></fill>'
        '<fill><patternFill patternType="gray125"/></fill>'
        '<fill><patternFill patternType="solid"><fgColor rgb="FFD91E2A"/><bgColor indexed="64"/></patternFill></fill></fills>'
        '<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>'
        '<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>'
        '<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>'
        '<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/></cellXfs>'
        '</styleSheet>',
      )),
      'xl/worksheets/sheet1.xml': Uint8List.fromList(utf8.encode(_buildSheetXml(rows))),
    };

    return _buildZipArchive(files);
  }

  static String _buildSheetXml(List<List<String>> rows) {
    final sb = StringBuffer()
      ..write('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>')
      ..write('<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>');
    for (var rIdx = 0; rIdx < rows.length; rIdx++) {
      final rowNum = rIdx + 1;
      sb.write('<row r="$rowNum">');
      final cols = rows[rIdx];
      for (var cIdx = 0; cIdx < cols.length; cIdx++) {
        final raw = cols[cIdx];
        final ref = '${_colIndexToLetter(cIdx)}$rowNum';
        final style = rIdx == 0 ? ' s="1"' : '';
        final numeric = rIdx > 0 && raw.isNotEmpty && _isPlainNumber(raw) ? raw : null;
        if (numeric != null) {
          sb.write('<c r="$ref"$style><v>$numeric</v></c>');
        } else {
          sb.write('<c r="$ref"$style t="inlineStr"><is><t>${_escapeXml(raw)}</t></is></c>');
        }
      }
      sb.write('</row>');
    }
    sb.write('</sheetData></worksheet>');
    return sb.toString();
  }

  static bool _isPlainNumber(String s) {
    if (s.startsWith('0') && s.length > 1 && !s.startsWith('0.')) return false;
    return double.tryParse(s) != null;
  }

  static String _colIndexToLetter(int index) {
    var i = index;
    var out = '';
    while (i >= 0) {
      out = String.fromCharCode(65 + (i % 26)) + out;
      i = (i ~/ 26) - 1;
    }
    return out;
  }

  static int _letterToColIndex(String cellRef) {
    final match = RegExp(r'^[A-Za-z]+').firstMatch(cellRef);
    if (match == null) return 0;
    var res = 0;
    for (final code in match.group(0)!.toUpperCase().codeUnits) {
      res = res * 26 + (code - 64);
    }
    return (res - 1).clamp(0, 16384);
  }

  static String _escapeXml(String s) => s
      .replaceAll('&', '&amp;')
      .replaceAll('<', '&lt;')
      .replaceAll('>', '&gt;')
      .replaceAll('"', '&quot;')
      .replaceAll("'", '&apos;');

  static String _unescapeXml(String s) => s
      .replaceAll('&lt;', '<')
      .replaceAll('&gt;', '>')
      .replaceAll('&quot;', '"')
      .replaceAll('&apos;', "'")
      .replaceAll('&amp;', '&');

  // Minimal IEEE 802.3 CRC32 + ZIP encoder (STORE / DEFLATE raw)
  static int _crc32(Uint8List data) {
    var crc = 0xFFFFFFFF;
    for (final byte in data) {
      crc ^= byte;
      for (var i = 0; i < 8; i++) {
        crc = (crc & 1) != 0 ? ((crc >> 1) ^ 0xEDB88320) : (crc >> 1);
      }
    }
    return crc ^ 0xFFFFFFFF;
  }

  static Uint8List _buildZipArchive(Map<String, Uint8List> files) {
    final out = BytesBuilder(copy: false);
    final centralDir = BytesBuilder(copy: false);
    final rawDeflate = ZLibCodec(raw: true);
    var entryCount = 0;

    files.forEach((name, uncompressed) {
      final nameBytes = utf8.encode(name);
      final crc = _crc32(uncompressed);
      final compressed = Uint8List.fromList(rawDeflate.encode(uncompressed));
      final localOffset = out.length;

      final localHeader = ByteData(30);
      localHeader.setUint32(0, 0x04034B50, Endian.little);
      localHeader.setUint16(4, 20, Endian.little); // version needed
      localHeader.setUint16(6, 0x0800, Endian.little); // UTF-8
      localHeader.setUint16(8, 8, Endian.little); // DEFLATE
      localHeader.setUint16(10, 0, Endian.little);
      localHeader.setUint16(12, 0x5421, Endian.little);
      localHeader.setUint32(14, crc, Endian.little);
      localHeader.setUint32(18, compressed.length, Endian.little);
      localHeader.setUint32(22, uncompressed.length, Endian.little);
      localHeader.setUint16(26, nameBytes.length, Endian.little);
      localHeader.setUint16(28, 0, Endian.little);

      out.add(localHeader.buffer.asUint8List());
      out.add(nameBytes);
      out.add(compressed);

      final cd = ByteData(46);
      cd.setUint32(0, 0x02014B50, Endian.little);
      cd.setUint16(4, 20, Endian.little);
      cd.setUint16(6, 20, Endian.little);
      cd.setUint16(8, 0x0800, Endian.little);
      cd.setUint16(10, 8, Endian.little);
      cd.setUint16(12, 0, Endian.little);
      cd.setUint16(14, 0x5421, Endian.little);
      cd.setUint32(16, crc, Endian.little);
      cd.setUint32(20, compressed.length, Endian.little);
      cd.setUint32(24, uncompressed.length, Endian.little);
      cd.setUint16(28, nameBytes.length, Endian.little);
      cd.setUint16(30, 0, Endian.little);
      cd.setUint16(32, 0, Endian.little);
      cd.setUint16(34, 0, Endian.little);
      cd.setUint16(36, 0, Endian.little);
      cd.setUint32(38, 0, Endian.little);
      cd.setUint32(42, localOffset, Endian.little);

      centralDir.add(cd.buffer.asUint8List());
      centralDir.add(nameBytes);
      entryCount++;
    });

    final cdOffset = out.length;
    final cdBytes = centralDir.toBytes();
    out.add(cdBytes);

    final eocd = ByteData(22);
    eocd.setUint32(0, 0x06054B50, Endian.little);
    eocd.setUint16(4, 0, Endian.little);
    eocd.setUint16(6, 0, Endian.little);
    eocd.setUint16(8, entryCount, Endian.little);
    eocd.setUint16(10, entryCount, Endian.little);
    eocd.setUint32(12, cdBytes.length, Endian.little);
    eocd.setUint32(16, cdOffset, Endian.little);
    eocd.setUint16(20, 0, Endian.little);
    out.add(eocd.buffer.asUint8List());

    return out.toBytes();
  }

  static List<List<String>> _readXlsxRows(Uint8List zipBytes) {
    final entries = _parseZipEntries(zipBytes);
    final sharedRaw = entries['xl/sharedStrings.xml'];
    final sharedStrings = sharedRaw != null
        ? _parseSharedStrings(utf8.decode(sharedRaw, allowMalformed: true))
        : <String>[];
    final sheetBytes = entries['xl/worksheets/sheet1.xml'] ??
        entries.entries
            .where((e) => e.key.startsWith('xl/worksheets/sheet') && e.key.endsWith('.xml'))
            .map((e) => e.value)
            .firstOrNull;
    if (sheetBytes == null) return [];
    return _parseWorksheetXml(utf8.decode(sheetBytes, allowMalformed: true), sharedStrings);
  }

  static Map<String, Uint8List> _parseZipEntries(Uint8List bytes) {
    final map = <String, Uint8List>{};
    final bd = ByteData.sublistView(bytes);
    final rawInflate = ZLibCodec(raw: true);
    var pos = 0;
    while (pos + 30 <= bytes.length) {
      final sig = bd.getUint32(pos, Endian.little);
      if (sig != 0x04034B50) break;
      final method = bd.getUint16(pos + 8, Endian.little);
      final compSize = bd.getUint32(pos + 18, Endian.little);
      final nameLen = bd.getUint16(pos + 26, Endian.little);
      final extraLen = bd.getUint16(pos + 28, Endian.little);
      final nameStart = pos + 30;
      final dataStart = nameStart + nameLen + extraLen;
      final dataEnd = dataStart + compSize;
      if (dataEnd > bytes.length) break;
      final name = utf8.decode(bytes.sublist(nameStart, nameStart + nameLen), allowMalformed: true);
      final payload = bytes.sublist(dataStart, dataEnd);
      if (!name.endsWith('/')) {
        if (method == 0) {
          map[name] = payload;
        } else if (method == 8) {
          map[name] = Uint8List.fromList(rawInflate.decode(payload));
        }
      }
      pos = dataEnd;
    }
    return map;
  }

  static List<String> _parseSharedStrings(String xml) {
    final siRegex = RegExp(r'<si\b[^>]*>(.*?)</si>', dotAll: true);
    final tRegex = RegExp(r'<t\b[^>]*>(.*?)</t>', dotAll: true);
    return siRegex.allMatches(xml).map((m) {
      final inner = m.group(1) ?? '';
      return tRegex.allMatches(inner).map((t) => _unescapeXml(t.group(1) ?? '')).join();
    }).toList();
  }

  static List<List<String>> _parseWorksheetXml(String xml, List<String> sharedStrings) {
    final rows = <List<String>>[];
    final rowRegex = RegExp(r'<row\b[^>]*>(.*?)</row>', dotAll: true);
    final cellRegex = RegExp(r'<c\b([^>]*)>(.*?)</c>', dotAll: true);
    final refAttr = RegExp(r'r="([^"]+)"');
    final typeAttr = RegExp(r't="([^"]+)"');
    final valRegex = RegExp(r'<v>(.*?)</v>|<t\b[^>]*>(.*?)</t>', dotAll: true);

    for (final rowMatch in rowRegex.allMatches(xml)) {
      final rowBody = rowMatch.group(1) ?? '';
      final rowCells = <int, String>{};
      for (final cellMatch in cellRegex.allMatches(rowBody)) {
        final attrs = cellMatch.group(1) ?? '';
        final body = cellMatch.group(2) ?? '';
        final ref = refAttr.firstMatch(attrs)?.group(1) ?? '';
        final col = ref.isNotEmpty
            ? _letterToColIndex(ref)
            : (rowCells.isEmpty ? 0 : (rowCells.keys.reduce((a, b) => a > b ? a : b) + 1));
        final type = typeAttr.firstMatch(attrs)?.group(1) ?? '';
        final vMatch = valRegex.firstMatch(body);
        var val = _unescapeXml((vMatch?.group(1) ?? vMatch?.group(2) ?? '').trim());
        if (type == 's') {
          final idx = int.tryParse(val);
          if (idx != null && idx >= 0 && idx < sharedStrings.length) {
            val = sharedStrings[idx];
          }
        }
        rowCells[col] = val;
      }
      if (rowCells.isNotEmpty) {
        final maxCol = rowCells.keys.reduce((a, b) => a > b ? a : b);
        rows.add(List.generate(maxCol + 1, (i) => rowCells[i] ?? ''));
      }
    }
    return rows;
  }
}
