import 'dart:convert';
import 'package:flutter_test/flutter_test.dart';
import 'package:nandhiapp/models/models.dart';
import 'package:nandhiapp/services/cloud_firestore_service.dart';
import 'package:nandhiapp/services/firestore/nandhi_firestore_data_service.dart';

void main() {
  group('FirestoreSchemaAndDataServiceTest (Flutter Android & iOS Parity)', () {
    test('FirestoreSchemaValidator rejects invalid document IDs', () {
      expect(() => FirestoreSchemaValidator.requireValidId(''), throwsArgumentError);
      expect(() => FirestoreSchemaValidator.requireValidId('ws/1'), throwsArgumentError);
      expect(() => FirestoreSchemaValidator.requireValidId('bad id!'), throwsArgumentError);
      expect(() => FirestoreSchemaValidator.requireValidId('ws_valid-01'), returnsNormally);
    });

    test('UserDocument create map enforces schema allowlist and omits nulls', () {
      const userDoc = UserDocument(
        documentId: 'user_1',
        uid: 'user_1',
        name: '  Raja Prasanna  ',
        email: 'raja@nandhiapp.co.in',
        phone: '+919876543210',
        role: 'CUSTOMER',
        authProvider: 'GOOGLE',
      );
      FirestoreSchemaValidator.validateUser(userDoc);

      final createMap = userDoc.toCreateMap('user_1');
      expect(createMap['uid'], 'user_1');
      expect(createMap['name'], 'Raja Prasanna');
      expect(createMap['role'], 'CUSTOMER');
      expect(createMap['authProvider'], 'GOOGLE');
      expect(createMap.containsKey('workshopId'), isFalse);
      expect(createMap.containsKey('profileImage'), isFalse);
      expect(createMap.containsKey('cloudUpdatedAtIso'), isFalse);

      final domain = userDoc.toDomain();
      expect(domain.id, 'user_1');
      expect(domain.role, UserRole.customer);
      expect(domain.authProvider, AuthProvider.google);
    });

    test('UserProfileUpdateRequest builds partial update and rejects empty updates', () {
      expect(() => const UserProfileUpdateRequest().toUpdateMap(), throwsArgumentError);

      final updates = const UserProfileUpdateRequest(
        name: '  Updated Customer  ',
        phone: '+919999988888',
      ).toUpdateMap();

      expect(updates['name'], 'Updated Customer');
      expect(updates['phone'], '+919999988888');
      expect(updates.containsKey('role'), isFalse);
      expect(updates.containsKey('createdAt'), isFalse);
    });

    test('WorkshopDocument validates coordinates and approval status', () {
      const validWorkshop = WorkshopDocument(
        documentId: 'ws_coimbatore_1',
        name: 'Sri Nandhi Car Care',
        ownerName: 'S. Raja',
        ownerUserId: 'partner_uid_1',
        phone: '+917708044044',
        city: 'Coimbatore',
        latitude: 11.0168,
        longitude: 76.9558,
        approvalStatus: 'PENDING',
      );
      expect(() => FirestoreSchemaValidator.validateWorkshop(validWorkshop), returnsNormally);

      final badLat = validWorkshop.copyWith(latitude: 120.0);
      expect(() => FirestoreSchemaValidator.validateWorkshop(badLat), throwsArgumentError);

      final badStatus = validWorkshop.copyWith(approvalStatus: 'UNKNOWN');
      expect(() => FirestoreSchemaValidator.validateWorkshop(badStatus), throwsArgumentError);

      final createMap = validWorkshop.toCreateMap(resolvedOwnerUid: 'partner_uid_1');
      expect(createMap['ownerUserId'], 'partner_uid_1');
      expect(createMap['approvalStatus'], 'PENDING');
      expect(createMap.containsKey('cloudUpdatedAtIso'), isFalse);
    });

    test('WorkshopServiceDocument enforces offerPrice <= standardPrice and computes effectivePrice', () {
      const validService = WorkshopServiceDocument(
        documentId: 'svc_1',
        workshopId: 'ws_1',
        categoryId: 'cat_align',
        name: '3D Wheel Alignment',
        description: 'Laser sensor alignment and balancing',
        durationMinutes: 45,
        standardPrice: 899,
        offerPrice: 699,
        approvalStatus: 'APPROVED',
      );
      FirestoreSchemaValidator.validateWorkshopService(validService);
      final map = validService.toCreateMap('ws_1');
      expect(map['effectivePrice'], 699);
      expect(map['workshopId'], 'ws_1');

      final invalidOffer = validService.copyWith(offerPrice: 1200);
      expect(
        () => FirestoreSchemaValidator.validateWorkshopService(invalidOffer),
        throwsArgumentError,
      );

      final clearOfferPayload = const WorkshopServiceUpdateRequest(
        standardPrice: 950,
        clearOfferPrice: true,
      ).toUpdatePayload();
      expect(clearOfferPayload.fields['standardPrice'], 950);
      expect(clearOfferPayload.fields['effectivePrice'], 950);
      expect(clearOfferPayload.deleteFields, contains('offerPrice'));
    });

    test('PlatformServiceDocument validates bounds and round-trips to ServiceCategory', () {
      const svc = PlatformServiceDocument(
        documentId: 'cat_ac',
        name: 'AC Service & Gas Refill',
        iconName: 'ac_unit',
        description: 'Cooling coil flush and R134a top-up',
        startingPrice: 1299,
        isPopular: true,
        isActive: true,
        sortOrder: 3,
      );
      FirestoreSchemaValidator.validatePlatformService(svc);

      final domain = svc.toDomain();
      expect(domain.id, 'cat_ac');
      expect(domain.name, 'AC Service & Gas Refill');
      expect(domain.startingPrice, 1299);
      expect(domain.isPopular, isTrue);

      final badPrice = svc.copyWith(startingPrice: -10);
      expect(
        () => FirestoreSchemaValidator.validatePlatformService(badPrice),
        throwsArgumentError,
      );
    });

    test('handleFirestoreError emits structured JSON with operation, path, and databaseId', () {
      final jsonStr = handleFirestoreError(
        const FirestoreRestException(
          statusCode: 403,
          code: 'PERMISSION_DENIED',
          message: 'Missing or insufficient permissions.',
          path: 'workshops/ws_1/services/svc_1',
        ),
        FirestoreOperationType.update,
        'workshops/ws_1/services/svc_1',
        userId: 'uid_test_1',
        email: 'nandhiapp@gmail.com',
        emailVerified: true,
      );

      final decoded = Map<String, dynamic>.from(jsonDecode(jsonStr) as Map);
      expect(decoded['operationType'], 'update');
      expect(decoded['path'], 'workshops/ws_1/services/svc_1');
      expect(decoded['error'].toString(), contains('PERMISSION_DENIED'));
      final authInfo = Map<String, dynamic>.from(decoded['authInfo'] as Map);
      expect(authInfo['userId'], 'uid_test_1');
      expect(authInfo['email'], 'nandhiapp@gmail.com');
      expect(authInfo['databaseId'], CloudFirestoreService.defaultDatabaseId);
    });

    test('FirestoreCollections exposes aligned paths for shop products, carts, shopOrders, and bookings', () {
      expect(FirestoreCollections.productPath('prod_1'), 'products/prod_1');
      expect(FirestoreCollections.cartPath('uid_abc'), 'carts/uid_abc');
      expect(FirestoreCollections.shopOrderPath('ORD_1001'), 'shopOrders/ORD_1001');
      expect(FirestoreCollections.bookingPath('book_1001'), 'bookings/book_1001');
    });

    test('Cart.toFirestoreMap strictly emits only allowlisted cart fields for /carts/{uid}', () {
      const cart = Cart(
        uid: 'uid_customer_1',
        items: [
          CartItem(
            productId: 'prod_oil_1',
            variant: '4L',
            quantity: 2,
            addedAtMs: 1700000000000,
            addedPriceSnapshot: 1850.0,
          ),
        ],
        couponCode: '  nandhi10 ',
        updatedAtMs: 1700000001000,
      );

      final payload = cart.toFirestoreMap(overrideUid: 'uid_customer_1');
      expect(payload.keys.toSet(), {'uid', 'items', 'couponCode'});
      expect(payload['uid'], 'uid_customer_1');
      expect(payload['couponCode'], 'NANDHI10');
      expect((payload['items'] as List).length, 1);
      expect(payload.containsKey('updatedAtMs'), isFalse);
      expect(payload.containsKey('cloudUpdatedAtIso'), isFalse);
    });

    test('ShopOrder.toFirestoreMap emits uppercase wire enums and round-trips both wire & legacy formats', () {
      const order = ShopOrder(
        id: 'ORD_9001',
        orderNumber: 'NDH-900100',
        customerId: 'uid_cust_1',
        customerName: 'Raja Prasanna',
        customerPhone: '9876543210',
        items: [
          ShopOrderItem(
            productId: 'prod_1',
            productCode: 'NDH-001',
            name: 'Synthetic Engine Oil 5W-30',
            brand: 'Castrol',
            quantity: 1,
            unitPrice: 1180.0,
            gstRate: 18.0,
            priceIncludesGst: true,
            hsnCode: '2710',
            lineSubtotal: 1180.0,
            lineTaxableAmount: 1000.0,
            lineGstAmount: 180.0,
            cgstAmount: 90.0,
            sgstAmount: 90.0,
            lineTotal: 1180.0,
          ),
        ],
        subtotal: 1180.0,
        taxableAmount: 1000.0,
        gstAmount: 180.0,
        cgstAmount: 90.0,
        sgstAmount: 90.0,
        deliveryCharge: 0.0,
        totalAmount: 1180.0,
        deliveryMethod: ShopDeliveryMethod.standard,
        status: ShopOrderStatus.placed,
        paymentStatus: ShopPaymentStatus.paid,
      );

      final map = order.toFirestoreMap();
      expect(map['status'], 'PLACED');
      expect(map['paymentStatus'], 'PAID');
      expect(map['deliveryMethod'], 'STANDARD');
      expect(map.containsKey('createdAtMs'), isFalse);

      final parsed = ShopOrder.fromJson({
        ...map,
        'createdAt': '2026-11-27T10:15:30Z',
        'updatedAt': '2026-11-27T10:15:30Z',
      });
      expect(parsed.status, ShopOrderStatus.placed);
      expect(parsed.paymentStatus, ShopPaymentStatus.paid);
      expect(parsed.deliveryMethod, ShopDeliveryMethod.standard);
      expect(parsed.createdAtMs, greaterThan(0));
    });

    test('ShopFirestoreService.calculateValidatedPricing computes GST, coupon discount, and free delivery accurately', () {
      final shopService = ShopFirestoreService();
      const product = Product(
        id: 'prod_brake_1',
        productCode: 'BRK-101',
        name: 'Ceramic Front Brake Pads',
        brand: 'Bosch',
        price: 1180.0,
        mrp: 1500.0,
        gstRate: 18.0,
        priceIncludesGst: true,
        stockQty: 12,
        status: ProductStatus.active,
      );
      final preview = shopService.calculateValidatedPricing(
        items: const [CartItem(productId: 'prod_brake_1', quantity: 1)],
        productById: const {'prod_brake_1': product},
        couponCode: 'NANDHI10',
        deliveryMethod: ShopDeliveryMethod.standard,
        config: const ShopConfig(freeDeliveryThreshold: 999.0, standardDeliveryCharge: 49.0),
      );

      expect(preview.subtotal, 1180.0);
      expect(preview.discountAmount, 118.0);
      expect(preview.couponCode, 'NANDHI10');
      expect(preview.gstAmount, 180.0);
      expect(preview.cgstAmount, 90.0);
      expect(preview.sgstAmount, 90.0);
      expect(preview.deliveryCharge, 0.0);
      expect(preview.totalAmount, 1062.0);
    });

    test('ShopFirestoreService.saveUserCart enforces authentication and cart isolation before any network call', () async {
      final shopService = ShopFirestoreService();
      final res = await shopService.saveUserCart(
        const Cart(
          uid: 'uid_other_user',
          items: [CartItem(productId: 'prod_1', quantity: 1)],
        ),
      );
      expect(res.isFailure, isTrue);
      expect(res.errorJson, isNotNull);
      final decoded = Map<String, dynamic>.from(jsonDecode(res.errorJson!) as Map);
      expect(decoded['operationType'], 'write');
      expect(decoded['path'], 'carts/uid_other_user');
    });
  });
}
