import 'dart:convert';
import 'package:flutter/foundation.dart';
import '../cloud_firestore_service.dart';

enum FirestoreOperationType {
  create('create'),
  update('update'),
  delete('delete'),
  list('list'),
  get('get'),
  write('write');

  final String value;
  const FirestoreOperationType(this.value);
}

/// Result wrapper holding either parsed data or a structured Firestore error.
class FirestoreResult<T> {
  final T? data;
  final Object? error;
  final String? errorJson;

  const FirestoreResult._({this.data, this.error, this.errorJson});

  factory FirestoreResult.success(T data) => FirestoreResult._(data: data);

  factory FirestoreResult.failure(Object error, {String? errorJson}) =>
      FirestoreResult._(error: error, errorJson: errorJson);

  bool get isSuccess => error == null;
  bool get isFailure => error != null;

  T get requireData {
    if (isFailure) {
      throw StateError('FirestoreResult failed: $error');
    }
    return data as T;
  }
}

/// Logs a structured JSON payload for Firestore failures.
String handleFirestoreError(
  Object exception,
  FirestoreOperationType operationType,
  String? path, {
  String? userId,
  String? email,
  bool? emailVerified,
  CloudFirestoreService? cloudOverride,
}) {
  final cloud = cloudOverride ?? CloudFirestoreService.instance;
  final resolvedUid = userId ?? cloud.firebaseUid;
  final resolvedEmail = email ?? cloud.userEmail;
  final errorMessage = exception is FirestoreRestException
      ? '${exception.code}: ${exception.message}'
      : exception.toString();

  final payload = <String, dynamic>{
    'error': errorMessage,
    'operationType': operationType.value,
    'path': path,
    'authInfo': {
      'userId': resolvedUid,
      'email': resolvedEmail,
      'emailVerified': emailVerified,
      'databaseId': cloud.databaseId,
      'projectId': cloud.projectId,
    },
  };

  final jsonString = jsonEncode(payload);
  debugPrint('FirestoreError: $jsonString');
  return jsonString;
}
