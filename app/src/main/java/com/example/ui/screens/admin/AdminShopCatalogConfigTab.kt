package com.example.ui.screens.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.BannerActionType
import com.example.data.model.ProductCategory
import com.example.data.model.ShopBanner
import com.example.data.model.ShopConfig
import com.example.ui.theme.ErrorRed
import com.example.ui.viewmodel.ShopViewModel

@Composable
fun AdminShopCatalogConfigTab(
  shopViewModel: ShopViewModel,
  modifier: Modifier = Modifier
) {
  val categories by shopViewModel.categories.collectAsState()
  val banners by shopViewModel.banners.collectAsState()
  val shopConfig by shopViewModel.shopConfig.collectAsState()

  var editingCategory by remember { mutableStateOf<ProductCategory?>(null) }
  var showCategoryDialog by remember { mutableStateOf(false) }

  var editingBanner by remember { mutableStateOf<ShopBanner?>(null) }
  var showBannerDialog by remember { mutableStateOf(false) }

  var statusMsg by remember { mutableStateOf<String?>(null) }

  // Config local draft state
  var freeThreshold by remember(shopConfig) { mutableStateOf(shopConfig.freeDeliveryThreshold.toString()) }
  var stdFee by remember(shopConfig) { mutableStateOf(shopConfig.standardDeliveryCharge.toString()) }
  var expFee by remember(shopConfig) { mutableStateOf(shopConfig.expressDeliveryCharge.toString()) }
  var stdEta by remember(shopConfig) { mutableStateOf(shopConfig.standardDeliveryEta) }
  var expEta by remember(shopConfig) { mutableStateOf(shopConfig.expressDeliveryEta) }
  var returnPolicy by remember(shopConfig) { mutableStateOf(shopConfig.defaultReturnPolicyText) }
  var warrantyText by remember(shopConfig) { mutableStateOf(shopConfig.defaultWarrantyText) }
  var sellerName by remember(shopConfig) { mutableStateOf(shopConfig.sellerLegalName) }
  var sellerGstin by remember(shopConfig) { mutableStateOf(shopConfig.sellerGstin) }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .imePadding(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    if (statusMsg != null) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
          shape = RoundedCornerShape(12.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(statusMsg!!, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            IconButton(onClick = { statusMsg = null }) { Icon(Icons.Default.Close, contentDescription = "Close") }
          }
        }
      }
    }

    // 1. Categories CRUD
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Product Categories (${categories.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Button(
          onClick = {
            editingCategory = null
            showCategoryDialog = true
          },
          modifier = Modifier.height(48.dp).testTag("admin_add_category_button")
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Add")
        }
      }
    }

    if (categories.isEmpty()) {
      item {
        Text("No categories created yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    } else {
      items(categories, key = { it.id }) { cat ->
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(cat.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Text("Icon: ${cat.iconName} • Order: ${cat.sortOrder} • ${if (cat.isActive) "Active" else "Hidden"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { editingCategory = cat; showCategoryDialog = true }) {
              Icon(Icons.Default.Edit, contentDescription = "Edit Category")
            }
            IconButton(
              onClick = {
                shopViewModel.deleteCategory(cat.id) { res ->
                  statusMsg = res.fold(onSuccess = { "Deleted category ${cat.name}" }, onFailure = { it.localizedMessage })
                }
              }
            ) {
              Icon(Icons.Default.Delete, contentDescription = "Delete Category", tint = ErrorRed)
            }
          }
        }
      }
    }

    // 2. Promotional Banners CRUD
    item {
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Promotional Banners (${banners.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Button(
          onClick = {
            editingBanner = null
            showBannerDialog = true
          },
          modifier = Modifier.height(48.dp).testTag("admin_add_banner_button")
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Add")
        }
      }
    }

    if (banners.isEmpty()) {
      item {
        Text("No banners published yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    } else {
      items(banners, key = { it.id }) { banner ->
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            if (banner.imageUrl.isNotBlank()) {
              AsyncImage(
                model = banner.imageUrl,
                contentDescription = banner.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(banner.title.ifBlank { "Untitled Banner" }, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Text("${banner.actionType.display} • ${if (banner.active) "Active" else "Inactive"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { editingBanner = banner; showBannerDialog = true }) {
              Icon(Icons.Default.Edit, contentDescription = "Edit Banner")
            }
            IconButton(
              onClick = {
                shopViewModel.deleteBanner(banner.id) { res ->
                  statusMsg = res.fold(onSuccess = { "Deleted banner" }, onFailure = { it.localizedMessage })
                }
              }
            ) {
              Icon(Icons.Default.Delete, contentDescription = "Delete Banner", tint = ErrorRed)
            }
          }
        }
      }
    }

    // 3. Storefront Delivery & Seller GST Configuration
    item {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Delivery, GST & Policy Config", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
          OutlinedTextField(value = freeThreshold, onValueChange = { freeThreshold = it }, label = { Text("Free Delivery Threshold ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = stdFee, onValueChange = { stdFee = it }, label = { Text("Standard Fee ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = expFee, onValueChange = { expFee = it }, label = { Text("Express Fee ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = stdEta, onValueChange = { stdEta = it }, label = { Text("Standard ETA") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = expEta, onValueChange = { expEta = it }, label = { Text("Express ETA") }, singleLine = true, modifier = Modifier.weight(1f))
          }
          OutlinedTextField(value = returnPolicy, onValueChange = { returnPolicy = it }, label = { Text("Default Return Policy") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = warrantyText, onValueChange = { warrantyText = it }, label = { Text("Default Warranty") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = sellerName, onValueChange = { sellerName = it }, label = { Text("Seller Legal Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = sellerGstin, onValueChange = { sellerGstin = it.uppercase() }, label = { Text("Seller GSTIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())

          Button(
            onClick = {
              val updated = ShopConfig(
                freeDeliveryThreshold = freeThreshold.toDoubleOrNull() ?: shopConfig.freeDeliveryThreshold,
                standardDeliveryCharge = stdFee.toDoubleOrNull() ?: shopConfig.standardDeliveryCharge,
                expressDeliveryCharge = expFee.toDoubleOrNull() ?: shopConfig.expressDeliveryCharge,
                standardDeliveryEta = stdEta.trim().ifBlank { shopConfig.standardDeliveryEta },
                expressDeliveryEta = expEta.trim().ifBlank { shopConfig.expressDeliveryEta },
                defaultReturnPolicyText = returnPolicy.trim(),
                defaultWarrantyText = warrantyText.trim(),
                sellerLegalName = sellerName.trim(),
                sellerGstin = sellerGstin.trim()
              )
              shopViewModel.saveShopConfig(updated) { res ->
                statusMsg = res.fold(
                  onSuccess = { "Storefront configuration updated." },
                  onFailure = { it.localizedMessage ?: "Failed to update config" }
                )
              }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_save_shop_config_button")
          ) {
            Text("Save Store Configuration", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }

  if (showCategoryDialog) {
    CategoryFormDialog(
      initial = editingCategory,
      onDismiss = { showCategoryDialog = false },
      onSave = { cat ->
        shopViewModel.saveCategory(cat) { res ->
          showCategoryDialog = false
          statusMsg = res.fold(onSuccess = { "Saved category ${cat.name}" }, onFailure = { it.localizedMessage })
        }
      }
    )
  }

  if (showBannerDialog) {
    BannerFormDialog(
      initial = editingBanner,
      shopViewModel = shopViewModel,
      onDismiss = { showBannerDialog = false },
      onSave = { banner ->
        shopViewModel.saveBanner(banner) { res ->
          showBannerDialog = false
          statusMsg = res.fold(onSuccess = { "Saved banner" }, onFailure = { it.localizedMessage })
        }
      }
    )
  }
}

@Composable
private fun CategoryFormDialog(
  initial: ProductCategory?,
  onDismiss: () -> Unit,
  onSave: (ProductCategory) -> Unit
) {
  var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
  var iconName by remember(initial) { mutableStateOf(initial?.iconName ?: "parts") }
  var sortOrder by remember(initial) { mutableStateOf((initial?.sortOrder ?: 0).toString()) }
  var isActive by remember(initial) { mutableStateOf(initial?.isActive ?: true) }
  var err by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Add Category" else "Edit Category", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text("Category Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Icon Keyword (oil, battery, tyre, brakes, filters, tools, care, lights, ac)", style = MaterialTheme.typography.labelSmall)
        OutlinedTextField(value = iconName, onValueChange = { iconName = it.lowercase() }, label = { Text("Icon Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = sortOrder, onValueChange = { sortOrder = it.filter { ch -> ch.isDigit() } }, label = { Text("Sort Order") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Active")
          Switch(checked = isActive, onCheckedChange = { isActive = it })
        }
        if (err != null) Text(err!!, color = ErrorRed, style = MaterialTheme.typography.bodySmall)
      }
    },
    confirmButton = {
      Button(onClick = {
        if (name.isBlank()) err = "Category name is required"
        else onSave(
          ProductCategory(
            id = initial?.id.orEmpty(),
            name = name.trim(),
            slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
            iconName = iconName.trim().ifBlank { "parts" },
            sortOrder = sortOrder.toIntOrNull() ?: 0,
            isActive = isActive
          )
        )
      }) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
  )
}

@Composable
private fun BannerFormDialog(
  initial: ShopBanner?,
  shopViewModel: ShopViewModel,
  onDismiss: () -> Unit,
  onSave: (ShopBanner) -> Unit
) {
  val context = LocalContext.current
  val provisionalBannerId = remember(initial?.id) { initial?.id?.takeIf { it.isNotBlank() } ?: "banner_${System.currentTimeMillis()}" }
  var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
  var subtitle by remember(initial) { mutableStateOf(initial?.subtitle.orEmpty()) }
  var imageUrl by remember(initial) { mutableStateOf(initial?.imageUrl.orEmpty()) }
  var actionType by remember(initial) { mutableStateOf(initial?.actionType ?: BannerActionType.NONE) }
  var actionTarget by remember(initial) { mutableStateOf(initial?.actionTarget.orEmpty()) }
  var active by remember(initial) { mutableStateOf(initial?.active ?: true) }
  var uploading by remember { mutableStateOf(false) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      uploading = true
      shopViewModel.uploadBannerImage(context, provisionalBannerId, uri, onProgress = {}) { res ->
        uploading = false
        res.onSuccess { url -> imageUrl = url }
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Add Banner" else "Edit Banner", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Headline Title*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("Subtitle") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(
          onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
          enabled = !uploading,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(if (uploading) "Uploading..." else if (imageUrl.isBlank()) "Upload Banner Image" else "Replace Banner Image")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          BannerActionType.entries.forEach { t ->
            FilterChip(selected = actionType == t, onClick = { actionType = t }, label = { Text(t.name) })
          }
        }
        if (actionType != BannerActionType.NONE) {
          OutlinedTextField(value = actionTarget, onValueChange = { actionTarget = it }, label = { Text("Target ID / Query") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Active")
          Switch(checked = active, onCheckedChange = { active = it })
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            ShopBanner(
              id = initial?.id ?: provisionalBannerId,
              title = title.trim(),
              subtitle = subtitle.trim(),
              imageUrl = imageUrl,
              actionType = actionType,
              actionTarget = actionTarget.trim(),
              active = active
            )
          )
        },
        enabled = !uploading && title.isNotBlank()
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
  )
}
