package com.example.ui.screens.admin

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.*
import com.example.ui.screens.shop.ShopProductCard
import com.example.ui.theme.ErrorRed
import com.example.ui.viewmodel.ShopViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminProductFormScreen(
  initialProduct: Product?,
  categories: List<ProductCategory>,
  shopViewModel: ShopViewModel,
  onClose: (savedMessage: String?) -> Unit,
  modifier: Modifier = Modifier,
  sellerWorkshopId: String? = null,
  sellerWorkshopName: String? = null
) {
  val context = LocalContext.current
  val allProducts by shopViewModel.products.collectAsState()

  val provisionalId = remember(initialProduct?.id) {
    initialProduct?.id?.takeIf { it.isNotBlank() } ?: "prod_${System.currentTimeMillis()}"
  }
  var productVersion by remember(initialProduct) { mutableLongStateOf(initialProduct?.version ?: 1L) }
  var name by remember(initialProduct) { mutableStateOf(initialProduct?.name.orEmpty()) }
  var productCode by remember(initialProduct) { mutableStateOf(initialProduct?.productCode.orEmpty()) }
  var slug by remember(initialProduct) { mutableStateOf(initialProduct?.slug.orEmpty()) }
  var brand by remember(initialProduct) { mutableStateOf(initialProduct?.brand.orEmpty()) }
  var categoryId by remember(initialProduct) { mutableStateOf(initialProduct?.categoryId.orEmpty()) }
  var status by remember(initialProduct) { mutableStateOf(initialProduct?.status ?: ProductStatus.ACTIVE) }

  var priceText by remember(initialProduct) { mutableStateOf(initialProduct?.price?.takeIf { it > 0 }?.toString().orEmpty()) }
  var mrpText by remember(initialProduct) { mutableStateOf(initialProduct?.mrp?.takeIf { it > 0 }?.toString().orEmpty()) }
  var gstRate by remember(initialProduct) { mutableDoubleStateOf(initialProduct?.gstRate ?: 18.0) }
  var priceIncludesGst by remember(initialProduct) { mutableStateOf(initialProduct?.priceIncludesGst ?: true) }
  var hsnCode by remember(initialProduct) { mutableStateOf(initialProduct?.hsnCode ?: "8708") }

  var stockText by remember(initialProduct) { mutableStateOf(initialProduct?.stockQty?.toString() ?: "0") }
  var lowThresholdText by remember(initialProduct) { mutableStateOf(initialProduct?.lowStockThreshold?.toString() ?: "5") }
  var maxOrderQtyText by remember(initialProduct) { mutableStateOf(initialProduct?.maxOrderQuantity?.toString() ?: "10") }

  var shortDesc by remember(initialProduct) { mutableStateOf(initialProduct?.shortDescription.orEmpty()) }
  var description by remember(initialProduct) { mutableStateOf(initialProduct?.description.orEmpty()) }
  var warrantyText by remember(initialProduct) { mutableStateOf(initialProduct?.warrantyText.orEmpty()) }
  var returnPolicyText by remember(initialProduct) { mutableStateOf(initialProduct?.returnPolicyText.orEmpty()) }
  var deliveryEstimateText by remember(initialProduct) { mutableStateOf(initialProduct?.deliveryEstimateText.orEmpty()) }

  var imageUrls by remember(initialProduct) { mutableStateOf(initialProduct?.imageUrls.orEmpty()) }
  var thumbnailUrl by remember(initialProduct) { mutableStateOf(initialProduct?.thumbnailUrl.orEmpty()) }
  var specifications by remember(initialProduct) { mutableStateOf(initialProduct?.specifications.orEmpty()) }
  var compatibleVehicles by remember(initialProduct) { mutableStateOf(initialProduct?.compatibleVehicles.orEmpty()) }

  var isFeatured by remember(initialProduct) { mutableStateOf(initialProduct?.isFeatured ?: false) }
  var isDeal by remember(initialProduct) { mutableStateOf(initialProduct?.isDeal ?: false) }
  var isBestSeller by remember(initialProduct) { mutableStateOf(initialProduct?.isBestSeller ?: false) }
  var isNewArrival by remember(initialProduct) { mutableStateOf(initialProduct?.isNewArrival ?: false) }

  var isUploading by remember { mutableStateOf(false) }
  var uploadProgress by remember { mutableFloatStateOf(0f) }
  var isSaving by remember { mutableStateOf(false) }
  var formError by remember { mutableStateOf<String?>(null) }
  var showPreviewModal by remember { mutableStateOf(false) }
  var showPublishConfirm by remember { mutableStateOf(false) }
  var showDiscardConfirm by remember { mutableStateOf(false) }
  var conflictErrorMsg by remember { mutableStateOf<String?>(null) }
  var categoryDropdownExpanded by remember { mutableStateOf(false) }

  val hasUnsavedChanges = remember(
    name, productCode, brand, priceText, mrpText, stockText, description, imageUrls, specifications, compatibleVehicles
  ) {
    name != (initialProduct?.name.orEmpty()) ||
      productCode != (initialProduct?.productCode.orEmpty()) ||
      brand != (initialProduct?.brand.orEmpty()) ||
      priceText != (initialProduct?.price?.takeIf { it > 0 }?.toString().orEmpty()) ||
      imageUrls != (initialProduct?.imageUrls.orEmpty())
  }

  val handleClose: () -> Unit = {
    if (hasUnsavedChanges) showDiscardConfirm = true else onClose(null)
  }
  BackHandler { handleClose() }

  val imagePickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null && imageUrls.size < 8) {
      isUploading = true
      uploadProgress = 0.05f
      shopViewModel.uploadProductImage(
        context = context,
        productId = provisionalId,
        uri = uri,
        isMain = imageUrls.isEmpty(),
        onProgress = { p -> uploadProgress = p },
        onResult = { res ->
          isUploading = false
          res.fold(
            onSuccess = { (mainUrl, thumb) ->
              imageUrls = imageUrls + mainUrl
              if (thumbnailUrl.isBlank() && !thumb.isNullOrBlank()) {
                thumbnailUrl = thumb
              }
            },
            onFailure = { err ->
              formError = err.localizedMessage ?: "Image upload failed"
            }
          )
        }
      )
    }
  }

  fun buildCandidateProduct(overrideStatus: ProductStatus = status): Product? {
    val price = priceText.toDoubleOrNull()
    val mrp = mrpText.toDoubleOrNull() ?: price
    val stock = stockText.toIntOrNull()
    val lowThresh = lowThresholdText.toIntOrNull() ?: 5
    val maxQty = maxOrderQtyText.toIntOrNull() ?: 10
    val selectedCat = categories.firstOrNull { it.id == categoryId }

    when {
      name.isBlank() -> { formError = "Product name is required"; return null }
      productCode.isBlank() -> { formError = "SKU / Product code is required"; return null }
      price == null || price <= 0.0 -> { formError = "Selling price must be greater than 0"; return null }
      mrp == null || mrp < price -> { formError = "MRP must be greater than or equal to selling price"; return null }
      stock == null || stock < 0 -> { formError = "Stock quantity cannot be negative"; return null }
    }
    formError = null
    val finalSlug = slug.ifBlank {
      name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }
    val resolvedSellerType = when {
      !sellerWorkshopId.isNullOrBlank() -> "WORKSHOP"
      else -> initialProduct?.sellerType?.ifBlank { "ADMIN" } ?: "ADMIN"
    }
    val resolvedWorkshopId = when {
      !sellerWorkshopId.isNullOrBlank() -> sellerWorkshopId
      else -> initialProduct?.workshopId.orEmpty()
    }
    val resolvedWorkshopName = when {
      !sellerWorkshopId.isNullOrBlank() -> sellerWorkshopName.orEmpty()
      else -> initialProduct?.workshopName.orEmpty()
    }
    return Product(
      id = initialProduct?.id ?: provisionalId,
      productCode = productCode.trim().uppercase(),
      name = name.trim(),
      slug = finalSlug,
      brand = brand.trim(),
      categoryId = categoryId,
      categoryName = selectedCat?.name.orEmpty(),
      shortDescription = shortDesc.trim(),
      description = description.trim(),
      price = price!!,
      mrp = mrp!!,
      gstRate = gstRate,
      priceIncludesGst = priceIncludesGst,
      hsnCode = hsnCode.trim().ifBlank { "8708" },
      stockQty = stock!!,
      lowStockThreshold = lowThresh.coerceAtLeast(0),
      maxOrderQuantity = maxQty.coerceAtLeast(1),
      status = overrideStatus,
      isFeatured = isFeatured,
      isDeal = isDeal,
      isBestSeller = isBestSeller,
      isNewArrival = isNewArrival,
      imageUrls = imageUrls,
      thumbnailUrl = thumbnailUrl.ifBlank { imageUrls.firstOrNull().orEmpty() },
      specifications = specifications.filter { it.key.isNotBlank() && it.value.isNotBlank() },
      compatibleVehicles = compatibleVehicles.filter { it.make.isNotBlank() || it.model.isNotBlank() },
      warrantyText = warrantyText.trim(),
      returnPolicyText = returnPolicyText.trim(),
      deliveryEstimateText = deliveryEstimateText.trim(),
      version = productVersion,
      sellerType = resolvedSellerType,
      workshopId = resolvedWorkshopId,
      workshopName = resolvedWorkshopName
    )
  }

  fun submitProduct(overrideStatus: ProductStatus) {
    val candidate = buildCandidateProduct(overrideStatus) ?: return
    isSaving = true
    shopViewModel.saveAdminProduct(candidate) { res ->
      isSaving = false
      res.fold(
        onSuccess = { (id, ver) ->
          onClose("Saved ${candidate.productCode} (v$ver)")
        },
        onFailure = { err ->
          val msg = err.localizedMessage ?: "Failed to save product"
          if (msg.contains("changed by another user", ignoreCase = true) ||
            msg.contains("ABORTED", ignoreCase = true)
          ) {
            conflictErrorMsg = "This product was changed by another user. Reload to see the changes."
          } else {
            formError = msg
          }
        }
      )
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
          modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = handleClose, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
          Text(
            if (initialProduct == null) "Add Product" else "Edit Product (${initialProduct.productCode})",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.weight(1f)
          )
          TextButton(onClick = { showPreviewModal = true }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Preview")
          }
        }
      }
    },
    bottomBar = {
      Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
        Row(
          modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedButton(
            onClick = { submitProduct(ProductStatus.DRAFT) },
            enabled = !isSaving && !isUploading,
            modifier = Modifier.weight(1f).height(50.dp).testTag("admin_form_save_draft")
          ) {
            Text("Save Draft", fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = {
              if (status == ProductStatus.ACTIVE) showPublishConfirm = true
              else submitProduct(status)
            },
            enabled = !isSaving && !isUploading,
            modifier = Modifier.weight(1f).height(50.dp).testTag("admin_form_save_publish")
          ) {
            Text(if (status == ProductStatus.ACTIVE) "Publish" else "Save", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .consumeWindowInsets(innerPadding)
        .imePadding()
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      if (formError != null) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)),
            border = BorderStroke(1.dp, ErrorRed),
            shape = RoundedCornerShape(12.dp)
          ) {
            Text(formError!!, color = ErrorRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
          }
        }
      }

      // Section 1: Basic Info
      item {
        val sellerLabel = when {
          !sellerWorkshopId.isNullOrBlank() -> "Workshop Store: ${sellerWorkshopName ?: "Partner Store"}"
          initialProduct?.isWorkshopProduct == true -> "Workshop Store: ${initialProduct.workshopName}"
          else -> "NandhiApp Direct (Official Admin Store)"
        }
        FormSectionCard("Basic Info") {
          Surface(
            color = if (!sellerWorkshopId.isNullOrBlank() || initialProduct?.isWorkshopProduct == true) {
              androidx.compose.ui.graphics.Color(0xFFFEF3C7)
            } else {
              MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            },
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Icon(
                imageVector = if (!sellerWorkshopId.isNullOrBlank() || initialProduct?.isWorkshopProduct == true) Icons.Default.Storefront else Icons.Default.Verified,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (!sellerWorkshopId.isNullOrBlank() || initialProduct?.isWorkshopProduct == true) androidx.compose.ui.graphics.Color(0xFFB45309) else MaterialTheme.colorScheme.primary
              )
              Text(
                text = "Seller: $sellerLabel",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (!sellerWorkshopId.isNullOrBlank() || initialProduct?.isWorkshopProduct == true) androidx.compose.ui.graphics.Color(0xFFB45309) else MaterialTheme.colorScheme.primary
              )
            }
          }
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("admin_prod_name"))
          OutlinedTextField(value = productCode, onValueChange = { productCode = it.uppercase() }, label = { Text("Product Code / SKU*") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("admin_prod_sku"))
          OutlinedTextField(value = slug, onValueChange = { slug = it.lowercase() }, label = { Text("URL Slug (auto if blank)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand") }, singleLine = true, modifier = Modifier.fillMaxWidth())

          ExposedDropdownMenuBox(
            expanded = categoryDropdownExpanded,
            onExpandedChange = { categoryDropdownExpanded = it }
          ) {
            val selectedName = categories.firstOrNull { it.id == categoryId }?.name ?: "Select Category"
            OutlinedTextField(
              value = selectedName,
              onValueChange = {},
              readOnly = true,
              label = { Text("Category") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded) },
              modifier = Modifier.fillMaxWidth().menuAnchor()
            )
            ExposedDropdownMenu(
              expanded = categoryDropdownExpanded,
              onDismissRequest = { categoryDropdownExpanded = false }
            ) {
              categories.forEach { cat ->
                DropdownMenuItem(
                  text = { Text(cat.name) },
                  onClick = {
                    categoryId = cat.id
                    categoryDropdownExpanded = false
                  }
                )
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(ProductStatus.DRAFT, ProductStatus.ACTIVE, ProductStatus.INACTIVE).forEach { st ->
              FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.display) })
            }
          }
        }
      }

      // Section 2: Pricing & GST
      item {
        FormSectionCard("Pricing & GST") {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = priceText,
              onValueChange = { priceText = it },
              label = { Text("Selling Price ₹*") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("admin_prod_price")
            )
            OutlinedTextField(
              value = mrpText,
              onValueChange = { mrpText = it },
              label = { Text("MRP ₹*") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("admin_prod_mrp")
            )
          }
          Text("GST Rate", style = MaterialTheme.typography.labelMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.0, 5.0, 12.0, 18.0, 28.0).forEach { rate ->
              FilterChip(selected = gstRate == rate, onClick = { gstRate = rate }, label = { Text("${rate.toInt()}%") })
            }
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Price includes GST", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = priceIncludesGst, onCheckedChange = { priceIncludesGst = it })
          }
          OutlinedTextField(value = hsnCode, onValueChange = { hsnCode = it }, label = { Text("HSN Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
      }

      // Section 3: Stock & Order Limits
      item {
        FormSectionCard("Inventory & Order Limits") {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = stockText,
              onValueChange = { stockText = it.filter { ch -> ch.isDigit() } },
              label = { Text("Stock Qty*") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("admin_prod_stock")
            )
            OutlinedTextField(
              value = lowThresholdText,
              onValueChange = { lowThresholdText = it.filter { ch -> ch.isDigit() } },
              label = { Text("Low Stock At") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = maxOrderQtyText,
              onValueChange = { maxOrderQtyText = it.filter { ch -> ch.isDigit() } },
              label = { Text("Max / Order") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
        }
      }

      // Section 4: Images (up to 8 via Photo Picker)
      item {
        FormSectionCard("Product Images (${imageUrls.size}/8)") {
          OutlinedButton(
            onClick = {
              imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            enabled = imageUrls.size < 8 && !isUploading,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_pick_image_button")
          ) {
            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isUploading) "Uploading ${(uploadProgress * 100).toInt()}%..." else "Pick & Upload Image")
          }
          if (isUploading) {
            LinearProgressIndicator(progress = { uploadProgress }, modifier = Modifier.fillMaxWidth())
          }
          if (imageUrls.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              itemsIndexed(imageUrls) { idx, url ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  AsyncImage(
                    model = url,
                    contentDescription = "Image ${idx + 1}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(92.dp).clip(RoundedCornerShape(10.dp))
                  )
                  Row {
                    if (idx > 0) {
                      IconButton(
                        onClick = {
                          val list = imageUrls.toMutableList()
                          val moved = list.removeAt(idx)
                          list.add(0, moved)
                          imageUrls = list
                        }
                      ) { Icon(Icons.Default.Star, contentDescription = "Set Main") }
                    }
                    IconButton(
                      onClick = { imageUrls = imageUrls.filterIndexed { i, _ -> i != idx } }
                    ) { Icon(Icons.Default.Delete, contentDescription = "Remove Image", tint = ErrorRed) }
                  }
                }
              }
            }
          }
        }
      }

      // Section 5: Descriptions & Policies
      item {
        FormSectionCard("Descriptions & Policies") {
          OutlinedTextField(value = shortDesc, onValueChange = { shortDesc = it }, label = { Text("Short Summary") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Full Description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = warrantyText, onValueChange = { warrantyText = it }, label = { Text("Warranty Info (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = returnPolicyText, onValueChange = { returnPolicyText = it }, label = { Text("Return Policy (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = deliveryEstimateText, onValueChange = { deliveryEstimateText = it }, label = { Text("Delivery Estimate (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
      }

      // Section 6: Specifications Key-Value Editor
      item {
        FormSectionCard("Specifications (${specifications.size})") {
          specifications.forEachIndexed { idx, spec ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(
                value = spec.key,
                onValueChange = { newK ->
                  specifications = specifications.toMutableList().apply { this[idx] = spec.copy(key = newK) }
                },
                label = { Text("Key") },
                singleLine = true,
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = spec.value,
                onValueChange = { newV ->
                  specifications = specifications.toMutableList().apply { this[idx] = spec.copy(value = newV) }
                },
                label = { Text("Value") },
                singleLine = true,
                modifier = Modifier.weight(1f)
              )
              IconButton(onClick = { specifications = specifications.filterIndexed { i, _ -> i != idx } }) {
                Icon(Icons.Default.Delete, contentDescription = "Remove spec", tint = ErrorRed)
              }
            }
          }
          OutlinedButton(
            onClick = { specifications = specifications + ProductSpecification("", "") },
            modifier = Modifier.height(48.dp)
          ) {
            Text("+ Add Specification")
          }
        }
      }

      // Section 7: Compatible Vehicles
      item {
        FormSectionCard("Compatible Vehicles (${compatibleVehicles.size})") {
          compatibleVehicles.forEachIndexed { idx, v ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(
                value = v.make,
                onValueChange = { newM ->
                  compatibleVehicles = compatibleVehicles.toMutableList().apply { this[idx] = v.copy(make = newM) }
                },
                label = { Text("Make") },
                singleLine = true,
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = v.model,
                onValueChange = { newMod ->
                  compatibleVehicles = compatibleVehicles.toMutableList().apply { this[idx] = v.copy(model = newMod) }
                },
                label = { Text("Model") },
                singleLine = true,
                modifier = Modifier.weight(1f)
              )
              IconButton(onClick = { compatibleVehicles = compatibleVehicles.filterIndexed { i, _ -> i != idx } }) {
                Icon(Icons.Default.Delete, contentDescription = "Remove vehicle", tint = ErrorRed)
              }
            }
          }
          OutlinedButton(
            onClick = { compatibleVehicles = compatibleVehicles + CompatibleVehicle(make = "", model = "", fuelType = "Petrol") },
            modifier = Modifier.height(48.dp)
          ) {
            Text("+ Add Compatible Vehicle")
          }
        }
      }

      // Section 8: Storefront Visibility Flags
      item {
        FormSectionCard("Storefront Flags") {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Show in Deals")
            Switch(checked = isDeal, onCheckedChange = { isDeal = it })
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Show in New Arrivals")
            Switch(checked = isNewArrival, onCheckedChange = { isNewArrival = it })
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Show in Best Sellers")
            Switch(checked = isBestSeller, onCheckedChange = { isBestSeller = it })
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Featured")
            Switch(checked = isFeatured, onCheckedChange = { isFeatured = it })
          }
        }
      }
    }
  }

  if (showPreviewModal) {
    val preview = buildCandidateProduct() ?: Product(
      id = provisionalId,
      name = name.ifBlank { "Preview Product" },
      brand = brand,
      price = priceText.toDoubleOrNull() ?: 0.0,
      mrp = mrpText.toDoubleOrNull() ?: 0.0,
      stockQty = stockText.toIntOrNull() ?: 0,
      imageUrls = imageUrls,
      thumbnailUrl = thumbnailUrl
    )
    AlertDialog(
      onDismissRequest = { showPreviewModal = false },
      title = { Text("Customer Card Preview", fontWeight = FontWeight.Bold) },
      text = {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          ShopProductCard(
            product = preview,
            isWishlisted = false,
            onClick = {},
            modifier = Modifier.width(200.dp)
          )
        }
      },
      confirmButton = { TextButton(onClick = { showPreviewModal = false }) { Text("Close") } }
    )
  }

  if (showPublishConfirm) {
    AlertDialog(
      onDismissRequest = { showPublishConfirm = false },
      title = { Text("Publish to Storefront?", fontWeight = FontWeight.Bold) },
      text = { Text("This product will become immediately visible and purchasable by customers.") },
      confirmButton = {
        Button(onClick = {
          showPublishConfirm = false
          submitProduct(ProductStatus.ACTIVE)
        }) { Text("Confirm Publish") }
      },
      dismissButton = {
        TextButton(onClick = { showPublishConfirm = false }) { Text("Cancel") }
      }
    )
  }

  if (showDiscardConfirm) {
    AlertDialog(
      onDismissRequest = { showDiscardConfirm = false },
      title = { Text("Discard Unsaved Changes?", fontWeight = FontWeight.Bold) },
      text = { Text("You have unsaved changes in this product form.") },
      confirmButton = {
        Button(
          onClick = { showDiscardConfirm = false; onClose(null) },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
        ) { Text("Discard") }
      },
      dismissButton = {
        TextButton(onClick = { showDiscardConfirm = false }) { Text("Keep Editing") }
      }
    )
  }

  if (conflictErrorMsg != null) {
    AlertDialog(
      onDismissRequest = { conflictErrorMsg = null },
      title = { Text("Version Conflict", fontWeight = FontWeight.Bold) },
      text = { Text(conflictErrorMsg!!) },
      confirmButton = {
        Button(
          onClick = {
            conflictErrorMsg = null
            val latest = allProducts.firstOrNull { it.id == provisionalId }
            if (latest != null) {
              productVersion = latest.version
              name = latest.name
              productCode = latest.productCode
              priceText = latest.price.toString()
              mrpText = latest.mrp.toString()
              stockText = latest.stockQty.toString()
              description = latest.description
              status = latest.status
            }
          }
        ) { Text("Reload Latest") }
      },
      dismissButton = {
        TextButton(onClick = { conflictErrorMsg = null }) { Text("Cancel") }
      }
    )
  }
}

@Composable
private fun FormSectionCard(
  title: String,
  content: @Composable ColumnScope.() -> Unit
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
      content()
    }
  }
}
