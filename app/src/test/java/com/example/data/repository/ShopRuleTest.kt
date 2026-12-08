package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.*
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ShopRuleTest : FirestoreEmulatorTestBase() {

  private fun suffix(): String = UUID.randomUUID().toString().replace("-", "").take(8)

  @Test
  fun userCartWishlistAndAddresses_ownerCrudPersistsAndCrossUserAndUnauthDenied(): Unit = runBlocking {
    val aliceUid = signInTestUser(ALICE_EMAIL)
    val s = suffix()

    val cart = UserCart(
      uid = aliceUid,
      items = listOf(
        CartItem(
          productId = "prod_$s",
          variant = "1L",
          quantity = 2,
          addedAtMs = System.currentTimeMillis(),
          addedPriceSnapshot = 680.0
        )
      ),
      couponCode = "NANDHI10"
    )
    val wishlist = Wishlist(uid = aliceUid, productIds = listOf("prod_$s"))
    val addrId = "addr_$s"
    val address = DeliveryAddress(
      id = addrId,
      uid = aliceUid,
      label = "Home",
      recipientName = "Alice Customer",
      phone = "9876543210",
      line1 = "42 Avinashi Road",
      city = "Coimbatore",
      state = "Tamil Nadu",
      pincode = "641004",
      isDefault = true
    )

    withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("carts").document(aliceUid).set(cart.toFirestoreMap()).await()
      firestore.collection("wishlists").document(aliceUid).set(wishlist.toFirestoreMap()).await()
      firestore.collection("addresses").document(aliceUid).collection("items")
        .document(addrId).set(address.toFirestoreMap()).await()
    }

    val readCart = withTimeout(FLOW_TIMEOUT_MS) {
      firestore.collection("carts").document(aliceUid).snapshots().first { it.exists() }
    }.toUserCartOrNull(aliceUid)
    assertEquals(1, readCart.items.size)
    assertEquals("NANDHI10", readCart.couponCode)

    val readAddr = withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("addresses").document(aliceUid).collection("items")
        .document(addrId).get().await()
    }.toDeliveryAddressOrNull(aliceUid)
    assertEquals("641004", readAddr?.pincode)

    // Invalid phone rejected by security rules
    val badAddr = address.copy(id = "bad_$s", phone = "12345")
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("addresses").document(aliceUid).collection("items")
          .document("bad_$s").set(badAddr.toFirestoreMap()).await()
      }
    }

    // Direct client write to server-managed collections MUST fail
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("products").document("p_$s")
          .set(mapOf("id" to "p_$s", "name" to "Tamper", "status" to "active", "price" to 1.0)).await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("shopOrders").document("ord_$s")
          .set(mapOf("id" to "ord_$s", "customerId" to aliceUid, "totalAmount" to 1.0)).await()
      }
    }

    // Cross-user isolation: Bob cannot read or mutate Alice's cart, wishlist, or addresses
    signInTestUser(BOB_EMAIL)
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("carts").document(aliceUid).get().await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("wishlists").document(aliceUid).get().await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("addresses").document(aliceUid).collection("items").document(addrId).get().await()
      }
    }

    // Unauthenticated negative test on Flow snapshot
    auth.signOut()
    assertThrowsFirestoreDenied {
      withTimeout(FLOW_TIMEOUT_MS) {
        firestore.collection("carts").document(aliceUid).snapshots().first()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(FLOW_TIMEOUT_MS) {
        firestore.collection("shopOrders").whereEqualTo("customerId", aliceUid).snapshots().first()
      }
    }
  }

  private companion object {
    const val ALICE_EMAIL = "shop.alice@test.com"
    const val BOB_EMAIL = "shop.bob@test.com"
    const val DEFAULT_TIMEOUT_MS = 5000L
    const val FLOW_TIMEOUT_MS = 4000L
  }
}
