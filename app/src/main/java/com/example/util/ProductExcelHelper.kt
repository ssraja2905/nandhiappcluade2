package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.ProductStatus
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ExcelColumnSpec(
  val header: String,
  val required: Boolean,
  val formatHint: String,
  val sampleValue: String
)

data class ExcelImportResult(
  val products: List<Product>,
  val errors: List<String>,
  val totalRowsRead: Int
)

// Handles .xlsx and CSV import/export for the admin product catalog.
object ProductExcelHelper {

  val COLUMNS: List<ExcelColumnSpec> = listOf(
    ExcelColumnSpec("productCode", true, "Unique SKU (e.g. NAN-OIL-001)", "NAN-OIL-001"),
    ExcelColumnSpec("name", true, "Product display title", "Castrol EDGE 5W-30 Fully Synthetic (4L)"),
    ExcelColumnSpec("brand", false, "Manufacturer / brand", "Castrol"),
    ExcelColumnSpec("categoryName", false, "Category name or ID", "Engine Oil"),
    ExcelColumnSpec("price", true, "Selling price in INR", "2499"),
    ExcelColumnSpec("mrp", false, "Maximum retail price (>= price)", "3100"),
    ExcelColumnSpec("gstRate", false, "0, 5, 12, 18, or 28", "18"),
    ExcelColumnSpec("priceIncludesGst", false, "TRUE or FALSE", "TRUE"),
    ExcelColumnSpec("hsnCode", false, "GST HSN code", "27101980"),
    ExcelColumnSpec("stockQty", true, "Available inventory units", "25"),
    ExcelColumnSpec("lowStockThreshold", false, "Low-stock alert threshold", "5"),
    ExcelColumnSpec("maxOrderQuantity", false, "Max units per order", "10"),
    ExcelColumnSpec("status", false, "ACTIVE, DRAFT, or INACTIVE", "ACTIVE"),
    ExcelColumnSpec("shortDescription", false, "Short card summary", "High-performance Titanium FST engine oil"),
    ExcelColumnSpec("description", false, "Detailed product specs", "Recommended for turbocharged petrol & diesel engines."),
    ExcelColumnSpec("isFeatured", false, "TRUE or FALSE", "TRUE"),
    ExcelColumnSpec("isDeal", false, "TRUE or FALSE", "TRUE"),
    ExcelColumnSpec("isBestSeller", false, "TRUE or FALSE", "FALSE"),
    ExcelColumnSpec("isNewArrival", false, "TRUE or FALSE", "FALSE")
  )

  val SAMPLE_ROWS: List<List<String>> = listOf(
    listOf(
      "NAN-OIL-001",
      "Castrol EDGE 5W-30 Fully Synthetic (4L)",
      "Castrol",
      "Engine Oil",
      "2499",
      "3100",
      "18",
      "TRUE",
      "27101980",
      "25",
      "5",
      "10",
      "ACTIVE",
      "High-performance Titanium FST engine oil",
      "Recommended for modern petrol and diesel passenger vehicles.",
      "TRUE",
      "TRUE",
      "TRUE",
      "FALSE"
    ),
    listOf(
      "NAN-BRK-002",
      "Bosch Front Ceramic Brake Pad Set",
      "Bosch",
      "Spares & Filters",
      "1650",
      "2150",
      "28",
      "TRUE",
      "87083000",
      "14",
      "4",
      "6",
      "ACTIVE",
      "Low-dust quiet ceramic OEM front brake pads",
      "Precision chamfered ceramic friction material for city and highway braking.",
      "FALSE",
      "TRUE",
      "FALSE",
      "TRUE"
    )
  )

  fun writeSampleTemplateXlsx(outputStream: OutputStream) {
    val headerRow = COLUMNS.map { it.header }
    writeXlsxTable(outputStream, listOf(headerRow) + SAMPLE_ROWS, sheetName = "ProductTemplate")
  }

  fun writeProductsXlsx(
    outputStream: OutputStream,
    products: List<Product>,
    categories: List<ProductCategory>
  ) {
    val headerRow = COLUMNS.map { it.header }
    val catById = categories.associateBy { it.id }
    val rows = products.map { p ->
      val catName = p.categoryName.ifBlank { catById[p.categoryId]?.name.orEmpty() }
      listOf(
        p.productCode,
        p.name,
        p.brand,
        catName,
        formatNum(p.price),
        formatNum(p.mrp),
        p.gstRate.toString(),
        if (p.priceIncludesGst) "TRUE" else "FALSE",
        p.hsnCode,
        p.stockQty.toString(),
        p.lowStockThreshold.toString(),
        p.maxOrderQuantity.toString(),
        p.status.name,
        p.shortDescription,
        p.description,
        if (p.isFeatured) "TRUE" else "FALSE",
        if (p.isDeal) "TRUE" else "FALSE",
        if (p.isBestSeller) "TRUE" else "FALSE",
        if (p.isNewArrival) "TRUE" else "FALSE"
      )
    }
    val dataRows = if (rows.isEmpty()) SAMPLE_ROWS else rows
    writeXlsxTable(outputStream, listOf(headerRow) + dataRows, sheetName = "NandhiProducts")
  }

  private fun formatNum(value: Double): String {
    return if (value % 1.0 == 0.0) value.toLong().toString() else String.format(java.util.Locale.US, "%.2f", value)
  }

  fun parseProductsFromUri(
    context: Context,
    uri: Uri,
    existingCategories: List<ProductCategory>,
    existingProducts: List<Product>,
    sellerType: String = "ADMIN",
    workshopId: String = "",
    workshopName: String = ""
  ): ExcelImportResult {
    val input = context.contentResolver.openInputStream(uri)
      ?: return ExcelImportResult(emptyList(), listOf("Could not open the selected file."), 0)
    return input.use {
      parseProductsFromStream(
        inputStream = it,
        existingCategories = existingCategories,
        existingProducts = existingProducts,
        sellerType = sellerType,
        workshopId = workshopId,
        workshopName = workshopName
      )
    }
  }

  fun parseProductsFromStream(
    inputStream: InputStream,
    existingCategories: List<ProductCategory>,
    existingProducts: List<Product>,
    sellerType: String = "ADMIN",
    workshopId: String = "",
    workshopName: String = ""
  ): ExcelImportResult {
    val bytes = inputStream.readBytes()
    if (bytes.isEmpty()) {
      return ExcelImportResult(emptyList(), listOf("Selected file is empty."), 0)
    }
    val isZipXlsx = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
    val rows: List<List<String>> = try {
      if (isZipXlsx) readXlsxRows(ByteArrayInputStream(bytes))
      else readCsvRows(ByteArrayInputStream(bytes))
    } catch (e: Exception) {
      return ExcelImportResult(
        emptyList(),
        listOf("Unable to parse file: ${e.localizedMessage ?: "Invalid Excel/CSV format"}"),
        0
      )
    }

    if (rows.isEmpty()) {
      return ExcelImportResult(emptyList(), listOf("No rows found in worksheet."), 0)
    }

    val rawHeader = rows.first().map { normalizeHeader(it) }
    val colIndex = mutableMapOf<String, Int>()
    rawHeader.forEachIndexed { idx, h ->
      if (h.isNotBlank() && !colIndex.containsKey(h)) colIndex[h] = idx
    }

    val hasNameOrTitle = colIndex.containsKey("name") || colIndex.containsKey("productname") || colIndex.containsKey("title")
    val hasPrice = colIndex.containsKey("price") || colIndex.containsKey("sellingprice")
    if (!hasNameOrTitle || !hasPrice) {
      return ExcelImportResult(
        emptyList(),
        listOf("Missing required columns ('name' and 'price'). Check Sample Format for exact headers."),
        rows.size - 1
      )
    }

    val scopedExisting = if (workshopId.isNotBlank()) {
      existingProducts.filter { it.workshopId == workshopId }
    } else {
      existingProducts.filter { it.workshopId.isBlank() && !it.sellerType.equals("WORKSHOP", ignoreCase = true) }
    }
    val existingByCode = scopedExisting.associateBy { it.productCode.trim().uppercase() }
    val catByName = existingCategories.associateBy { it.name.trim().lowercase() }
    val catById = existingCategories.associateBy { it.id.trim().lowercase() }

    val parsed = mutableListOf<Product>()
    val errors = mutableListOf<String>()
    val nowMs = System.currentTimeMillis()

    rows.drop(1).forEachIndexed { rIdx, row ->
      val excelRowNum = rIdx + 2
      if (row.all { it.isBlank() }) return@forEachIndexed

      fun cell(vararg keys: String): String {
        for (k in keys) {
          val i = colIndex[k] ?: continue
          if (i < row.size) {
            val v = row[i].trim()
            if (v.isNotBlank()) return v
          }
        }
        return ""
      }

      val name = cell("name", "productname", "title")
      val rawCode = cell("productcode", "sku", "code").uppercase()
      val priceStr = cell("price", "sellingprice").replace("₹", "").replace(",", "")
      val price = priceStr.toDoubleOrNull()

      if (name.isBlank()) {
        errors.add("Row $excelRowNum: Product name is blank.")
        return@forEachIndexed
      }
      if (price == null || price <= 0.0) {
        errors.add("Row $excelRowNum ($name): Valid selling price > 0 is required.")
        return@forEachIndexed
      }

      val productCode = rawCode.ifBlank {
        "NAN-${name.filter { it.isLetterOrDigit() }.take(4).uppercase().padEnd(4, 'X')}-${excelRowNum}"
      }

      val rawMrp = cell("mrp", "listprice").replace("₹", "").replace(",", "").toDoubleOrNull()
      val mrp = (rawMrp ?: price).coerceAtLeast(price)
      val gstRate = cell("gstrate", "gst").toIntOrNull()?.takeIf { it in listOf(0, 5, 12, 18, 28) } ?: 18
      val priceIncludesGst = parseBool(cell("priceincludesgst", "inclusivegst"), defaultVal = true)
      val stockQty = cell("stockqty", "stock", "qty", "quantity").toIntOrNull()?.coerceAtLeast(0) ?: 0
      val lowStock = cell("lowstockthreshold", "lowstock").toIntOrNull()?.coerceAtLeast(0) ?: 5
      val maxOrder = cell("maxorderquantity", "maxqty").toIntOrNull()?.coerceAtLeast(1) ?: 10
      val brand = cell("brand", "manufacturer")
      val hsn = cell("hsncode", "hsn").ifBlank { "8708" }
      val shortDesc = cell("shortdescription", "summary")
      val desc = cell("description", "details").ifBlank { shortDesc }
      val catInput = cell("categoryname", "category", "categoryid")
      val matchedCat = catByName[catInput.lowercase()] ?: catById[catInput.lowercase()]
      val categoryId = matchedCat?.id ?: existingCategories.firstOrNull()?.id ?: ""
      val categoryName = matchedCat?.name ?: catInput.ifBlank { existingCategories.firstOrNull()?.name.orEmpty() }

      val statusRaw = cell("status").uppercase()
      val status = ProductStatus.entries.firstOrNull { it.name == statusRaw } ?: ProductStatus.ACTIVE

      val existing = existingByCode[productCode]
      val product = Product(
        id = existing?.id ?: "",
        productCode = productCode,
        name = name,
        slug = existing?.slug?.ifBlank { name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') }
          ?: name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
        brand = brand,
        categoryId = categoryId,
        categoryName = categoryName,
        shortDescription = shortDesc,
        description = desc,
        price = price,
        mrp = mrp,
        gstRate = gstRate.toDouble(),
        priceIncludesGst = priceIncludesGst,
        hsnCode = hsn,
        stockQty = stockQty,
        lowStockThreshold = lowStock,
        maxOrderQuantity = maxOrder,
        status = status,
        isFeatured = parseBool(cell("isfeatured", "featured"), existing?.isFeatured ?: false),
        isDeal = parseBool(cell("isdeal", "deal"), existing?.isDeal ?: false),
        isBestSeller = parseBool(cell("isbestseller", "bestseller"), existing?.isBestSeller ?: false),
        isNewArrival = parseBool(cell("isnewarrival", "newarrival"), existing?.isNewArrival ?: false),
        imageUrls = existing?.imageUrls ?: emptyList(),
        thumbnailUrl = existing?.thumbnailUrl.orEmpty(),
        specifications = existing?.specifications ?: emptyList(),
        compatibleVehicles = existing?.compatibleVehicles ?: emptyList(),
        warrantyText = existing?.warrantyText.orEmpty(),
        returnPolicyText = existing?.returnPolicyText.orEmpty(),
        deliveryEstimateText = existing?.deliveryEstimateText.orEmpty(),
        ratingAvg = existing?.ratingAvg ?: 0.0,
        reviewCount = existing?.reviewCount ?: 0,
        version = existing?.version ?: 1L,
        createdAtMs = existing?.createdAtMs ?: (nowMs + rIdx),
        updatedAtMs = nowMs + rIdx,
        sellerType = if (workshopId.isNotBlank()) "WORKSHOP" else sellerType,
        workshopId = workshopId,
        workshopName = workshopName
      )
      parsed.add(product)
    }

    return ExcelImportResult(
      products = parsed,
      errors = errors,
      totalRowsRead = (rows.size - 1).coerceAtLeast(0)
    )
  }

  private fun normalizeHeader(raw: String): String =
    raw.trim().lowercase().replace("_", "").replace(" ", "").replace("-", "")

  private fun parseBool(raw: String, defaultVal: Boolean): Boolean {
    return when (raw.trim().lowercase()) {
      "true", "yes", "1", "y" -> true
      "false", "no", "0", "n" -> false
      else -> defaultVal
    }
  }

  // OOXML (.xlsx) writer

  private fun writeXlsxTable(
    outputStream: OutputStream,
    rows: List<List<String>>,
    sheetName: String
  ) {
    val zip = ZipOutputStream(outputStream)
    zip.use { zos ->
      fun putEntry(path: String, xmlContent: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(xmlContent.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
      }

      putEntry(
        "[Content_Types].xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
      )

      putEntry(
        "_rels/.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
      )

      putEntry(
        "xl/workbook.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${escapeXml(sheetName)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
      )

      putEntry(
        "xl/_rels/workbook.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
      )

      putEntry(
        "xl/styles.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD91E2A"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""
      )

      val sb = StringBuilder()
      sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
      rows.forEachIndexed { rowIdx, cols ->
        val rowNum = rowIdx + 1
        sb.append("<row r=\"").append(rowNum).append("\">")
        cols.forEachIndexed { colIdx, rawVal ->
          val cellRef = colIndexToLetter(colIdx) + rowNum
          val styleAttr = if (rowIdx == 0) " s=\"1\"" else ""
          val numeric = if (rowIdx > 0 && rawVal.isNotBlank() && isPlainNumber(rawVal)) rawVal else null
          if (numeric != null) {
            sb.append("<c r=\"").append(cellRef).append("\"").append(styleAttr).append(">")
            sb.append("<v>").append(numeric).append("</v></c>")
          } else {
            sb.append("<c r=\"").append(cellRef).append("\"").append(styleAttr).append(" t=\"inlineStr\">")
            sb.append("<is><t>").append(escapeXml(rawVal)).append("</t></is></c>")
          }
        }
        sb.append("</row>")
      }
      sb.append("</sheetData></worksheet>")
      putEntry("xl/worksheets/sheet1.xml", sb.toString())
    }
  }

  private fun isPlainNumber(s: String): Boolean {
    if (s.startsWith("0") && s.length > 1 && !s.startsWith("0.")) return false
    return s.toDoubleOrNull() != null
  }

  private fun colIndexToLetter(index: Int): String {
    var i = index
    val sb = StringBuilder()
    while (i >= 0) {
      sb.insert(0, ('A' + (i % 26)))
      i = (i / 26) - 1
    }
    return sb.toString()
  }

  private fun letterToColIndex(cellRef: String): Int {
    val letters = cellRef.takeWhile { it.isLetter() }.uppercase()
    var result = 0
    for (ch in letters) {
      result = result * 26 + (ch - 'A' + 1)
    }
    return (result - 1).coerceAtLeast(0)
  }

  private fun escapeXml(input: String): String =
    input.replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")

  // OOXML (.xlsx) and CSV reader

  private fun readXlsxRows(inputStream: InputStream): List<List<String>> {
    val entries = mutableMapOf<String, ByteArray>()
    ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val out = ByteArrayOutputStream()
          val buf = ByteArray(4096)
          var len = zis.read(buf)
          while (len > 0) {
            out.write(buf, 0, len)
            len = zis.read(buf)
          }
          entries[entry.name] = out.toByteArray()
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
    val sheetBytes = entries["xl/worksheets/sheet1.xml"]
      ?: entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }?.value
      ?: return emptyList()

    return parseWorksheetXml(sheetBytes, sharedStrings)
  }

  private fun parseSharedStrings(bytes: ByteArray): List<String> {
    val list = mutableListOf<String>()
    val parser = Xml.newPullParser()
    parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
    var event = parser.eventType
    var insideSi = false
    val sb = StringBuilder()
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          if (parser.name == "si") {
            insideSi = true
            sb.clear()
          } else if (insideSi && parser.name == "t") {
            sb.append(parser.nextText())
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.name == "si") {
            list.add(sb.toString())
            insideSi = false
          }
        }
      }
      event = parser.next()
    }
    return list
  }

  private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    val parser = Xml.newPullParser()
    parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

    var currentRow = mutableMapOf<Int, String>()
    var inRow = false
    var currentCellCol = -1
    var currentCellType = ""
    var cellValue = StringBuilder()
    var captureText = false

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (parser.name) {
            "row" -> {
              inRow = true
              currentRow = mutableMapOf()
            }
            "c" -> {
              val ref = parser.getAttributeValue(null, "r") ?: ""
              currentCellCol = if (ref.isNotBlank()) letterToColIndex(ref) else (currentRow.keys.maxOrNull() ?: -1) + 1
              currentCellType = parser.getAttributeValue(null, "t") ?: ""
              cellValue.clear()
            }
            "v", "t" -> {
              if (inRow && currentCellCol >= 0) {
                captureText = true
              }
            }
          }
        }
        XmlPullParser.TEXT -> {
          if (captureText) {
            cellValue.append(parser.text ?: "")
          }
        }
        XmlPullParser.END_TAG -> {
          when (parser.name) {
            "v", "t" -> captureText = false
            "c" -> {
              if (inRow && currentCellCol >= 0) {
                val raw = cellValue.toString().trim()
                val resolved = if (currentCellType == "s") {
                  val idx = raw.toIntOrNull()
                  if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else raw
                } else {
                  raw
                }
                currentRow[currentCellCol] = resolved
              }
              currentCellCol = -1
              currentCellType = ""
            }
            "row" -> {
              if (currentRow.isNotEmpty()) {
                val maxCol = currentRow.keys.maxOrNull() ?: 0
                val denseRow = MutableList(maxCol + 1) { i -> currentRow[i] ?: "" }
                rows.add(denseRow)
              }
              inRow = false
            }
          }
        }
      }
      event = parser.next()
    }
    return rows
  }

  private fun readCsvRows(inputStream: InputStream): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
      var line = reader.readLine()
      while (line != null) {
        if (line.isNotBlank()) {
          rows.add(parseCsvLine(line))
        }
        line = reader.readLine()
      }
    }
    return rows
  }

  private fun parseCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val ch = line[i]
      if (ch == '"') {
        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
          cur.append('"')
          i++
        } else {
          inQuotes = !inQuotes
        }
      } else if (ch == ',' && !inQuotes) {
        result.add(cur.toString().trim())
        cur.clear()
      } else {
        cur.append(ch)
      }
      i++
    }
    result.add(cur.toString().trim())
    return result
  }
}
