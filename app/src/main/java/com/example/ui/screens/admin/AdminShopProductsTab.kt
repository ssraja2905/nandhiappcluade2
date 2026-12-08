package com.example.ui.screens.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.Product
import com.example.data.model.ProductStatus
import com.example.data.model.formatInr
import com.example.ui.screens.shop.ShopEmptyProductsState
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ShopViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminShopProductsTab(
  shopViewModel: ShopViewModel,
  modifier: Modifier = Modifier,
  externalBannerMessage: String? = null,
  onClearExternalBanner: () -> Unit = {},
  onOpenProductForm: ((Product?) -> Unit)? = null,
  sellerWorkshopId: String? = null,
  sellerWorkshopName: String? = null
) {
  val allProducts by shopViewModel.products.collectAsState()
  val products = remember(allProducts, sellerWorkshopId) {
    if (sellerWorkshopId.isNullOrBlank()) allProducts
    else allProducts.filter { it.workshopId == sellerWorkshopId }
  }
  val categories by shopViewModel.categories.collectAsState()
  val pendingSyncIds by shopViewModel.pendingSyncProductIds.collectAsState()
  val stockMovements by shopViewModel.stockMovements.collectAsState()
  val listState = rememberLazyListState()

  var searchQuery by remember { mutableStateOf("") }
  var selectedCategoryId by remember { mutableStateOf<String?>(null) }
  var selectedStatus by remember { mutableStateOf<ProductStatus?>(null) }
  var selectedSellerFilter by remember { mutableStateOf("ALL") } // ALL, ADMIN, WORKSHOP
  var lowStockOnly by remember { mutableStateOf(false) }
  var sortMode by remember { mutableStateOf("UPDATED") } // UPDATED, PRICE_ASC, STOCK_ASC, NAME
  var pageLimit by remember { mutableIntStateOf(20) }

  var formProduct by remember { mutableStateOf<Product?>(null) }
  var showForm by remember { mutableStateOf(false) }
  var viewingProduct by remember { mutableStateOf<Product?>(null) }
  var adjustingStockProduct by remember { mutableStateOf<Product?>(null) }
  var deletingProduct by remember { mutableStateOf<Product?>(null) }
  var localBannerMessage by remember { mutableStateOf<String?>(null) }
  var showSampleFormatDialog by remember { mutableStateOf(false) }
  var isImportingExcel by remember { mutableStateOf(false) }
  val activeBannerMessage = externalBannerMessage ?: localBannerMessage
  val context = LocalContext.current

  val importExcelLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri: Uri? ->
    if (uri != null) {
      isImportingExcel = true
      val parseResult = com.example.util.ProductExcelHelper.parseProductsFromUri(
        context = context,
        uri = uri,
        existingCategories = categories,
        existingProducts = allProducts,
        sellerType = if (sellerWorkshopId.isNullOrBlank()) "ADMIN" else "WORKSHOP",
        workshopId = sellerWorkshopId.orEmpty(),
        workshopName = sellerWorkshopName.orEmpty()
      )
      if (parseResult.products.isEmpty()) {
        isImportingExcel = false
        localBannerMessage = parseResult.errors.firstOrNull()
          ?: "No valid products found in Excel/CSV file. Check Sample Format."
      } else {
        shopViewModel.importProductsBatch(parseResult.products) { res ->
          isImportingExcel = false
          res.fold(
            onSuccess = { (okCount, failCount) ->
              val warnSuffix = if (parseResult.errors.isNotEmpty()) {
                " (${parseResult.errors.size} skipped)"
              } else ""
              val failSuffix = if (failCount > 0) " ($failCount failed)" else ""
              localBannerMessage = "Imported $okCount product(s)$failSuffix$warnSuffix."
            },
            onFailure = { err ->
              localBannerMessage = err.localizedMessage ?: "Excel import failed."
            }
          )
        }
      }
    }
  }

  val exportExcelLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    )
  ) { uri: Uri? ->
    if (uri != null) {
      try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          com.example.util.ProductExcelHelper.writeProductsXlsx(
            outputStream = out,
            products = products,
            categories = categories
          )
        }
        localBannerMessage = "Exported ${products.size} product(s) to Excel (.xlsx)."
      } catch (e: Exception) {
        localBannerMessage = "Export failed: ${e.localizedMessage ?: "I/O error"}"
      }
    }
  }

  val downloadSampleLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    )
  ) { uri: Uri? ->
    if (uri != null) {
      try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          com.example.util.ProductExcelHelper.writeSampleTemplateXlsx(out)
        }
        localBannerMessage = "Sample product Excel template downloaded."
      } catch (e: Exception) {
        localBannerMessage = "Sample download failed: ${e.localizedMessage ?: "I/O error"}"
      }
    }
  }

  LaunchedEffect(activeBannerMessage, products.firstOrNull()?.id) {
    if (activeBannerMessage != null) {
      listState.animateScrollToItem(0)
    }
  }

  if (showForm) {
    AdminProductFormScreen(
      initialProduct = formProduct,
      categories = categories,
      shopViewModel = shopViewModel,
      sellerWorkshopId = sellerWorkshopId,
      sellerWorkshopName = sellerWorkshopName,
      onClose = { savedMsg ->
        showForm = false
        formProduct = null
        if (!savedMsg.isNullOrBlank()) localBannerMessage = savedMsg
      },
      modifier = modifier
    )
    return
  }

  val filteredProducts = remember(products, searchQuery, selectedCategoryId, selectedStatus, selectedSellerFilter, lowStockOnly, sortMode) {
    val q = searchQuery.trim()
    val matched = products.filter { p ->
      val qOk = q.isBlank() ||
        p.name.contains(q, ignoreCase = true) ||
        p.productCode.contains(q, ignoreCase = true) ||
        p.brand.contains(q, ignoreCase = true) ||
        p.workshopName.contains(q, ignoreCase = true)
      val catOk = selectedCategoryId == null || p.categoryId == selectedCategoryId
      val statusOk = selectedStatus == null || p.status == selectedStatus
      val sellerOk = when (selectedSellerFilter) {
        "ADMIN" -> !p.isWorkshopProduct
        "WORKSHOP" -> p.isWorkshopProduct
        else -> true
      }
      val stockOk = !lowStockOnly || p.stockQty <= p.lowStockThreshold
      qOk && catOk && statusOk && sellerOk && stockOk
    }
    when (sortMode) {
      "PRICE_ASC" -> matched.sortedBy { it.price }
      "STOCK_ASC" -> matched.sortedBy { it.stockQty }
      "NAME" -> matched.sortedBy { it.name.lowercase() }
      else -> matched.sortedByDescending { it.updatedAtMs }
    }
  }
  val paged = remember(filteredProducts, pageLimit) { filteredProducts.take(pageLimit) }

  LazyColumn(
    state = listState,
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .imePadding(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    if (pendingSyncIds.isNotEmpty()) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)),
          border = BorderStroke(1.dp, WarningAmber),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_pending_sync_banner")
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${pendingSyncIds.size} product change(s) pending sync", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
              Text("Offline edits will automatically sync once connected.", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { shopViewModel.flushPendingSyncs() }, modifier = Modifier.heightIn(min = 48.dp)) {
              Text("Sync Now", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    if (activeBannerMessage != null) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(activeBannerMessage, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            IconButton(
              onClick = {
                localBannerMessage = null
                onClearExternalBanner()
              }
            ) {
              Icon(Icons.Default.Close, contentDescription = "Dismiss")
            }
          }
        }
      }
    }

    // Header & Add Product CTA
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            if (sellerWorkshopId.isNullOrBlank()) "Shop Inventory (${products.size})" else "My Store Products (${products.size})",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
          )
          Text(
            "Active: ${products.count { it.status == ProductStatus.ACTIVE }} • Low stock: ${products.count { it.isLowStock || !it.isInStock }}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Button(
          onClick = {
            if (onOpenProductForm != null) {
              onOpenProductForm(null)
            } else {
              formProduct = null
              showForm = true
            }
          },
          modifier = Modifier.height(48.dp).testTag("admin_add_product_button")
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Add Product", fontWeight = FontWeight.Bold)
        }
      }
    }

    // Bulk Excel Import / Export & Viewable Sample Template Toolbar
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("admin_excel_toolbar")
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text("Excel Bulk Upload & Export (.xlsx / .csv)", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
          }
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = {
                importExcelLauncher.launch(
                  arrayOf(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-excel",
                    "text/csv",
                    "text/comma-separated-values",
                    "*/*"
                  )
                )
              },
              enabled = !isImportingExcel,
              modifier = Modifier.height(42.dp).testTag("admin_import_excel_button")
            ) {
              if (isImportingExcel) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text("Import Excel", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
              onClick = {
                exportExcelLauncher.launch("nandhi_shop_products_${System.currentTimeMillis()}.xlsx")
              },
              modifier = Modifier.height(42.dp).testTag("admin_export_excel_button")
            ) {
              Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Export (${products.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            TextButton(
              onClick = { showSampleFormatDialog = true },
              modifier = Modifier.height(42.dp).testTag("admin_sample_format_button")
            ) {
              Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Sample Format", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    // Search & Filter Controls
    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it; pageLimit = 20 },
          placeholder = { Text("Search name, brand, or SKU") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotBlank()) {
              IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Clear, contentDescription = "Clear") }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_shop_search_input")
        )

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          FilterChip(
            selected = selectedStatus == null && !lowStockOnly,
            onClick = { selectedStatus = null; lowStockOnly = false },
            label = { Text("All") }
          )
          ProductStatus.entries.forEach { st ->
            FilterChip(
              selected = selectedStatus == st,
              onClick = { selectedStatus = if (selectedStatus == st) null else st },
              label = { Text(st.display) }
            )
          }
          FilterChip(
            selected = lowStockOnly,
            onClick = { lowStockOnly = !lowStockOnly },
            label = { Text("Low Stock") }
          )
        }

        if (sellerWorkshopId.isNullOrBlank()) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            listOf("ALL" to "All Sellers", "ADMIN" to "NandhiApp Direct", "WORKSHOP" to "Workshop Stores").forEach { (key, label) ->
              FilterChip(
                selected = selectedSellerFilter == key,
                onClick = { selectedSellerFilter = key },
                label = { Text(label) }
              )
            }
          }
        }

        if (categories.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            FilterChip(
              selected = selectedCategoryId == null,
              onClick = { selectedCategoryId = null },
              label = { Text("All Categories") }
            )
            categories.forEach { cat ->
              FilterChip(
                selected = selectedCategoryId == cat.id,
                onClick = { selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id },
                label = { Text(cat.name) }
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Sort:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          listOf("UPDATED" to "Latest", "PRICE_ASC" to "Price ↑", "STOCK_ASC" to "Stock ↑", "NAME" to "A–Z").forEach { (key, label) ->
            FilterChip(selected = sortMode == key, onClick = { sortMode = key }, label = { Text(label) })
          }
        }
      }
    }

    if (paged.isEmpty()) {
      item {
        ShopEmptyProductsState(
          subtitle = "Tap Add Product to create your first automotive spare part, oil, or accessory.",
          onResetFilters = if (searchQuery.isNotBlank() || selectedStatus != null || selectedCategoryId != null || lowStockOnly) {
            {
              searchQuery = ""
              selectedStatus = null
              selectedCategoryId = null
              lowStockOnly = false
            }
          } else null
        )
      }
    } else {
      items(paged, key = { it.id }) { product ->
        AdminProductRowCard(
          product = product,
          isPendingSync = product.isPendingSync || product.id in pendingSyncIds,
          onView = { viewingProduct = product },
          onEdit = {
            if (onOpenProductForm != null) {
              onOpenProductForm(product)
            } else {
              formProduct = product
              showForm = true
            }
          },
          onAdjustStock = { adjustingStockProduct = product },
          onDelete = { deletingProduct = product },
          onPublish = if (product.status != ProductStatus.ACTIVE) {
            {
              shopViewModel.saveAdminProduct(product.copy(status = ProductStatus.ACTIVE)) { res ->
                localBannerMessage = res.fold(
                  onSuccess = { "${product.name} is now LIVE in Customer Shop." },
                  onFailure = { it.localizedMessage ?: "Failed to publish product." }
                )
              }
            }
          } else null
        )
      }
      if (paged.size < filteredProducts.size) {
        item {
          OutlinedButton(
            onClick = { pageLimit += 20 },
            modifier = Modifier.fillMaxWidth().height(48.dp)
          ) {
            Text("Load more (${filteredProducts.size - paged.size} remaining)")
          }
        }
      }
    }
  }

  viewingProduct?.let { prod ->
    val movements = remember(stockMovements, prod.id) {
      stockMovements.filter { it.productId == prod.id }.take(25)
    }
    AdminViewProductDialog(
      product = prod,
      movements = movements,
      onDismiss = { viewingProduct = null },
      onEdit = {
        viewingProduct = null
        if (onOpenProductForm != null) {
          onOpenProductForm(prod)
        } else {
          formProduct = prod
          showForm = true
        }
      }
    )
  }

  adjustingStockProduct?.let { prod ->
    AdminQuickStockDialog(
      product = prod,
      onDismiss = { adjustingStockProduct = null },
      onConfirm = { newQty, reason ->
        shopViewModel.updateAdminProductStock(prod.id, newQty, reason) { res ->
          adjustingStockProduct = null
          localBannerMessage = res.fold(
            onSuccess = { "Updated stock for ${prod.productCode} to $newQty." },
            onFailure = { it.localizedMessage ?: "Failed to update stock." }
          )
        }
      }
    )
  }

  deletingProduct?.let { prod ->
    AdminDeleteProductDialog(
      product = prod,
      onDismiss = { deletingProduct = null },
      onDeactivate = {
        shopViewModel.deleteAdminProduct(prod.id, permanent = false) { res ->
          deletingProduct = null
          localBannerMessage = res.fold(
            onSuccess = { "Product ${prod.productCode} deactivated." },
            onFailure = { it.localizedMessage ?: "Unable to deactivate product." }
          )
        }
      },
      onPermanentDelete = { confirmCode ->
        shopViewModel.deleteAdminProduct(prod.id, permanent = true, confirmCode = confirmCode) { res ->
          deletingProduct = null
          localBannerMessage = res.fold(
            onSuccess = { "Product ${prod.productCode} permanently deleted." },
            onFailure = { it.localizedMessage ?: "Unable to permanently delete product." }
          )
        }
      }
    )
  }

  if (showSampleFormatDialog) {
    AlertDialog(
      onDismissRequest = { showSampleFormatDialog = false },
      title = { Text("Excel Import Sample Format (.xlsx)", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Required columns: productCode (SKU) and name. Matching SKUs update existing products instead of duplicating.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text("Columns (${com.example.util.ProductExcelHelper.COLUMNS.size}):", fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text(
                com.example.util.ProductExcelHelper.COLUMNS.joinToString(", ") { it.header },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
          Text("Sample Row Preview:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState())
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                com.example.util.ProductExcelHelper.COLUMNS.take(9).forEach { col ->
                  Text(col.header, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(108.dp))
                }
              }
              HorizontalDivider()
              com.example.util.ProductExcelHelper.SAMPLE_ROWS.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  row.take(9).forEach { cell ->
                    Text(cell, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(108.dp))
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            downloadSampleLauncher.launch("nandhi_product_sample_template.xlsx")
            showSampleFormatDialog = false
          },
          modifier = Modifier.testTag("download_sample_excel_button")
        ) {
          Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Download Sample (.xlsx)")
        }
      },
      dismissButton = {
        TextButton(onClick = { showSampleFormatDialog = false }) { Text("Close") }
      }
    )
  }
}

@Composable
private fun AdminProductRowCard(
  product: Product,
  isPendingSync: Boolean,
  onView: () -> Unit,
  onEdit: () -> Unit,
  onAdjustStock: () -> Unit,
  onDelete: () -> Unit,
  onPublish: (() -> Unit)? = null
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag("admin_product_card_${product.id}")
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
          modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center
        ) {
          val img = product.thumbnailUrl.ifBlank { product.primaryImageUrl }
          if (img.isNotBlank()) {
            AsyncImage(model = img, contentDescription = product.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
          } else {
            Icon(Icons.Default.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              product.name,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            Surface(
              color = when (product.status) {
                ProductStatus.ACTIVE -> SuccessGreen.copy(alpha = 0.16f)
                ProductStatus.DRAFT -> WarningAmber.copy(alpha = 0.18f)
                else -> ErrorRed.copy(alpha = 0.14f)
              },
              shape = RoundedCornerShape(6.dp)
            ) {
              Text(
                product.status.display,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = when (product.status) {
                  ProductStatus.ACTIVE -> SuccessGreen
                  ProductStatus.DRAFT -> WarningAmber
                  else -> ErrorRed
                },
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }
          Text(
            "SKU: ${product.productCode} • ${product.brand} • v${product.version}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatInr(product.price), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold))
            Text(
              "Stock: ${product.stockQty}",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = if (!product.isInStock) ErrorRed else if (product.isLowStock) WarningAmber else SuccessGreen
            )
            Surface(
              color = if (product.isWorkshopProduct) androidx.compose.ui.graphics.Color(0xFFFEF3C7) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
              shape = RoundedCornerShape(6.dp)
            ) {
              Text(
                text = if (product.isWorkshopProduct) product.workshopName else "NandhiApp Direct",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                color = if (product.isWorkshopProduct) androidx.compose.ui.graphics.Color(0xFFB45309) else MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
            if (isPendingSync) {
              Surface(
                color = WarningAmber.copy(alpha = 0.22f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("pending_sync_badge_${product.id}")
              ) {
                Text(
                  "Pending sync",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = WarningAmber,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        TextButton(onClick = onView, modifier = Modifier.heightIn(min = 48.dp)) { Text("View") }
        TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit") }
        if (onPublish != null) {
          TextButton(onClick = onPublish, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Publish", color = SuccessGreen, fontWeight = FontWeight.Bold)
          }
        } else {
          TextButton(onClick = onAdjustStock, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stock") }
        }
        TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete", color = ErrorRed) }
      }
    }
  }
}

@Composable
private fun AdminViewProductDialog(
  product: Product,
  movements: List<com.example.data.model.ShopStockMovement>,
  onDismiss: () -> Unit,
  onEdit: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(product.name, fontWeight = FontWeight.Bold) },
    text = {
      LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          Text("SKU: ${product.productCode} • Status: ${product.status.display} • Version: v${product.version}", style = MaterialTheme.typography.bodySmall)
          Text("Selling: ${formatInr(product.price)} • MRP: ${formatInr(product.mrp)} • ${product.gstNote}", style = MaterialTheme.typography.bodySmall)
          Text("Stock: ${product.stockQty} (Low threshold: ${product.lowStockThreshold})", style = MaterialTheme.typography.bodySmall)
          if (product.updatedBy.isNotBlank()) {
            val dt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(product.updatedAtMs))
            Text("Updated: $dt by ${product.updatedBy}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
          Text("Stock Movement History", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        }
        if (movements.isEmpty()) {
          item { Text("No stock movements recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
          items(movements, key = { it.id }) { mv ->
            val sign = if (mv.delta >= 0) "+${mv.delta}" else "${mv.delta}"
            Text(
              "${mv.type}: $sign (${mv.previousStock} → ${mv.newStock}) • ${mv.reason}",
              style = MaterialTheme.typography.bodySmall
            )
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onEdit) { Text("Edit Product") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    }
  )
}

@Composable
private fun AdminQuickStockDialog(
  product: Product,
  onDismiss: () -> Unit,
  onConfirm: (Int, String) -> Unit
) {
  var qtyText by remember(product) { mutableStateOf(product.stockQty.toString()) }
  var reason by remember { mutableStateOf("Manual stock adjustment") }
  var err by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Update Stock (${product.productCode})", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = qtyText,
          onValueChange = { qtyText = it.filter { ch -> ch.isDigit() }; err = null },
          label = { Text("New Stock Quantity") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text("Reason") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        if (err != null) Text(err!!, color = ErrorRed, style = MaterialTheme.typography.bodySmall)
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val parsed = qtyText.toIntOrNull()
          if (parsed == null || parsed < 0) err = "Enter a valid non-negative integer"
          else onConfirm(parsed, reason.ifBlank { "Manual stock adjustment" })
        }
      ) { Text("Update") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}

@Composable
private fun AdminDeleteProductDialog(
  product: Product,
  onDismiss: () -> Unit,
  onDeactivate: () -> Unit,
  onPermanentDelete: (String) -> Unit
) {
  var showPermanent by remember { mutableStateOf(false) }
  var confirmSku by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Remove ${product.name}?", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Recommended: Deactivate hides the product from customers while keeping order & invoice history intact.")
        OutlinedButton(
          onClick = { showPermanent = !showPermanent },
          colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed)
        ) {
          Text(if (showPermanent) "Hide Permanent Delete" else "Permanent Delete Option")
        }
        if (showPermanent) {
          Text(
            "Permanent delete is blocked if orders reference this product. Type SKU '${product.productCode}' to confirm.",
            style = MaterialTheme.typography.bodySmall,
            color = ErrorRed
          )
          OutlinedTextField(
            value = confirmSku,
            onValueChange = { confirmSku = it.uppercase() },
            label = { Text("Type ${product.productCode}") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    },
    confirmButton = {
      if (showPermanent) {
        Button(
          onClick = { onPermanentDelete(confirmSku.trim()) },
          enabled = confirmSku.trim().equals(product.productCode, ignoreCase = true),
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
        ) { Text("Permanent Delete") }
      } else {
        Button(onClick = onDeactivate) { Text("Deactivate") }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}
