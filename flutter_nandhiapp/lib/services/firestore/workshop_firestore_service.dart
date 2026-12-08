import 'dart:async';
import '../../models/models.dart';
import '../cloud_firestore_service.dart';
import 'firestore_error_handler.dart';
import 'firestore_schemas.dart';

/// Firestore CRUD and real-time observation service for `/workshops/{workshopId}`
/// across both Flutter Android and Flutter iOS.
class WorkshopFirestoreService {
  final CloudFirestoreService _cloud;
  final StreamController<String> _changeEvents = StreamController<String>.broadcast();

  WorkshopFirestoreService({CloudFirestoreService? cloud})
      : _cloud = cloud ?? CloudFirestoreService.instance;

  String _requireUserId() {
    final uid = _cloud.firebaseUid;
    if (uid == null || uid.trim().isEmpty) {
      throw StateError('User must be signed in before modifying workshops.');
    }
    return uid.trim();
  }

  Future<FirestoreResult<WorkshopDocument>> createWorkshop(
    WorkshopDocument workshop, {
    String? workshopId,
  }) async {
    var path = FirestoreCollections.workshops;
    try {
      final uid = _requireUserId();
      final ownerUid = workshop.ownerUserId.trim().isNotEmpty ? workshop.ownerUserId.trim() : uid;
      final normalized = workshop.copyWith(ownerUserId: ownerUid);
      FirestoreSchemaValidator.validateWorkshop(normalized);

      final resolvedId = (workshopId != null && workshopId.trim().isNotEmpty)
          ? workshopId.trim()
          : _cloud.generateDocumentId();
      FirestoreSchemaValidator.requireValidId(resolvedId, label: 'Workshop ID');
      path = FirestoreCollections.workshopPath(resolvedId);

      await _cloud.createDocumentStrict(
        collectionPath: FirestoreCollections.workshops,
        docId: resolvedId,
        fields: normalized.toCreateMap(resolvedOwnerUid: ownerUid),
        serverTimestampFields: const ['createdAt', 'updatedAt'],
      );
      _changeEvents.add(resolvedId);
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

  Future<FirestoreResult<WorkshopDocument?>> getWorkshop(String workshopId) async {
    final path = FirestoreCollections.workshopPath(workshopId);
    try {
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      final raw = await _cloud.getDocumentStrict(FirestoreCollections.workshops, workshopId);
      if (raw == null) return FirestoreResult.success(null);
      return FirestoreResult.success(
        WorkshopDocument.fromFirestoreMap(raw, fallbackId: workshopId),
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

  Future<FirestoreResult<List<WorkshopDocument>>> listWorkshops({
    String? city,
    bool onlyOpen = false,
    bool onlyApproved = true,
    int limit = 50,
  }) async {
    const path = FirestoreCollections.workshops;
    try {
      final filters = <FirestoreQueryFilter>[
        if (onlyApproved)
          const FirestoreQueryFilter(field: 'approvalStatus', value: 'APPROVED'),
        if (city != null && city.trim().isNotEmpty)
          FirestoreQueryFilter(field: 'city', value: city.trim()),
        if (onlyOpen) const FirestoreQueryFilter(field: 'isOpen', value: true),
      ];
      final docs = await _cloud.queryCollectionStrict(
        FirestoreCollections.workshops,
        filters: filters,
        limit: limit.clamp(1, 200),
      );
      return FirestoreResult.success(
        docs.map((d) => WorkshopDocument.fromFirestoreMap(d)).toList(),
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

  Stream<List<WorkshopDocument>> observeWorkshops({
    String? city,
    bool onlyApproved = true,
    Duration pollInterval = const Duration(seconds: 20),
  }) {
    late final StreamController<List<WorkshopDocument>> controller;
    Timer? timer;
    StreamSubscription<String>? changeSub;

    Future<void> emitLatest() async {
      if (controller.isClosed) return;
      final res = await listWorkshops(city: city, onlyApproved: onlyApproved);
      if (controller.isClosed) return;
      if (res.isSuccess) {
        controller.add(res.data ?? const []);
      } else {
        controller.addError(res.error!);
      }
    }

    controller = StreamController<List<WorkshopDocument>>(
      onListen: () {
        unawaited(emitLatest());
        changeSub = _changeEvents.stream.listen((_) => unawaited(emitLatest()));
        timer = Timer.periodic(pollInterval, (_) => unawaited(emitLatest()));
      },
      onCancel: () async {
        timer?.cancel();
        await changeSub?.cancel();
      },
    );
    return controller.stream;
  }

  Stream<WorkshopDocument?> observeWorkshop(
    String workshopId, {
    Duration pollInterval = const Duration(seconds: 15),
  }) {
    late final StreamController<WorkshopDocument?> controller;
    Timer? timer;
    StreamSubscription<String>? changeSub;

    Future<void> emitLatest() async {
      if (controller.isClosed) return;
      final res = await getWorkshop(workshopId);
      if (controller.isClosed) return;
      if (res.isSuccess) {
        controller.add(res.data);
      } else {
        controller.addError(res.error!);
      }
    }

    controller = StreamController<WorkshopDocument?>(
      onListen: () {
        unawaited(emitLatest());
        changeSub = _changeEvents.stream
            .where((changedId) => changedId == workshopId)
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

  Stream<List<WorkshopDocument>> observeWorkshopsByOwner(
    String ownerUserId, {
    Duration pollInterval = const Duration(seconds: 20),
  }) {
    late final StreamController<List<WorkshopDocument>> controller;
    Timer? timer;
    StreamSubscription<String>? changeSub;

    Future<void> emitLatest() async {
      if (controller.isClosed) return;
      const path = FirestoreCollections.workshops;
      try {
        _requireUserId();
        FirestoreSchemaValidator.requireValidId(ownerUserId, label: 'Owner User ID');
        final docs = await _cloud.queryCollectionStrict(
          FirestoreCollections.workshops,
          filters: [FirestoreQueryFilter(field: 'ownerUserId', value: ownerUserId)],
          limit: 50,
        );
        if (!controller.isClosed) {
          controller.add(docs.map((d) => WorkshopDocument.fromFirestoreMap(d)).toList());
        }
      } catch (e) {
        handleFirestoreError(e, FirestoreOperationType.list, path, cloudOverride: _cloud);
        if (!controller.isClosed) {
          controller.addError(e);
        }
      }
    }

    controller = StreamController<List<WorkshopDocument>>(
      onListen: () {
        unawaited(emitLatest());
        changeSub = _changeEvents.stream.listen((_) => unawaited(emitLatest()));
        timer = Timer.periodic(pollInterval, (_) => unawaited(emitLatest()));
      },
      onCancel: () async {
        timer?.cancel();
        await changeSub?.cancel();
      },
    );
    return controller.stream;
  }

  Future<FirestoreResult<void>> updateWorkshop(
    String workshopId,
    WorkshopUpdateRequest request,
  ) async {
    final path = FirestoreCollections.workshopPath(workshopId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      final updates = request.toUpdateMap();
      await _cloud.patchDocumentStrict(
        collectionPath: FirestoreCollections.workshops,
        docId: workshopId,
        fields: updates,
        serverTimestampFields: const ['updatedAt'],
      );
      _changeEvents.add(workshopId);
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

  Future<FirestoreResult<void>> updateWorkshopAvailability(
    String workshopId, {
    required bool isOpen,
    required List<String> disabledTimeSlots,
    List<String>? holidayDates,
  }) {
    return updateWorkshop(
      workshopId,
      WorkshopUpdateRequest(
        isOpen: isOpen,
        disabledTimeSlots: disabledTimeSlots,
        holidayDates: holidayDates,
      ),
    );
  }

  /// Updates workshop approval & verification badges. Restricted to Admin accounts in `firestore.rules`.
  Future<FirestoreResult<void>> updateWorkshopApproval(
    String workshopId, {
    required ApprovalStatus approvalStatus,
    required bool isVerified,
  }) async {
    final path = FirestoreCollections.workshopPath(workshopId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      await _cloud.patchDocumentStrict(
        collectionPath: FirestoreCollections.workshops,
        docId: workshopId,
        fields: {
          'approvalStatus': FirestoreEnumCodec.encodeApprovalStatus(approvalStatus),
          'isVerified': isVerified,
        },
        serverTimestampFields: const ['updatedAt'],
      );
      _changeEvents.add(workshopId);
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

  /// Deletes a workshop document. Restricted to Admin accounts in `firestore.rules`.
  Future<FirestoreResult<void>> deleteWorkshop(String workshopId) async {
    final path = FirestoreCollections.workshopPath(workshopId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(workshopId, label: 'Workshop ID');
      await _cloud.deleteDocumentStrict(FirestoreCollections.workshops, workshopId);
      _changeEvents.add(workshopId);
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
