import 'dart:async';

import '../models/models.dart';
import 'cloud_firestore_service.dart';
import 'firestore/firestore_schemas.dart';

/// Typed Data Service Layer handling CRUD operations and real-time streams for
/// Workshops (`workshops/{workshopId}`), Services (`workshops/{workshopId}/services/{serviceId}`),
/// and Users (`users/{uid}`) against Cloud Firestore (`nandhiapp-prod-db`).
class FirestoreDataService {
  FirestoreDataService._();

  static final FirestoreDataService instance = FirestoreDataService._();

  final CloudFirestoreService _cloud = CloudFirestoreService.instance;

  // Workshops CRUD (workshops/{workshopId})

  Future<void> createWorkshop(Workshop workshop, {required String ownerUserId}) async {
    final payload = <String, dynamic>{
      ...workshop.toJson(),
      'ownerUserId': ownerUserId,
      'approvalStatus': 'PENDING',
      'status': 'PENDING',
      'isVerified': false,
    };
    await _cloud.createDocumentStrict(
      collectionPath: FirestoreCollections.workshops,
      docId: workshop.id,
      fields: payload,
      serverTimestampFields: const ['createdAt', 'updatedAt'],
    );
  }

  Future<Workshop?> getWorkshop(String workshopId) async {
    final map = await _cloud.getDocument(FirestoreCollections.workshops, workshopId);
    if (map == null) return null;
    return Workshop.fromJson(map);
  }

  Future<List<Workshop>> listWorkshops({int pageSize = 100}) async {
    final list = (await _cloud.listCollection(
          FirestoreCollections.workshops,
          pageSize: pageSize,
        )) ??
        const <Map<String, dynamic>>[];
    return list.map(Workshop.fromJson).toList();
  }

  Future<void> updateWorkshop(
    String workshopId,
    Map<String, dynamic> editableFields,
  ) async {
    await _cloud.patchDocumentStrict(
      collectionPath: FirestoreCollections.workshops,
      docId: workshopId,
      fields: editableFields,
      serverTimestampFields: const ['updatedAt'],
      requireExists: true,
    );
  }

  Future<void> deleteWorkshop(String workshopId) async {
    await _cloud.deleteDocumentStrict(FirestoreCollections.workshops, workshopId);
  }

  Stream<List<Workshop>> watchWorkshops({Duration interval = const Duration(seconds: 3)}) {
    return Stream.periodic(interval).asyncMap((_) => listWorkshops());
  }

  Stream<Workshop?> watchWorkshop(
    String workshopId, {
    Duration interval = const Duration(seconds: 3),
  }) {
    return Stream.periodic(interval).asyncMap((_) => getWorkshop(workshopId));
  }

  // Services CRUD (workshops/{workshopId}/services/{serviceId})

  String _servicesCollection(String workshopId) =>
      '${FirestoreCollections.workshops}/$workshopId/services';

  Future<void> createService(String workshopId, WorkshopService service) async {
    await _cloud.createDocumentStrict(
      collectionPath: _servicesCollection(workshopId),
      docId: service.id,
      fields: <String, dynamic>{
        ...service.toJson(),
        'workshopId': workshopId,
      },
      serverTimestampFields: const ['createdAt', 'updatedAt'],
    );
  }

  Future<WorkshopService?> getService(String workshopId, String serviceId) async {
    final map = await _cloud.getDocument(_servicesCollection(workshopId), serviceId);
    if (map == null) return null;
    return WorkshopService.fromJson(map);
  }

  Future<List<WorkshopService>> listServices(String workshopId, {int pageSize = 100}) async {
    final list = (await _cloud.listCollection(
          _servicesCollection(workshopId),
          pageSize: pageSize,
        )) ??
        const <Map<String, dynamic>>[];
    return list.map(WorkshopService.fromJson).toList();
  }

  Future<void> updateService(
    String workshopId,
    String serviceId,
    Map<String, dynamic> fields,
  ) async {
    await _cloud.patchDocumentStrict(
      collectionPath: _servicesCollection(workshopId),
      docId: serviceId,
      fields: fields,
      serverTimestampFields: const ['updatedAt'],
      requireExists: true,
    );
  }

  Future<void> deleteService(String workshopId, String serviceId) async {
    await _cloud.deleteDocumentStrict(_servicesCollection(workshopId), serviceId);
  }

  Stream<List<WorkshopService>> watchServices(
    String workshopId, {
    Duration interval = const Duration(seconds: 3),
  }) {
    return Stream.periodic(interval).asyncMap((_) => listServices(workshopId));
  }

  // Users CRUD (users/{uid})

  Future<void> createUser(User user) async {
    await _cloud.createDocumentStrict(
      collectionPath: FirestoreCollections.users,
      docId: user.id,
      fields: <String, dynamic>{
        'uid': user.id,
        'name': user.name,
        'email': user.email.toLowerCase(),
        'phone': user.phone,
        'role': user.role == UserRole.admin
            ? 'ADMIN'
            : user.role == UserRole.workshopPartner
                ? 'WORKSHOP_PARTNER'
                : 'CUSTOMER',
        if ((user.workshopId ?? '').isNotEmpty) 'workshopId': user.workshopId,
      },
      serverTimestampFields: const ['createdAt', 'updatedAt'],
    );
  }

  Future<User?> getUser(String uid) async {
    final map = await _cloud.getDocument(FirestoreCollections.users, uid);
    if (map == null) return null;
    return User.fromJson(map);
  }

  Future<List<User>> listUsers({int pageSize = 100}) async {
    final list = (await _cloud.listCollection(
          FirestoreCollections.users,
          pageSize: pageSize,
        )) ??
        const <Map<String, dynamic>>[];
    return list.map(User.fromJson).toList();
  }

  Future<void> updateUser(String uid, Map<String, dynamic> editableFields) async {
    await _cloud.patchDocumentStrict(
      collectionPath: FirestoreCollections.users,
      docId: uid,
      fields: editableFields,
      serverTimestampFields: const ['updatedAt'],
      requireExists: true,
    );
  }

  Future<void> deleteUser(String uid) async {
    await _cloud.deleteDocumentStrict(FirestoreCollections.users, uid);
  }

  Stream<User?> watchUser(
    String uid, {
    Duration interval = const Duration(seconds: 5),
  }) {
    return Stream.periodic(interval).asyncMap((_) => getUser(uid));
  }
}
