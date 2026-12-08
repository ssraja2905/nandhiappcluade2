import '../cloud_firestore_service.dart';
import 'service_firestore_service.dart';
import 'shop_firestore_service.dart';
import 'user_firestore_service.dart';
import 'workshop_firestore_service.dart';

export 'firestore_error_handler.dart';
export 'firestore_schemas.dart';
export 'service_firestore_service.dart';
export 'shop_firestore_service.dart';
export 'user_firestore_service.dart';
export 'workshop_firestore_service.dart';

/// Unified Firestore Data Service Layer for Flutter Android & iOS coordinating
/// CRUD and real-time stream observation for:
/// - Users (`/users/{userId}`)
/// - Workshops (`/workshops/{workshopId}`)
/// - Workshop Services (`/workshops/{workshopId}/services/{serviceId}`)
/// - Platform Service Categories (`/services/{serviceId}`)
/// - Online Shop Catalog (`/products`), Isolated Carts (`/carts/{uid}`),
///   Atomic Checkout Orders (`/shopOrders/{orderId}`), and Service Bookings (`/bookings/{bookingId}`)
///
/// Targets the `nandhiapp-prod-db` Firestore database.
class NandhiFirestoreDataService {
  final CloudFirestoreService cloud;
  late final UserFirestoreService users;
  late final WorkshopFirestoreService workshops;
  late final ServiceFirestoreService services;
  late final ShopFirestoreService shop;

  NandhiFirestoreDataService({CloudFirestoreService? cloud})
      : cloud = cloud ?? CloudFirestoreService.instance {
    users = UserFirestoreService(cloud: this.cloud);
    workshops = WorkshopFirestoreService(cloud: this.cloud);
    services = ServiceFirestoreService(cloud: this.cloud);
    shop = ShopFirestoreService(cloud: this.cloud);
  }
}
