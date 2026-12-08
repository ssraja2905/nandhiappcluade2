import 'dart:async';
import '../cloud_firestore_service.dart';
import 'firestore_error_handler.dart';
import 'firestore_schemas.dart';

/// Firestore CRUD and real-time observation service for both:
/// 1. Workshop Services subcollection: `/workshops/{workshopId}/services/{serviceId}`
/// 2. Platform Service Catalog: `/services/{serviceId}`
/// across both Flutter Android and Flutter iOS.
class ServiceFirestoreService {
  final CloudFirestoreService _cloud;
  final StreamController<String> _workshopServiceEvents = StreamController<String>.broadcast();
  final StreamController<String> _platformServiceEvents = StreamController<String>.broadcast();

  ServiceFirestoreService({CloudFirestoreService? cloud})
      : _cloud = cloud ?? CloudFirestoreService.instance;

  String _requireUserId() {
    final uid = _cloud.firebaseUid;
    if (uid == null || uid.trim().isEmpty) {
      throw StateError('User must be signed in before modifying services.');
    }
    return uid.trim();
  }

  // Workshop services CRUD (/workshops/{workshopId}/services/{serviceId})

  Future<FirestoreResult<WorkshopServiceDocument>> createWorkshopService(
    String workshopId,
    WorkshopServiceDocument service, {
    String? serviceId,
  }) async {
    var path = FirestoreCollections.workshopServicesPath(workshopId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      final normalized = service.copyWith(
        workshopId: workshopId,
        effectivePrice: service.offerPrice ?? service.standardPrice,
      );
      FirestoreSchemaValidator.validateWorkshopService(normalized);

      final resolvedId = (serviceId != null && serviceId.trim().isNotEmpty)
          ? serviceId.trim()
          : _cloud.generateDocumentId();
      FirestoreSchemaValidator.requireValidId(resolvedId, label: 'Service ID');
      path = FirestoreCollections.workshopServicePath(workshopId, resolvedId);

      await _cloud.createDocumentStrict(
        collectionPath: FirestoreCollections.workshopServicesPath(workshopId),
        docId: resolvedId,
        fields: normalized.toCreateMap(workshopId),
        serverTimestampFields: const ['createdAt', 'updatedAt'],
      );
      _workshopServiceEvents.add(workshopId);
      return FirestoreResult.success(normalized.copyWith(documentId: resolvedId));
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

  Future<FirestoreResult<WorkshopServiceDocument?>> getWorkshopService(
    String workshopId,
    String serviceId,
  ) async {
    final path = FirestoreCollections.workshopServicePath(workshopId, serviceId);
    try {
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      FirestoreSchemaValidator.requireValidId(serviceId, label: 'Service ID');
      final raw = await _cloud.getDocumentStrict(
        FirestoreCollections.workshopServicesPath(workshopId),
        serviceId,
      );
      if (raw == null) return FirestoreResult.success(null);
      return FirestoreResult.success(
        WorkshopServiceDocument.fromFirestoreMap(
          raw,
          fallbackWorkshopId: workshopId,
          fallbackId: serviceId,
        ),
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

  Future<FirestoreResult<List<WorkshopServiceDocument>>> listWorkshopServices(
    String workshopId, {
    bool includeDeleted = false,
  }) async {
    final path = FirestoreCollections.workshopServicesPath(workshopId);
    try {
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      final docs = await _cloud.queryCollectionStrict(
        path,
        filters: includeDeleted
            ? const []
            : const [FirestoreQueryFilter(field: 'isDeleted', value: false)],
        limit: 100,
      );
      return FirestoreResult.success(
        docs
            .map((d) => WorkshopServiceDocument.fromFirestoreMap(
                  d,
                  fallbackWorkshopId: workshopId,
                ))
            .toList(),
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

  Stream<List<WorkshopServiceDocument>> observeWorkshopServices(
    String workshopId, {
    bool includeDeleted = false,
    Duration pollInterval = const Duration(seconds: 15),
  }) {
    late final StreamController<List<WorkshopServiceDocument>> controller;
    Timer? timer;
    StreamSubscription<String>? changeSub;

    Future<void> emitLatest() async {
      if (controller.isClosed) return;
      final res = await listWorkshopServices(workshopId, includeDeleted: includeDeleted);
      if (controller.isClosed) return;
      if (res.isSuccess) {
        controller.add(res.data ?? const []);
      } else {
        controller.addError(res.error!);
      }
    }

    controller = StreamController<List<WorkshopServiceDocument>>(
      onListen: () {
        unawaited(emitLatest());
        changeSub = _workshopServiceEvents.stream
            .where((wsId) => wsId == workshopId)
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

  Future<FirestoreResult<void>> updateWorkshopService(
    String workshopId,
    String serviceId,
    WorkshopServiceUpdateRequest request,
  ) async {
    final path = FirestoreCollections.workshopServicePath(workshopId, serviceId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      FirestoreSchemaValidator.requireValidId(serviceId, label: 'Service ID');
      final payload = request.toUpdatePayload();
      await _cloud.patchDocumentStrict(
        collectionPath: FirestoreCollections.workshopServicesPath(workshopId),
        docId: serviceId,
        fields: payload.fields,
        deleteFields: payload.deleteFields,
        serverTimestampFields: const ['updatedAt'],
      );
      _workshopServiceEvents.add(workshopId);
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

  Future<FirestoreResult<void>> softDeleteWorkshopService(
    String workshopId,
    String serviceId,
  ) {
    return updateWorkshopService(
      workshopId,
      serviceId,
      const WorkshopServiceUpdateRequest(isDeleted: true, isAvailable: false),
    );
  }

  Future<FirestoreResult<void>> deleteWorkshopService(
    String workshopId,
    String serviceId,
  ) async {
    final path = FirestoreCollections.workshopServicePath(workshopId, serviceId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      FirestoreSchemaValidator.requireValidId(serviceId, label: 'Service ID');
      await _cloud.deleteDocumentStrict(
        FirestoreCollections.workshopServicesPath(workshopId),
        serviceId,
      );
      _workshopServiceEvents.add(workshopId);
      return FirestoreResult.success(null);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.delete,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }

  // Platform service categories CRUD (/services/{serviceId})

  Future<FirestoreResult<PlatformServiceDocument>> createPlatformService(
    PlatformServiceDocument service, {
    String? serviceId,
  }) async {
    var path = FirestoreCollections.services;
    try {
      _requireUserId();
      FirestoreSchemaValidator.validatePlatformService(service);
      final resolvedId = (serviceId != null && serviceId.trim().isNotEmpty)
          ? serviceId.trim()
          : _cloud.generateDocumentId();
      FirestoreSchemaValidator.requireValidId(resolvedId, label: 'Platform Service ID');
      path = FirestoreCollections.platformServicePath(resolvedId);

      await _cloud.createDocumentStrict(
        collectionPath: FirestoreCollections.services,
        docId: resolvedId,
        fields: service.toCreateMap(),
        serverTimestampFields: const ['createdAt', 'updatedAt'],
      );
      _platformServiceEvents.add(resolvedId);
      return FirestoreResult.success(service.copyWith(documentId: resolvedId));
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

  Future<FirestoreResult<PlatformServiceDocument?>> getPlatformService(String serviceId) async {
    final path = FirestoreCollections.platformServicePath(serviceId);
    try {
      FirestoreSchemaValidator.requireValidId(serviceId, label: 'Platform Service ID');
      final raw = await _cloud.getDocumentStrict(FirestoreCollections.services, serviceId);
      if (raw == null) return FirestoreResult.success(null);
      return FirestoreResult.success(
        PlatformServiceDocument.fromFirestoreMap(raw, fallbackId: serviceId),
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

  Future<FirestoreResult<List<PlatformServiceDocument>>> listPlatformServices({
    bool onlyActive = true,
  }) async {
    const path = FirestoreCollections.services;
    try {
      final docs = await _cloud.queryCollectionStrict(
        FirestoreCollections.services,
        filters: onlyActive
            ? const [FirestoreQueryFilter(field: 'isActive', value: true)]
            : const [],
        limit: 100,
      );
      final items = docs.map((d) => PlatformServiceDocument.fromFirestoreMap(d)).toList()
        ..sort((a, b) => a.sortOrder.compareTo(b.sortOrder));
      return FirestoreResult.success(items);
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

  Stream<List<PlatformServiceDocument>> observePlatformServices({
    bool onlyActive = true,
    Duration pollInterval = const Duration(seconds: 30),
  }) {
    late final StreamController<List<PlatformServiceDocument>> controller;
    Timer? timer;
    StreamSubscription<String>? changeSub;

    Future<void> emitLatest() async {
      if (controller.isClosed) return;
      final res = await listPlatformServices(onlyActive: onlyActive);
      if (controller.isClosed) return;
      if (res.isSuccess) {
        controller.add(res.data ?? const []);
      } else {
        controller.addError(res.error!);
      }
    }

    controller = StreamController<List<PlatformServiceDocument>>(
      onListen: () {
        unawaited(emitLatest());
        changeSub = _platformServiceEvents.stream.listen((_) => unawaited(emitLatest()));
        timer = Timer.periodic(pollInterval, (_) => unawaited(emitLatest()));
      },
      onCancel: () async {
        timer?.cancel();
        await changeSub?.cancel();
      },
    );
    return controller.stream;
  }

  Future<FirestoreResult<void>> updatePlatformService(
    String serviceId,
    PlatformServiceUpdateRequest request,
  ) async {
    final path = FirestoreCollections.platformServicePath(serviceId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(serviceId, label: 'Platform Service ID');
      final updates = request.toUpdateMap();
      await _cloud.patchDocumentStrict(
        collectionPath: FirestoreCollections.services,
        docId: serviceId,
        fields: updates,
        serverTimestampFields: const ['updatedAt'],
      );
      _platformServiceEvents.add(serviceId);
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

  Future<FirestoreResult<void>> deletePlatformService(String serviceId) async {
    final path = FirestoreCollections.platformServicePath(serviceId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(serviceId, label: 'Platform Service ID');
      await _cloud.deleteDocumentStrict(FirestoreCollections.services, serviceId);
      _platformServiceEvents.add(serviceId);
      return FirestoreResult.success(null);
    } catch (e) {
      final json = handleFirestoreError(
        e,
        FirestoreOperationType.delete,
        path,
        cloudOverride: _cloud,
      );
      return FirestoreResult.failure(e, errorJson: json);
    }
  }
}
