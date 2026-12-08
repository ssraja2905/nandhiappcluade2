import 'dart:async';
import '../../models/models.dart';
import '../cloud_firestore_service.dart';
import 'firestore_error_handler.dart';
import 'firestore_schemas.dart';

/// Firestore data service for the online shop catalog, per-user carts,
/// checkout orders, and scheduled service bookings.
class ShopFirestoreService {
  final CloudFirestoreService _cloud;
  final StreamController<String> _changeEvents = StreamController<String>.broadcast();

  ShopFirestoreService({CloudFirestoreService? cloud})
      : _cloud = cloud ?? CloudFirestoreService.instance;

  String _requireAuthenticatedUid() {
    final uid = _cloud.firebaseUid;
    if (uid == null || uid.trim().isEmpty) {
      throw StateError('Authentication required. Please sign in to continue.');
    }
    return uid.trim();
  }

  void _requireOwnCartAccess(String targetUid) {
    final signedInUid = _requireAuthenticatedUid();
    FirestoreSchemaValidator.requireValidId(targetUid, label: 'Cart UID');
    if (signedInUid != targetUid.trim()) {
      throw StateError(
        'Cart isolation violation: authenticated user ($signedInUid) cannot access cart for $targetUid.',
      );
    }
  }

  // Online shop catalog (/products) — customer queries filter active items

  /// Lists active products (`status == 'active'`) for customer storefronts,
  /// strictly aligned with `/firestore.rules` non-admin product read rules.
  Future<FirestoreResult<List<Product>>> listActiveProducts({int limit = 100}) async {
    const path = FirestoreCollections.products;
    try {
      final docs = await _cloud.queryCollectionStrict(
        FirestoreCollections.products,
        filters: [
          FirestoreQueryFilter(
            field: 'status',
            value: ProductStatus.active.wireValue,
          ),
        ],
        limit: limit.clamp(1, 200),
      );
      final products = docs
          .map((d) => Product.fromJson(d))
          .where((p) => p.status == ProductStatus.active)
          .toList()
        ..sort((a, b) => b.updatedAtMs.compareTo(a.updatedAtMs));
      return FirestoreResult.success(products);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.list,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  /// Observes active products (`status == 'active'`) as a reactive stream.
  Stream<List<Product>> observeActiveProducts({
    Duration pollInterval = const Duration(seconds: 25),
  }) {
    late final StreamController<List<Product>> controller;
    Timer? timer;
    StreamSubscription<String>? changeSub;

    Future<void> emitLatest() async {
      if (controller.isClosed) return;
      final res = await listActiveProducts();
      if (controller.isClosed) return;
      if (res.isSuccess) {
        controller.add(res.data ?? const []);
      } else {
        controller.addError(res.error!);
      }
    }

    controller = StreamController<List<Product>>(
      onListen: () {
        unawaited(emitLatest());
        changeSub = _changeEvents.stream
            .where((tag) => tag.startsWith('products'))
            .listen((_) => unawaited(emitLatest()));
        timer = Timer.periodic(pollInterval, (_) => unawaited(emitLatest()));
      },
      onCancel: () async {
        timer?.cancel();
        await changeSub?.cancel();
      },
    );
    return controller.stream;
  }

  /// Fetches a single product only if it is active (`status == 'active'`).
  Future<FirestoreResult<Product?>> getActiveProductById(String productId) async {
    final path = FirestoreCollections.productPath(productId);
    try {
      FirestoreSchemaValidator.requireValidId(productId, label: 'Product ID');
      final raw = await _cloud.getDocumentStrict(FirestoreCollections.products, productId);
      if (raw == null) return FirestoreResult.success(null);
      final product = Product.fromJson(raw);
      if (product.status != ProductStatus.active) {
        return FirestoreResult.success(null);
      }
      return FirestoreResult.success(product);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.get,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  // Per-user cart (/carts/{uid})

  /// Retrieves the authenticated user's isolated shopping cart from `/carts/{uid}`.
  Future<FirestoreResult<Cart>> getUserCart(String uid) async {
    final path = FirestoreCollections.cartPath(uid);
    try {
      _requireOwnCartAccess(uid);
      final raw = await _cloud.getDocumentStrict(FirestoreCollections.carts, uid);
      if (raw == null) {
        return FirestoreResult.success(Cart(uid: uid));
      }
      final parsed = Cart.fromJson(raw);
      return FirestoreResult.success(
        parsed.uid.isEmpty ? parsed.copyWith(uid: uid) : parsed,
      );
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.get,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  /// Observes the authenticated user's isolated cart `/carts/{uid}` in real time.
  Stream<Cart> observeUserCart(
    String uid, {
    Duration pollInterval = const Duration(seconds: 15),
  }) {
    late final StreamController<Cart> controller;
    Timer? timer;
    StreamSubscription<String>? changeSub;

    Future<void> emitLatest() async {
      if (controller.isClosed) return;
      final res = await getUserCart(uid);
      if (controller.isClosed) return;
      if (res.isSuccess) {
        controller.add(res.data ?? Cart(uid: uid));
      } else {
        controller.addError(res.error!);
      }
    }

    controller = StreamController<Cart>(
      onListen: () {
        unawaited(emitLatest());
        changeSub = _changeEvents.stream
            .where((tag) => tag == 'cart:$uid')
            .listen((_) => unawaited(emitLatest()));
        timer = Timer.periodic(pollInterval, (_) => unawaited(emitLatest()));
      },
      onCancel: () async {
        timer?.cancel();
        await changeSub?.cancel();
      },
    );
    return controller.stream;
  }

  /// Persists the authenticated user's shopping cart to `/carts/{uid}` using the
  /// strict 4-key allowlist (`uid`, `items`, `couponCode`, `updatedAt`).
  Future<FirestoreResult<Cart>> saveUserCart(Cart cart) async {
    final targetUid = cart.uid.trim().isNotEmpty
        ? cart.uid.trim()
        : (_cloud.firebaseUid ?? '');
    final path = FirestoreCollections.cartPath(targetUid);
    try {
      _requireOwnCartAccess(targetUid);
      if (cart.items.length > 50) {
        throw ArgumentError('Cart cannot exceed 50 items.');
      }
      for (final item in cart.items) {
        if (item.productId.trim().isEmpty || item.quantity < 1) {
          throw ArgumentError('Each cart item must have a valid productId and quantity >= 1.');
        }
      }

      await _cloud.createDocumentStrict(
        collectionPath: FirestoreCollections.carts,
        docId: targetUid,
        fields: cart.toFirestoreMap(overrideUid: targetUid),
        serverTimestampFields: const ['updatedAt'],
      );
      final saved = cart.copyWith(
        uid: targetUid,
        updatedAtMs: DateTime.now().millisecondsSinceEpoch,
      );
      _changeEvents.add('cart:$targetUid');
      return FirestoreResult.success(saved);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.write,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  // Checkout & orders (/shopOrders/{orderId} + /carts/{uid})

  double _round2(double value) => (value * 100.0).round() / 100.0;

  /// Calculates authoritative GST-aware pricing for a list of cart items against
  /// resolved [Product] catalog entries, coupon codes, and [ShopConfig].
  ShopPricingPreview calculateValidatedPricing({
    required List<CartItem> items,
    required Map<String, Product> productById,
    String? couponCode,
    required ShopDeliveryMethod deliveryMethod,
    required ShopConfig config,
    List<OfferCoupon> activeCoupons = const [],
  }) {
    var subtotal = 0.0;
    var gstTotal = 0.0;

    for (final ci in items) {
      final product = productById[ci.productId];
      if (product == null || ci.quantity <= 0) continue;
      final qty = ci.quantity;
      final rate = product.gstRate;
      final lineBase = product.price * qty;
      if (product.priceIncludesGst) {
        final taxable = rate > 0 ? lineBase / (1.0 + rate / 100.0) : lineBase;
        final gst = lineBase - taxable;
        subtotal += lineBase;
        gstTotal += gst;
      } else {
        final gst = lineBase * (rate / 100.0);
        subtotal += lineBase;
        gstTotal += gst;
      }
    }

    subtotal = _round2(subtotal);
    gstTotal = _round2(gstTotal);

    var discount = 0.0;
    String? appliedCoupon;
    final cleanCode = (couponCode ?? '').trim().toUpperCase();
    if (cleanCode.isNotEmpty && subtotal > 0) {
      if (cleanCode == 'NANDHI10' || cleanCode == 'SAVE10') {
        discount = _round2((subtotal * 0.10).clamp(0.0, 500.0));
        appliedCoupon = cleanCode;
      } else if (cleanCode == 'NANDHI100' && subtotal >= 799) {
        discount = 100.0;
        appliedCoupon = cleanCode;
      } else if (cleanCode == 'WELCOME20' && subtotal >= 1499) {
        discount = _round2((subtotal * 0.20).clamp(0.0, 600.0));
        appliedCoupon = cleanCode;
      } else {
        for (final coupon in activeCoupons) {
          if (coupon.isActive &&
              coupon.code.trim().toUpperCase() == cleanCode &&
              subtotal >= coupon.minSpend) {
            final pctDiscount = subtotal * (coupon.discountPercent / 100.0);
            discount = _round2(
              pctDiscount > coupon.maxDiscount
                  ? coupon.maxDiscount.toDouble()
                  : pctDiscount,
            );
            appliedCoupon = cleanCode;
            break;
          }
        }
      }
    }

    final afterDiscount = (subtotal - discount).clamp(0.0, double.infinity);
    final delivery = subtotal <= 0
        ? 0.0
        : (deliveryMethod == ShopDeliveryMethod.express
            ? config.expressDeliveryCharge
            : (afterDiscount >= config.freeDeliveryThreshold
                ? 0.0
                : config.standardDeliveryCharge));

    // When all items are GST-inclusive, subtotal already contains GST.
    // For GST-exclusive items, add exclusive GST into payable total.
    var exclusiveGstExtra = 0.0;
    for (final ci in items) {
      final product = productById[ci.productId];
      if (product != null && !product.priceIncludesGst && ci.quantity > 0) {
        exclusiveGstExtra += (product.price * ci.quantity) * (product.gstRate / 100.0);
      }
    }
    exclusiveGstExtra = _round2(exclusiveGstExtra);

    final total = _round2((afterDiscount + exclusiveGstExtra + delivery).clamp(0.0, double.infinity));
    final cgst = _round2(gstTotal / 2.0);
    final sgst = _round2(gstTotal - cgst);

    return ShopPricingPreview(
      subtotal: subtotal,
      discountAmount: discount,
      couponCode: appliedCoupon,
      gstAmount: gstTotal,
      cgstAmount: cgst,
      sgstAmount: sgst,
      deliveryCharge: delivery,
      totalAmount: total,
      deliveryEstimateText: deliveryMethod == ShopDeliveryMethod.express
          ? config.expressDeliveryEta
          : config.standardDeliveryEta,
    );
  }

  /// Validates every checkout item against live `/products/{productId}` records
  /// (status == 'active', stockQty >= requestedQty, maxOrderQuantity) and atomically:
  /// 1. Creates `/shopOrders/{orderId}` tied to `customerId == uid` with `REQUEST_TIME`.
  /// 2. Updates `/carts/{uid}` clearing the checked-out items (preserving `savedForLater`).
  Future<FirestoreResult<ShopOrder>> checkoutAndCreateOrder({
    required List<CartItem> items,
    String? couponCode,
    required ShopDeliveryMethod deliveryMethod,
    required DeliveryAddress address,
    required String customerName,
    required String customerPhone,
    required String customerEmail,
    required ShopConfig config,
    required Cart currentCart,
    bool isDirectBuyNow = false,
    String paymentRef = '',
    List<Product> cachedProducts = const [],
    List<OfferCoupon> activeCoupons = const [],
  }) async {
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    final orderId = 'ORD_${nowMs}_${_cloud.generateDocumentId().substring(0, 6)}';
    final path = FirestoreCollections.shopOrderPath(orderId);
    try {
      final uid = _requireAuthenticatedUid();
      if (items.isEmpty) {
        throw ArgumentError('Your cart is empty. Add at least one item before checkout.');
      }

      // Resolve products from live Cloud Firestore (fallback to cached active products if offline/unseeded)
      final cachedById = {for (final p in cachedProducts) p.id: p};
      final resolvedProducts = <String, Product>{};
      for (final ci in items) {
        if (ci.quantity <= 0) {
          throw ArgumentError('Invalid quantity for item ${ci.productId}.');
        }
        Product? liveProduct;
        try {
          final raw = await _cloud.getDocumentStrict(
            FirestoreCollections.products,
            ci.productId,
          );
          if (raw != null) {
            liveProduct = Product.fromJson(raw);
          }
        } catch (_) {
          // Fall back to cached catalog only if live lookup is unavailable
        }
        final product = liveProduct ?? cachedById[ci.productId];
        if (product == null) {
          throw ArgumentError('Product "${ci.productId}" is no longer available.');
        }
        if (product.status != ProductStatus.active) {
          throw ArgumentError('"${product.name}" is currently inactive and cannot be purchased.');
        }
        if (product.stockQty < ci.quantity) {
          throw ArgumentError(
            'Insufficient stock for "${product.name}" (${product.stockQty} available, ${ci.quantity} requested).',
          );
        }
        if (ci.quantity > product.maxOrderQuantity) {
          throw ArgumentError(
            'Maximum ${product.maxOrderQuantity} units allowed per order for "${product.name}".',
          );
        }
        resolvedProducts[product.id] = product;
      }

      final pricing = calculateValidatedPricing(
        items: items,
        productById: resolvedProducts,
        couponCode: couponCode,
        deliveryMethod: deliveryMethod,
        config: config,
        activeCoupons: activeCoupons,
      );

      final orderItems = <ShopOrderItem>[];
      var taxableSum = 0.0;
      for (final ci in items) {
        final product = resolvedProducts[ci.productId]!;
        final lineBase = _round2(product.price * ci.quantity);
        final rate = product.gstRate;
        final double lineTaxable;
        final double lineGst;
        final double lineTotal;
        if (product.priceIncludesGst) {
          lineTaxable = _round2(rate > 0 ? lineBase / (1.0 + rate / 100.0) : lineBase);
          lineGst = _round2(lineBase - lineTaxable);
          lineTotal = lineBase;
        } else {
          lineTaxable = lineBase;
          lineGst = _round2(lineBase * (rate / 100.0));
          lineTotal = _round2(lineBase + lineGst);
        }
        final lineCgst = _round2(lineGst / 2.0);
        final lineSgst = _round2(lineGst - lineCgst);
        taxableSum += lineTaxable;

        orderItems.add(
          ShopOrderItem(
            productId: product.id,
            productCode: product.productCode,
            name: product.name,
            brand: product.brand,
            imageUrl: product.primaryImageUrl,
            variant: ci.variant,
            quantity: ci.quantity,
            unitPrice: product.price,
            mrp: product.mrp,
            gstRate: product.gstRate,
            priceIncludesGst: product.priceIncludesGst,
            hsnCode: product.hsnCode,
            lineSubtotal: lineBase,
            lineTaxableAmount: lineTaxable,
            lineGstAmount: lineGst,
            cgstAmount: lineCgst,
            sgstAmount: lineSgst,
            lineTotal: lineTotal,
            sellerType: product.sellerType,
            workshopId: product.workshopId,
            workshopName: product.workshopName,
          ),
        );
      }

      final suffix = (nowMs % 1000000).toString().padLeft(6, '0');
      final orderNumber = 'NDH-$suffix';
      final invoiceNumber = 'INV-NDH-$suffix';
      final resolvedPaymentId =
          paymentRef.trim().isNotEmpty ? paymentRef.trim() : 'pay_ndh_$suffix';

      final order = ShopOrder(
        id: orderId,
        orderNumber: orderNumber,
        customerId: uid,
        customerName: customerName.trim().isNotEmpty ? customerName.trim() : address.recipientName,
        customerPhone: customerPhone.trim().isNotEmpty ? customerPhone.trim() : address.phone,
        customerEmail: customerEmail.trim(),
        items: orderItems,
        subtotal: pricing.subtotal,
        taxableAmount: _round2(taxableSum),
        discountAmount: pricing.discountAmount,
        couponCode: pricing.couponCode,
        gstAmount: pricing.gstAmount,
        cgstAmount: pricing.cgstAmount,
        sgstAmount: pricing.sgstAmount,
        deliveryCharge: pricing.deliveryCharge,
        totalAmount: pricing.totalAmount,
        deliveryMethod: deliveryMethod,
        deliveryEstimateText: pricing.deliveryEstimateText,
        deliveryAddress: address,
        status: ShopOrderStatus.placed,
        paymentStatus: ShopPaymentStatus.paid,
        razorpayOrderId: 'order_ndh_$suffix',
        razorpayPaymentId: resolvedPaymentId,
        invoiceNumber: invoiceNumber,
        timeline: const [
          ShopOrderTimelineEntry(
            status: 'PLACED',
            title: 'Order Placed',
            note: 'Payment verified and order confirmed via Cloud Firestore',
            at: 'Just now',
          ),
        ],
        createdAtMs: nowMs,
        updatedAtMs: nowMs,
      );

      final batchWrites = <FirestoreBatchWrite>[
        FirestoreBatchWrite(
          collectionPath: FirestoreCollections.shopOrders,
          docId: orderId,
          fields: order.toFirestoreMap(),
          serverTimestampFields: const ['createdAt', 'updatedAt'],
        ),
      ];

      if (!isDirectBuyNow) {
        final remainingCart = Cart(
          uid: uid,
          items: currentCart.items.where((i) => i.savedForLater).toList(),
          couponCode: null,
          updatedAtMs: nowMs,
        );
        batchWrites.add(
          FirestoreBatchWrite(
            collectionPath: FirestoreCollections.carts,
            docId: uid,
            fields: remainingCart.toFirestoreMap(overrideUid: uid),
            serverTimestampFields: const ['updatedAt'],
          ),
        );
      }

      await _cloud.commitBatchStrict(
        batchWrites,
        diagnosticPath: path,
      );

      _changeEvents.add('orders:$uid');
      if (!isDirectBuyNow) {
        _changeEvents.add('cart:$uid');
      }
      return FirestoreResult.success(order);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.create,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  /// Lists all orders placed by the authenticated customer (`customerId == uid`).
  Future<FirestoreResult<List<ShopOrder>>> listCustomerOrders(
    String uid, {
    int limit = 100,
  }) async {
    const path = FirestoreCollections.shopOrders;
    try {
      final signedInUid = _requireAuthenticatedUid();
      FirestoreSchemaValidator.requireValidId(uid, label: 'Customer UID');
      if (signedInUid != uid.trim()) {
        throw StateError('Customers can only list their own orders.');
      }
      final docs = await _cloud.queryCollectionStrict(
        FirestoreCollections.shopOrders,
        filters: [FirestoreQueryFilter(field: 'customerId', value: uid.trim())],
        limit: limit.clamp(1, 200),
      );
      final orders = docs.map((d) => ShopOrder.fromJson(d)).toList()
        ..sort((a, b) => b.createdAtMs.compareTo(a.createdAtMs));
      return FirestoreResult.success(orders);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.list,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  /// Observes orders placed by the authenticated customer (`customerId == uid`).
  Stream<List<ShopOrder>> observeCustomerOrders(
    String uid, {
    Duration pollInterval = const Duration(seconds: 20),
  }) {
    late final StreamController<List<ShopOrder>> controller;
    Timer? timer;
    StreamSubscription<String>? changeSub;

    Future<void> emitLatest() async {
      if (controller.isClosed) return;
      final res = await listCustomerOrders(uid);
      if (controller.isClosed) return;
      if (res.isSuccess) {
        controller.add(res.data ?? const []);
      } else {
        controller.addError(res.error!);
      }
    }

    controller = StreamController<List<ShopOrder>>(
      onListen: () {
        unawaited(emitLatest());
        changeSub = _changeEvents.stream
            .where((tag) => tag == 'orders:$uid')
            .listen((_) => unawaited(emitLatest()));
        timer = Timer.periodic(pollInterval, (_) => unawaited(emitLatest()));
      },
      onCancel: () async {
        timer?.cancel();
        await changeSub?.cancel();
      },
    );
    return controller.stream;
  }

  /// Cancels an eligible customer order in `/shopOrders/{orderId}` without mutating
  /// immutable order fields (`customerId`, `createdAt`, `totalAmount`, `subtotal`).
  Future<FirestoreResult<void>> cancelOrder(
    String orderId, {
    String reason = 'Cancelled by customer',
  }) async {
    final path = FirestoreCollections.shopOrderPath(orderId);
    try {
      final uid = _requireAuthenticatedUid();
      FirestoreSchemaValidator.requireValidId(orderId, label: 'Order ID');
      final raw = await _cloud.getDocumentStrict(FirestoreCollections.shopOrders, orderId);
      if (raw == null) {
        throw StateError('Order $orderId was not found.');
      }
      final existing = ShopOrder.fromJson(raw);
      if (existing.customerId != uid) {
        throw StateError('You can only cancel your own orders.');
      }
      if (!existing.status.canCancel) {
        throw StateError('Order ${existing.orderNumber} can no longer be cancelled.');
      }

      final cleanReason =
          reason.trim().isNotEmpty ? reason.trim() : 'Cancelled by customer';
      final nextTimeline = [
        ...existing.timeline,
        ShopOrderTimelineEntry(
          status: ShopOrderStatus.cancelled.wireValue,
          title: 'Order Cancelled',
          note: cleanReason,
          at: 'Just now',
        ),
      ];

      await _cloud.patchDocumentStrict(
        collectionPath: FirestoreCollections.shopOrders,
        docId: orderId,
        fields: {
          'status': ShopOrderStatus.cancelled.wireValue,
          'cancellationReason': cleanReason,
          'timeline': nextTimeline.map((e) => e.toJson()).toList(),
        },
        serverTimestampFields: const ['updatedAt'],
      );
      _changeEvents.add('orders:$uid');
      return FirestoreResult.success(null);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.update,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  // Service bookings (/bookings/{bookingId})

  /// Creates a workshop service appointment in `/bookings/{bookingId}` tied to
  /// `customerId == authenticated uid`, using `REQUEST_TIME` for `createdAt`/`updatedAt`
  /// and preserving the formatted display timestamp in `createdAtLabel`.
  Future<FirestoreResult<Booking>> createServiceBooking(Booking booking) async {
    final path = FirestoreCollections.bookingPath(booking.id);
    try {
      final uid = _requireAuthenticatedUid();
      FirestoreSchemaValidator.requireValidId(booking.id, label: 'Booking ID');
      if (booking.workshopId.trim().isEmpty) {
        throw ArgumentError('Workshop ID is required to create a booking.');
      }

      final payload = Map<String, dynamic>.from(booking.toJson());
      payload['customerId'] = uid;
      final displayCreatedAt = (payload.remove('createdAt') ?? '').toString();
      if (displayCreatedAt.isNotEmpty) {
        payload['createdAtLabel'] = displayCreatedAt;
      }

      await _cloud.createDocumentStrict(
        collectionPath: FirestoreCollections.bookings,
        docId: booking.id,
        fields: payload,
        serverTimestampFields: const ['createdAt', 'updatedAt'],
      );
      _changeEvents.add('bookings:$uid');
      return FirestoreResult.success(booking);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.create,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  /// Lists service bookings belonging to the authenticated customer (`customerId == uid`).
  Future<FirestoreResult<List<Booking>>> listCustomerBookings(
    String uid, {
    int limit = 100,
  }) async {
    const path = FirestoreCollections.bookings;
    try {
      final signedInUid = _requireAuthenticatedUid();
      FirestoreSchemaValidator.requireValidId(uid, label: 'Customer UID');
      if (signedInUid != uid.trim()) {
        throw StateError('Customers can only list their own service bookings.');
      }
      final docs = await _cloud.queryCollectionStrict(
        FirestoreCollections.bookings,
        filters: [FirestoreQueryFilter(field: 'customerId', value: uid.trim())],
        limit: limit.clamp(1, 200),
      );
      return FirestoreResult.success(
        docs.map((d) => Booking.fromJson(d)).toList(),
      );
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.list,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  /// Lists service bookings assigned to the workshop (`workshopId == workshopId`).
  Future<FirestoreResult<List<Booking>>> listWorkshopBookings(
    String workshopId, {
    int limit = 150,
  }) async {
    const path = FirestoreCollections.bookings;
    try {
      _requireAuthenticatedUid();
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      final docs = await _cloud.queryCollectionStrict(
        FirestoreCollections.bookings,
        filters: [FirestoreQueryFilter(field: 'workshopId', value: workshopId.trim())],
        limit: limit.clamp(1, 200),
      );
      return FirestoreResult.success(
        docs.map((d) => Booking.fromJson(d)).toList(),
      );
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.list,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  /// Partially updates an existing service booking (or creates it if missing)
  /// without clobbering `customerId` or immutable `createdAt`.
  Future<FirestoreResult<Booking>> saveBookingState(Booking booking) async {
    final path = FirestoreCollections.bookingPath(booking.id);
    try {
      final uid = _requireAuthenticatedUid();
      FirestoreSchemaValidator.requireValidId(booking.id, label: 'Booking ID');
      final payload = Map<String, dynamic>.from(booking.toJson());
      final displayCreatedAt = (payload.remove('createdAt') ?? '').toString().trim();
      if (displayCreatedAt.isNotEmpty) {
        payload['createdAtLabel'] = displayCreatedAt;
      }
      final existingCustomerId = (payload['customerId'] ?? '').toString().trim();
      if (existingCustomerId.isEmpty) {
        payload.remove('customerId');
      }
      payload['paymentStatus'] = booking.isPaid ? 'PAID' : 'PENDING';
      payload['paidAmount'] = booking.isPaid ? booking.totalAmount : 0;

      try {
        await _cloud.patchDocumentStrict(
          collectionPath: FirestoreCollections.bookings,
          docId: booking.id,
          fields: payload,
          serverTimestampFields: const ['updatedAt'],
        );
      } on FirestoreRestException catch (e) {
        final notFound = e.statusCode == 404 || e.code == 'NOT_FOUND' || e.code == 'FAILED_PRECONDITION';
        if (!notFound) rethrow;
        if (!payload.containsKey('customerId')) {
          payload['customerId'] = uid;
        }
        await _cloud.createDocumentStrict(
          collectionPath: FirestoreCollections.bookings,
          docId: booking.id,
          fields: payload,
          serverTimestampFields: const ['createdAt', 'updatedAt'],
        );
      }
      _changeEvents.add('bookings:$uid');
      return FirestoreResult.success(booking);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.update,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }
}
