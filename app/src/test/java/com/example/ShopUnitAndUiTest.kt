package com.example

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.*
import com.example.data.repository.ShopRepository
import com.example.ui.components.NandhiTopBar
import com.example.ui.screens.admin.AdminShopProductsTab
import com.example.ui.screens.shop.ShopEmptyProductsState
import com.example.ui.screens.splash.NandhiStartupSplashScreen
import com.example.ui.viewmodel.CartViewModel
import com.example.ui.viewmodel.ShopViewModel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShopUnitAndUiTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun topBarRemovesAiIconAndHidesCartBadgeWhenZero() {
    composeRule.setContent {
      MaterialTheme {
        NandhiTopBar(
          currentLocation = "Coimbatore",
          currentRole = UserRole.CUSTOMER,
          onLocationClick = {},
          onRoleClick = {},
          cartItemCount = 0,
          onCartClick = {}
        )
      }
    }

    composeRule.onNodeWithTag("top_bar_ai_diagnostics_button").assertDoesNotExist()
    composeRule.onNodeWithTag("top_bar_cart_button")
      .assertExists()
      .assertIsDisplayed()
      .assertContentDescriptionEquals("Cart, 0 items")
    composeRule.onNodeWithTag("top_bar_cart_badge").assertDoesNotExist()
  }

  @Test
  fun topBarShowsCartBadgeCountAndAccessibilityLabelWhenNonEmpty() {
    var clicked = false
    composeRule.setContent {
      MaterialTheme {
        NandhiTopBar(
          currentLocation = "Chennai",
          currentRole = UserRole.CUSTOMER,
          onLocationClick = {},
          onRoleClick = {},
          cartItemCount = 4,
          onCartClick = { clicked = true }
        )
      }
    }

    composeRule.onNodeWithTag("top_bar_cart_button")
      .assertContentDescriptionEquals("Cart, 4 items")
      .performClick()
    assertTrue(clicked)

    composeRule.onNodeWithTag("top_bar_cart_badge", useUnmergedTree = true).assertExists()
    composeRule.onNodeWithText("4", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun emptyProductsStateDisplaysNoProductsYet() {
    composeRule.setContent {
      MaterialTheme {
        ShopEmptyProductsState()
      }
    }

    composeRule.onNodeWithTag("shop_empty_products_state").assertIsDisplayed()
    composeRule.onNodeWithText("No products yet").assertIsDisplayed()
  }

  @Test
  fun productDomainComputationsAreConsistent() {
    val product = Product(
      id = "p_1",
      productCode = "OIL-5W30",
      name = "Synthetic Oil 5W30",
      price = 750.0,
      mrp = 1000.0,
      gstRate = 18.0,
      priceIncludesGst = true,
      stockQty = 3,
      lowStockThreshold = 5,
      status = ProductStatus.ACTIVE
    )
    assertEquals(25, product.discountPercent)
    assertEquals("Inclusive of 18% GST", product.gstNote)
    assertEquals("Only 3 left", product.stockLabel)
    assertTrue(product.isInStock)
    assertTrue(product.isLowStock)

    val outOfStock = product.copy(stockQty = 0, priceIncludesGst = false)
    assertEquals("Out of stock", outOfStock.stockLabel)
    assertEquals("+ 18% GST extra at checkout", outOfStock.gstNote)
    assertFalse(outOfStock.isInStock)
  }

  @Test
  fun orderCancellationAndFilterCountBehavior() {
    assertTrue(ShopOrderStatus.PLACED.canCancel())
    assertTrue(ShopOrderStatus.CONFIRMED.canCancel())
    assertTrue(ShopOrderStatus.PACKED.canCancel())
    assertFalse(ShopOrderStatus.SHIPPED.canCancel())
    assertFalse(ShopOrderStatus.DELIVERED.canCancel())

    val filters = ShopFilterState(
      categoryId = "cat_1",
      selectedBrands = setOf("Bosch"),
      inStockOnly = true
    )
    assertEquals(3, filters.activeCount)
  }

  @Test
  fun cartModelsAndCartViewModelTrackItemsAndCounts() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    ShopRepository.initialize(app, null)

    val activeItem = CartItem(productId = "p1", variant = "1L", quantity = 2, addedPriceSnapshot = 499.0, savedForLater = false)
    val savedItem = CartItem(productId = "p2", variant = "4L", quantity = 3, addedPriceSnapshot = 1899.0, savedForLater = true)
    val cart = Cart(uid = "user_1", items = listOf(activeItem, savedItem), couponCode = "SAVE10")

    assertEquals(2, cart.totalQuantity)
    assertEquals(1, cart.activeItems.size)
    assertEquals(1, cart.savedItems.size)
    assertFalse(cart.isEmpty)

    ShopRepository.updateCartSnapshot(cart)
    val vm = CartViewModel(app)
    vm.observeCartForUid("user_1")

    assertEquals(2, vm.totalItemCount.value)
    assertEquals(1, vm.activeItems.value.size)
    assertEquals(1, vm.savedForLaterItems.value.size)
    assertEquals("SAVE10", vm.cart.value.couponCode)

    vm.stopListening()
    assertEquals(0, vm.totalItemCount.value)
    assertTrue(vm.cart.value.isEmpty)
  }

  @Test
  fun adminShopProductsTabDisplaysTopHeaderAndSearchImmediately() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    ShopRepository.initialize(app, null)
    val shopVm = ShopViewModel(app)

    composeRule.setContent {
      MaterialTheme {
        AdminShopProductsTab(shopViewModel = shopVm)
      }
    }

    composeRule.onNodeWithTag("admin_add_product_button").assertIsDisplayed()
    composeRule.onNodeWithTag("admin_shop_search_input").assertIsDisplayed()
    composeRule.onNodeWithText("Shop Inventory", substring = true).assertIsDisplayed()
  }

  @Test
  fun startupSplashScreenRendersLogoAndSupportsTapToSkip() {
    var skipped = false
    composeRule.setContent {
      MaterialTheme {
        NandhiStartupSplashScreen(
          onAnimationComplete = { skipped = true }
        )
      }
    }

    composeRule.onNodeWithTag("startup_splash_screen").assertExists().assertIsDisplayed()
    composeRule.onNodeWithTag("splash_3d_logo").assertExists()
    composeRule.onNodeWithTag("startup_splash_screen").performClick()
    assertTrue(skipped)
  }
}
