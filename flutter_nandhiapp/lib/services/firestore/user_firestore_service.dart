import 'dart:async';
import '../cloud_firestore_service.dart';
import 'firestore_error_handler.dart';
import 'firestore_schemas.dart';

/// Firestore CRUD and real-time observation service for `/users/{userId}`
/// across both Flutter Android and Flutter iOS.
class UserFirestoreService {
  final CloudFirestoreService _cloud;
  final StreamController<String> _changeEvents = StreamController<String>.broadcast();

  UserFirestoreService({CloudFirestoreService? cloud})
      : _cloud = cloud ?? CloudFirestoreService.instance;

  String _requireUserId() {
    final uid = _cloud.firebaseUid;
    if (uid == null || uid.trim().isEmpty) {
      throw StateError('User must be signed in before accessing user profiles.');
    }
    return uid.trim();
  }

  Future<FirestoreResult<UserDocument>> createUser(
    UserDocument user, {
    String? userId,
  }) async {
    final targetUid =
        (userId != null && userId.trim().isNotEmpty) ? userId.trim() : (_cloud.firebaseUid ?? '');
    final path = FirestoreCollections.userPath(targetUid.isNotEmpty ? targetUid : 'unauthenticated');
    try {
      final signedInUid = _requireUserId();
      final effectiveUid =
          (userId != null && userId.trim().isNotEmpty) ? userId.trim() : signedInUid;
      FirestoreSchemaValidator.requireValidId(effectiveUid, label: 'User ID');
      FirestoreSchemaValidator.validateUser(user);

      await _cloud.createDocumentStrict(
        collectionPath: FirestoreCollections.users,
        docId: effectiveUid,
        fields: user.toCreateMap(effectiveUid),
        serverTimestampFields: const ['createdAt', 'updatedAt'],
      );
      _changeEvents.add(effectiveUid);
      return FirestoreResult.success(
        user.copyWith(documentId: effectiveUid, uid: effectiveUid),
      );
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

  Future<FirestoreResult<UserDocument?>> getUser(String userId) async {
    final path = FirestoreCollections.userPath(userId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(userId, label: 'User ID');
      final raw = await _cloud.getDocumentStrict(FirestoreCollections.users, userId);
      if (raw == null) return FirestoreResult.success(null);
      return FirestoreResult.success(
        UserDocument.fromFirestoreMap(raw, fallbackId: userId),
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

  Future<FirestoreResult<UserDocument?>> getCurrentUserProfile() async {
    final uid = _cloud.firebaseUid;
    if (uid == null || uid.trim().isEmpty) {
      return FirestoreResult.failure(StateError('User is not signed in.'));
    }
    return getUser(uid.trim());
  }

  /// Observes `/users/{userId}` with immediate emission, local-write push updates,
  /// and periodic background sync cleanly disposed on cancel.
  Stream<UserDocument?> observeUser(
    String userId, {
    Duration pollInterval = const Duration(seconds: 15),
  }) {
    late final StreamController<UserDocument?> controller;
    Timer? timer;
    StreamSubscription<String>? changeSub;

    Future<void> emitLatest() async {
      if (controller.isClosed) return;
      final res = await getUser(userId);
      if (controller.isClosed) return;
      if (res.isSuccess) {
        controller.add(res.data);
      } else {
        controller.addError(res.error!);
      }
    }

    controller = StreamController<UserDocument?>(
      onListen: () {
        unawaited(emitLatest());
        changeSub = _changeEvents.stream
            .where((changedId) => changedId == userId)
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

  /// Lists user profiles. Restricted to verified Admin accounts in `firestore.rules`.
  Future<FirestoreResult<List<UserDocument>>> listUsers({int limit = 100}) async {
    const path = FirestoreCollections.users;
    try {
      _requireUserId();
      final docs = await _cloud.queryCollectionStrict(
        FirestoreCollections.users,
        limit: limit.clamp(1, 500),
      );
      return FirestoreResult.success(
        docs.map((d) => UserDocument.fromFirestoreMap(d)).toList(),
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

  Future<FirestoreResult<void>> updateUser(
    String userId,
    UserProfileUpdateRequest request,
  ) async {
    final path = FirestoreCollections.userPath(userId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(userId, label: 'User ID');
      final updates = request.toUpdateMap();
      await _cloud.patchDocumentStrict(
        collectionPath: FirestoreCollections.users,
        docId: userId,
        fields: updates,
        serverTimestampFields: const ['updatedAt'],
      );
      _changeEvents.add(userId);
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

  /// Deletes a user profile document. Restricted to Admin accounts in `firestore.rules`.
  Future<FirestoreResult<void>> deleteUser(String userId) async {
    final path = FirestoreCollections.userPath(userId);
    try {
      _requireUserId();
      FirestoreSchemaValidator.requireValidId(userId, label: 'User ID');
      await _cloud.deleteDocumentStrict(FirestoreCollections.users, userId);
      _changeEvents.add(userId);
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
