import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:math';
import 'package:flutter/services.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../utils/platform_bridge.dart';

enum CloudSyncStatus { idle, syncing, live, offline, error }

class CloudPhoneCodeResult {
  final bool success;
  final String? sessionInfo;
  final String? errorMessage;

  const CloudPhoneCodeResult({
    required this.success,
    this.sessionInfo,
    this.errorMessage,
  });
}

class CloudAuthResult {
  final bool success;
  final String? uid;
  final String? idToken;
  final String? refreshToken;
  final String? email;
  final String? errorMessage;

  const CloudAuthResult({
    required this.success,
    this.uid,
    this.idToken,
    this.refreshToken,
    this.email,
    this.errorMessage,
  });
}

class FirestoreRestException implements Exception {
  final int statusCode;
  final String code;
  final String message;
  final String? path;

  const FirestoreRestException({
    required this.statusCode,
    required this.code,
    required this.message,
    this.path,
  });

  @override
  String toString() => 'FirestoreRestException($statusCode/$code): $message${path != null ? ' [$path]' : ''}';
}

class FirestoreQueryFilter {
  final String field;
  final String op;
  final dynamic value;

  const FirestoreQueryFilter({
    required this.field,
    this.op = 'EQUAL',
    required this.value,
  });
}

class FirestoreBatchWrite {
  final String collectionPath;
  final String docId;
  final Map<String, dynamic> fields;
  final List<String> serverTimestampFields;
  final List<String>? updateMaskPaths;
  final bool requireExists;

  const FirestoreBatchWrite({
    required this.collectionPath,
    required this.docId,
    required this.fields,
    this.serverTimestampFields = const ['updatedAt'],
    this.updateMaskPaths,
    this.requireExists = false,
  });
}

/// Cloud Firestore and Firebase Auth REST client targeting `nandhiapp-prod-db`
/// in project `kenvira-nandhiapp`.
class CloudFirestoreService {
  static final CloudFirestoreService instance = CloudFirestoreService._internal();
  CloudFirestoreService._internal();

  static const String defaultProjectId = 'kenvira-nandhiapp';
  static const String defaultDatabaseId = 'nandhiapp-prod-db';

  static const _kIdTokenKey = 'cloud_fb_id_token';
  static const _kRefreshTokenKey = 'cloud_fb_refresh_token';
  static const _kUidKey = 'cloud_fb_uid';
  static const _kEmailKey = 'cloud_fb_email';
  static const _kTokenExpiryKey = 'cloud_fb_token_expiry_ms';
  static const _kPendingQueueKey = 'cloud_pending_write_queue_v1';

  static const _kAutoIdChars =
      'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';

  String _projectId = defaultProjectId;
  String _databaseId = defaultDatabaseId;
  String _apiKey = '';
  String _webClientId = '';
  String _iosClientId = '';
  String _storageBucket = '';
  String _recaptchaSiteKey = '';
  String _mapsApiKey = '';
  String _razorpayKeyId = 'rzp_live_Ts2lnXmuwbsBHn';
  bool _configLoaded = false;

  String? _idToken;
  String? _refreshToken;
  String? _firebaseUid;
  String? _userEmail;
  int _tokenExpiryMs = 0;

  CloudSyncStatus _status = CloudSyncStatus.idle;
  String? _lastError;
  DateTime? _lastSyncedAt;
  final List<Map<String, dynamic>> _pendingWrites = [];
  SharedPreferences? _prefs;

  // Firebase ID / refresh tokens are credentials: keep them in the Android Keystore / iOS Keychain,
  // never in plain SharedPreferences / UserDefaults.
  static const FlutterSecureStorage _secure = FlutterSecureStorage(
    iOptions: IOSOptions(accessibility: KeychainAccessibility.first_unlock_this_device),
  );

  Future<String?> _readSecret(String key) async {
    try {
      final value = await _secure.read(key: key);
      if (value != null && value.isNotEmpty) return value;
    } catch (_) {}
    // One-time migration of sessions saved by older versions in plain storage.
    final legacy = _prefs?.getString(key);
    if (legacy != null && legacy.isNotEmpty) {
      await _writeSecret(key, legacy);
      await _prefs?.remove(key);
      return legacy;
    }
    return null;
  }

  Future<void> _writeSecret(String key, String value) async {
    try {
      await _secure.write(key: key, value: value);
    } catch (_) {}
  }

  Future<void> _deleteSecret(String key) async {
    try {
      await _secure.delete(key: key);
    } catch (_) {}
  }
  final HttpClient _http = HttpClient()..connectionTimeout = const Duration(seconds: 12);
  final Random _random = Random.secure();

  String get projectId => _projectId;
  String get databaseId => _databaseId;
  String get storageBucket => _storageBucket;
  String get recaptchaSiteKey => _recaptchaSiteKey;
  String get mapsApiKey => _mapsApiKey;
  String get razorpayKeyId => _razorpayKeyId;
  bool get isConfigured => _configLoaded && _projectId.isNotEmpty && _apiKey.isNotEmpty;
  bool get hasAuthToken => _idToken != null && _idToken!.isNotEmpty;
  String? get firebaseUid => _firebaseUid;
  String? get userEmail => _userEmail;
  CloudSyncStatus get status => _status;
  String? get lastError => _lastError;
  DateTime? get lastSyncedAt => _lastSyncedAt;
  int get pendingWriteCount => _pendingWrites.length;

  String get _databaseRoot => 'projects/$_projectId/databases/$_databaseId';
  String get _firestoreBaseUrl => 'https://firestore.googleapis.com/v1/$_databaseRoot/documents';

  String generateDocumentId() {
    return List.generate(
      20,
      (_) => _kAutoIdChars[_random.nextInt(_kAutoIdChars.length)],
    ).join();
  }

  static bool _isStrictAllowlistCollection(String collection) {
    final normalized = collection.trim();
    if (normalized == 'users' ||
        normalized == 'workshops' ||
        normalized == 'services' ||
        normalized == 'carts') {
      return true;
    }
    return normalized.startsWith('workshops/') && normalized.endsWith('/services');
  }

  Future<void> initialize() async {
    _prefs ??= await SharedPreferences.getInstance();
    if (!_configLoaded) {
      try {
        final raw = await rootBundle.loadString('assets/firebase_config.json');
        final map = Map<String, dynamic>.from(jsonDecode(raw) as Map);
        _projectId = (map['projectId'] ?? defaultProjectId).toString().trim();
        _databaseId = (map['databaseId'] ?? defaultDatabaseId).toString().trim();
        _apiKey = (map['apiKey'] ?? '').toString().trim();
        _webClientId = (map['webClientId'] ?? '').toString().trim();
        _iosClientId = (map['iosClientId'] ?? '').toString().trim();
        _storageBucket = (map['storageBucket'] ?? '').toString().trim();
        _recaptchaSiteKey = (map['recaptchaSiteKey'] ?? '').toString().trim();
        _mapsApiKey = (map['mapsApiKey'] ?? '').toString().trim();
        final rzpKey = (map['razorpayKeyId'] ?? '').toString().trim();
        if (rzpKey.isNotEmpty) _razorpayKeyId = rzpKey;
        _configLoaded = _projectId.isNotEmpty && _apiKey.isNotEmpty;
      } catch (e) {
        _lastError = 'Firebase config load failed: $e';
        _configLoaded = false;
      }

      // Overlay native Android (firebase_applet_config.xml) or iOS (GoogleService-Info.plist) config if available
      try {
        final nativeCfg = await PlatformBridge.getFirebaseConfig();
        if (nativeCfg['projectId']?.isNotEmpty == true) {
          _projectId = nativeCfg['projectId']!;
        }
        if (nativeCfg['databaseId']?.isNotEmpty == true) {
          _databaseId = nativeCfg['databaseId']!;
        }
        if (nativeCfg['apiKey']?.isNotEmpty == true) {
          _apiKey = nativeCfg['apiKey']!;
        }
        if (nativeCfg['storageBucket']?.isNotEmpty == true) {
          _storageBucket = nativeCfg['storageBucket']!;
        }
        if (nativeCfg['recaptchaSiteKey']?.isNotEmpty == true) {
          _recaptchaSiteKey = nativeCfg['recaptchaSiteKey']!;
        }
        if (nativeCfg['mapsApiKey']?.isNotEmpty == true) {
          _mapsApiKey = nativeCfg['mapsApiKey']!;
        }
        if (_projectId.isNotEmpty && _apiKey.isNotEmpty) {
          _configLoaded = true;
        }
      } catch (_) {}
    }

    _idToken = await _readSecret(_kIdTokenKey);
    _refreshToken = await _readSecret(_kRefreshTokenKey);
    _firebaseUid = _prefs?.getString(_kUidKey);
    _userEmail = _prefs?.getString(_kEmailKey);
    _tokenExpiryMs = _prefs?.getInt(_kTokenExpiryKey) ?? 0;

    final rawQueue = _prefs?.getString(_kPendingQueueKey);
    if (rawQueue != null && rawQueue.isNotEmpty) {
      try {
        final list = jsonDecode(rawQueue) as List;
        _pendingWrites
          ..clear()
          ..addAll(list.map((e) => Map<String, dynamic>.from(e as Map)));
      } catch (_) {}
    }

    if (_refreshToken != null && _refreshToken!.isNotEmpty) {
      await ensureFreshToken();
    }
  }

  void _savePendingQueue() {
    try {
      _prefs?.setString(_kPendingQueueKey, jsonEncode(_pendingWrites));
    } catch (_) {}
  }

  Future<void> _saveAuthSession({
    required String uid,
    required String idToken,
    required String refreshToken,
    required int expiresInSeconds,
    String? email,
  }) async {
    _firebaseUid = uid;
    _idToken = idToken;
    _refreshToken = refreshToken;
    if (email != null && email.trim().isNotEmpty) {
      _userEmail = email.trim();
      await _prefs?.setString(_kEmailKey, _userEmail!);
    }
    _tokenExpiryMs =
        DateTime.now().millisecondsSinceEpoch + ((expiresInSeconds - 120).clamp(60, 3500) * 1000);
    await _prefs?.setString(_kUidKey, uid);
    await _writeSecret(_kIdTokenKey, idToken);
    await _writeSecret(_kRefreshTokenKey, refreshToken);
    await _prefs?.setInt(_kTokenExpiryKey, _tokenExpiryMs);
  }

  Future<void> clearAuthSession() async {
    _firebaseUid = null;
    _userEmail = null;
    _idToken = null;
    _refreshToken = null;
    _tokenExpiryMs = 0;
    await _prefs?.remove(_kUidKey);
    await _prefs?.remove(_kEmailKey);
    await _deleteSecret(_kIdTokenKey);
    await _deleteSecret(_kRefreshTokenKey);
    await _prefs?.remove(_kIdTokenKey);
    await _prefs?.remove(_kRefreshTokenKey);
    await _prefs?.remove(_kTokenExpiryKey);
  }

  // Firebase Auth REST API

  /// Signs into Firebase Auth using a Google OAuth ID token (Credential Manager / Google Sign-In)
  /// across both Flutter Android and Flutter iOS.
  Future<CloudAuthResult> signInWithGoogleIdToken(String googleIdToken) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      return const CloudAuthResult(success: false, errorMessage: 'Cloud config missing');
    }
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=$_apiKey',
      );
      final resp = await _sendJson('POST', uri, {
        'postBody': 'id_token=${Uri.encodeQueryComponent(googleIdToken)}&providerId=google.com',
        'requestUri': 'http://localhost',
        'returnIdpCredential': true,
        'returnSecureToken': true,
      });
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final data = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
        final uid = (data['localId'] ?? '').toString();
        final token = (data['idToken'] ?? '').toString();
        final refresh = (data['refreshToken'] ?? '').toString();
        final resolvedEmail = (data['email'] ?? '').toString();
        final exp = int.tryParse((data['expiresIn'] ?? '3600').toString()) ?? 3600;
        await _saveAuthSession(
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          expiresInSeconds: exp,
          email: resolvedEmail,
        );
        return CloudAuthResult(
          success: true,
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          email: resolvedEmail,
        );
      }
      final errBody = _extractErrorMessage(resp.body);
      return CloudAuthResult(success: false, errorMessage: errBody);
    } catch (e) {
      return CloudAuthResult(success: false, errorMessage: e.toString());
    }
  }

  /// OAuth web client ID (audience for Google ID tokens) from assets/firebase_config.json.
  String get webClientId => _webClientId;

  /// OAuth iOS client ID from assets/firebase_config.json.
  String get iosClientId => _iosClientId;

  /// Signs into Firebase Auth using a Sign in with Apple identity token and the raw nonce used to request it.
  Future<CloudAuthResult> signInWithAppleIdToken(String appleIdToken, String rawNonce) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      return const CloudAuthResult(success: false, errorMessage: 'Cloud config missing');
    }
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=$_apiKey',
      );
      final resp = await _sendJson('POST', uri, {
        'postBody':
            'id_token=${Uri.encodeQueryComponent(appleIdToken)}&providerId=apple.com&nonce=${Uri.encodeQueryComponent(rawNonce)}',
        'requestUri': 'http://localhost',
        'returnIdpCredential': true,
        'returnSecureToken': true,
      });
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final data = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
        final uid = (data['localId'] ?? '').toString();
        final token = (data['idToken'] ?? '').toString();
        final refresh = (data['refreshToken'] ?? '').toString();
        final resolvedEmail = (data['email'] ?? '').toString();
        final exp = int.tryParse((data['expiresIn'] ?? '3600').toString()) ?? 3600;
        await _saveAuthSession(
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          expiresInSeconds: exp,
          email: resolvedEmail,
        );
        return CloudAuthResult(
          success: true,
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          email: resolvedEmail,
        );
      }
      return CloudAuthResult(success: false, errorMessage: _extractErrorMessage(resp.body));
    } catch (e) {
      return CloudAuthResult(success: false, errorMessage: e.toString());
    }
  }

  Future<CloudAuthResult> signInWithEmailPassword(String email, String password) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      return const CloudAuthResult(success: false, errorMessage: 'Cloud config missing');
    }
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=$_apiKey',
      );
      final resp = await _sendJson('POST', uri, {
        'email': email.trim(),
        'password': password,
        'returnSecureToken': true,
      });
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final data = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
        final uid = (data['localId'] ?? '').toString();
        final token = (data['idToken'] ?? '').toString();
        final refresh = (data['refreshToken'] ?? '').toString();
        final resolvedEmail = (data['email'] ?? email).toString();
        final exp = int.tryParse((data['expiresIn'] ?? '3600').toString()) ?? 3600;
        await _saveAuthSession(
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          expiresInSeconds: exp,
          email: resolvedEmail,
        );
        return CloudAuthResult(
          success: true,
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          email: resolvedEmail,
        );
      }
      final errBody = _extractErrorMessage(resp.body);
      return CloudAuthResult(success: false, errorMessage: errBody);
    } catch (e) {
      return CloudAuthResult(success: false, errorMessage: e.toString());
    }
  }

  Future<CloudAuthResult> signUpWithEmailPassword(String email, String password) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      return const CloudAuthResult(success: false, errorMessage: 'Cloud config missing');
    }
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$_apiKey',
      );
      final resp = await _sendJson('POST', uri, {
        'email': email.trim(),
        'password': password,
        'returnSecureToken': true,
      });
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final data = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
        final uid = (data['localId'] ?? '').toString();
        final token = (data['idToken'] ?? '').toString();
        final refresh = (data['refreshToken'] ?? '').toString();
        final resolvedEmail = (data['email'] ?? email).toString();
        final exp = int.tryParse((data['expiresIn'] ?? '3600').toString()) ?? 3600;
        await _saveAuthSession(
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          expiresInSeconds: exp,
          email: resolvedEmail,
        );
        return CloudAuthResult(
          success: true,
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          email: resolvedEmail,
        );
      }
      return await _handleAuthPasswordResult(resp, email);
    } catch (e) {
      return CloudAuthResult(success: false, errorMessage: e.toString());
    }
  }

  Future<CloudAuthResult> _handleAuthPasswordResult(_HttpResult resp, String fallbackEmail) async {
    if (resp.statusCode >= 200 && resp.statusCode < 300) {
      final data = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
      final uid = (data['localId'] ?? _firebaseUid ?? '').toString();
      final token = (data['idToken'] ?? '').toString();
      final refresh = (data['refreshToken'] ?? _refreshToken ?? '').toString();
      final resolvedEmail = (data['email'] ?? fallbackEmail).toString();
      final exp = int.tryParse((data['expiresIn'] ?? '3600').toString()) ?? 3600;
      if (token.isNotEmpty) {
        await _saveAuthSession(
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          expiresInSeconds: exp,
          email: resolvedEmail,
        );
      }
      return CloudAuthResult(
        success: true,
        uid: uid,
        idToken: token,
        refreshToken: refresh,
        email: resolvedEmail,
      );
    }
    return CloudAuthResult(success: false, errorMessage: _extractErrorMessage(resp.body));
  }

  /// Changes the authenticated user's password in Firebase Cloud Auth (`accounts:update`)
  /// and syncs via `updateAccountPassword` Cloud Function so it works across all devices.
  Future<CloudAuthResult> changePasswordWithRest({
    String currentPassword = '',
    required String newPassword,
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      return const CloudAuthResult(success: false, errorMessage: 'Cloud config missing');
    }
    if (newPassword.length < 6) {
      return const CloudAuthResult(
        success: false,
        errorMessage: 'New password must be at least 6 characters.',
      );
    }
    await ensureFreshToken();
    if (!hasAuthToken) {
      return const CloudAuthResult(
        success: false,
        errorMessage: 'Please sign in with a live cloud account to change your password.',
      );
    }

    try {
      final email = (_userEmail ?? '').trim();
      if (currentPassword.isNotEmpty && email.isNotEmpty && !email.endsWith('@nandhiapp.co.in')) {
        final reauth = await signInWithEmailPassword(email, currentPassword);
        if (!reauth.success) {
          return CloudAuthResult(
            success: false,
            errorMessage: reauth.errorMessage ?? 'Current password is incorrect.',
          );
        }
      }

      var restOk = false;
      String? restErr;
      try {
        final uri = Uri.parse('https://identitytoolkit.googleapis.com/v1/accounts:update?key=$_apiKey');
        final resp = await _sendJson('POST', uri, {
          'idToken': _idToken,
          'password': newPassword,
          'returnSecureToken': true,
        });
        final parsed = await _handleAuthPasswordResult(resp, email);
        if (parsed.success) {
          restOk = true;
        } else {
          restErr = parsed.errorMessage;
        }
      } catch (e) {
        restErr = e.toString();
      }

      final fnRes = await callCloudFunctionDetailed(
        'updateAccountPassword',
        data: {'newPassword': newPassword},
      );
      if (fnRes.success || restOk) {
        return CloudAuthResult(
          success: true,
          uid: _firebaseUid,
          idToken: _idToken,
          refreshToken: _refreshToken,
          email: email,
        );
      }
      return CloudAuthResult(
        success: false,
        errorMessage: fnRes.error ?? restErr ?? 'Unable to update password on cloud.',
      );
    } catch (e) {
      return CloudAuthResult(success: false, errorMessage: e.toString());
    }
  }

  Future<bool> sendPasswordResetEmail(String email) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) return false;
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/accounts:sendOobCode?key=$_apiKey',
      );
      final resp = await _sendJson('POST', uri, {
        'requestType': 'PASSWORD_RESET',
        'email': email.trim(),
      });
      return resp.statusCode >= 200 && resp.statusCode < 300;
    } catch (_) {
      return false;
    }
  }

  Future<String?> fetchPhoneRecaptchaSiteKey() async {
    if (!isConfigured) await initialize();
    if (!isConfigured) return null;
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/recaptchaParams?key=$_apiKey',
      );
      final resp = await _sendJson('GET', uri, null);
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final data = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
        final key = (data['recaptchaSiteKey'] ?? '').toString().trim();
        if (key.isNotEmpty) return key;
      }
    } catch (_) {}
    return _recaptchaSiteKey.isNotEmpty ? _recaptchaSiteKey : null;
  }

  Future<String?> requestPhoneRecaptchaToken() async {
    final siteKey = await fetchPhoneRecaptchaSiteKey();
    if (siteKey == null || siteKey.isEmpty) return null;
    return PlatformBridge.verifyPhoneRecaptcha(
      siteKey: siteKey,
      authDomain: '$_projectId.firebaseapp.com',
    );
  }

  Future<CloudPhoneCodeResult> sendPhoneVerificationCode({
    required String phoneE164,
    required String recaptchaToken,
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      return const CloudPhoneCodeResult(success: false, errorMessage: 'Cloud config missing');
    }
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/accounts:sendVerificationCode?key=$_apiKey',
      );
      final resp = await _sendJson('POST', uri, {
        'phoneNumber': phoneE164.trim(),
        'recaptchaToken': recaptchaToken.trim(),
      });
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final data = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
        final sessionInfo = (data['sessionInfo'] ?? '').toString().trim();
        if (sessionInfo.isNotEmpty) {
          return CloudPhoneCodeResult(success: true, sessionInfo: sessionInfo);
        }
        return const CloudPhoneCodeResult(
          success: false,
          errorMessage: 'Firebase did not return a verification session.',
        );
      }
      return CloudPhoneCodeResult(success: false, errorMessage: _extractErrorMessage(resp.body));
    } catch (e) {
      return CloudPhoneCodeResult(success: false, errorMessage: e.toString());
    }
  }

  Future<CloudAuthResult> verifyPhoneOtpCode({
    required String sessionInfo,
    required String otpCode,
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      return const CloudAuthResult(success: false, errorMessage: 'Cloud config missing');
    }
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/accounts:signInWithPhoneNumber?key=$_apiKey',
      );
      final resp = await _sendJson('POST', uri, {
        'sessionInfo': sessionInfo.trim(),
        'code': otpCode.trim(),
      });
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final data = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
        final uid = (data['localId'] ?? '').toString();
        final token = (data['idToken'] ?? '').toString();
        final refresh = (data['refreshToken'] ?? '').toString();
        final phone = (data['phoneNumber'] ?? '').toString();
        final exp = int.tryParse((data['expiresIn'] ?? '3600').toString()) ?? 3600;
        await _saveAuthSession(
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          expiresInSeconds: exp,
          email: phone.isNotEmpty ? '${phone.replaceAll('+', '')}@nandhiapp.co.in' : null,
        );
        return CloudAuthResult(
          success: true,
          uid: uid,
          idToken: token,
          refreshToken: refresh,
          email: phone,
        );
      }
      return CloudAuthResult(success: false, errorMessage: _extractErrorMessage(resp.body));
    } catch (e) {
      return CloudAuthResult(success: false, errorMessage: e.toString());
    }
  }

  /// Exchanges a Firebase Custom Token (minted by Cloud Functions) for a full
  /// Firebase Auth session (`idToken`, `refreshToken`, and canonical `uid`).
  Future<CloudAuthResult> signInWithCustomToken(
    String customToken, {
    String? expectedUid,
    String? email,
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      return const CloudAuthResult(success: false, errorMessage: 'Cloud config missing');
    }
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/accounts:signInWithCustomToken?key=$_apiKey',
      );
      final resp = await _sendJson('POST', uri, {
        'token': customToken.trim(),
        'returnSecureToken': true,
      });
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final data = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
        final token = (data['idToken'] ?? '').toString();
        final refresh = (data['refreshToken'] ?? '').toString();
        final exp = int.tryParse((data['expiresIn'] ?? '3600').toString()) ?? 3600;
        var resolvedUid = (data['localId'] ?? '').toString().trim();
        if (resolvedUid.isEmpty && token.isNotEmpty) {
          resolvedUid = _decodeUidFromJwt(token);
        }
        if (resolvedUid.isEmpty) {
          resolvedUid = (expectedUid ?? '').trim();
        }
        if (resolvedUid.isNotEmpty && token.isNotEmpty) {
          await _saveAuthSession(
            uid: resolvedUid,
            idToken: token,
            refreshToken: refresh,
            expiresInSeconds: exp,
            email: email,
          );
          return CloudAuthResult(
            success: true,
            uid: resolvedUid,
            idToken: token,
            refreshToken: refresh,
            email: email,
          );
        }
      }
      return CloudAuthResult(success: false, errorMessage: _extractErrorMessage(resp.body));
    } catch (e) {
      return CloudAuthResult(success: false, errorMessage: e.toString());
    }
  }

  String _decodeUidFromJwt(String jwt) {
    try {
      final parts = jwt.split('.');
      if (parts.length < 2) return '';
      final normalized = base64Url.normalize(parts[1]);
      final jsonStr = utf8.decode(base64Url.decode(normalized));
      final payload = jsonDecode(jsonStr) as Map;
      return (payload['user_id'] ?? payload['sub'] ?? '').toString().trim();
    } catch (_) {
      return '';
    }
  }

  Future<({bool success, Map<String, dynamic>? data, String? error})> callCloudFunctionDetailed(
    String functionName, {
    Map<String, dynamic> data = const {},
    String region = 'us-central1',
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) return (success: false, data: null, error: 'Firebase configuration missing');
    await ensureFreshToken();
    final uris = <Uri>[
      Uri.parse('https://$region-$_projectId.cloudfunctions.net/$functionName'),
      Uri.parse('https://${functionName.toLowerCase()}-3flo66wkia-uc.a.run.app'),
    ];
    String? lastErr;
    for (final uri in uris) {
      try {
        final resp = await _sendJson(
          'POST',
          uri,
          {'data': data},
          includeAuth: true,
        );
        if (resp.statusCode >= 200 && resp.statusCode < 300) {
          final decoded = jsonDecode(resp.body);
          if (decoded is Map) {
            final res = decoded['result'] ?? decoded['data'] ?? decoded;
            if (res is Map) {
              return (success: true, data: Map<String, dynamic>.from(res), error: null);
            }
          }
          return (success: true, data: const <String, dynamic>{}, error: null);
        }
        if (resp.statusCode == 404) continue;
        lastErr = _extractErrorMessage(resp.body);
        _lastError = 'Function $functionName (${resp.statusCode}): $lastErr';
        return (success: false, data: null, error: lastErr);
      } catch (e) {
        lastErr = e.toString();
        _lastError = lastErr;
      }
    }
    return (success: false, data: null, error: lastErr ?? 'Function $functionName failed');
  }

  /// Calls a Firebase HTTPS Callable Cloud Function (`onCall` v2) authenticated
  /// with the current Firebase ID Token, returning the unwrapped `result` map.
  Future<Map<String, dynamic>?> callCloudFunction(
    String functionName, {
    Map<String, dynamic> data = const {},
    String region = 'us-central1',
  }) async {
    final res = await callCloudFunctionDetailed(functionName, data: data, region: region);
    return res.data;
  }

  /// Queries Firebase Identity Toolkit `accounts:lookup` for the currently signed-in user's
  /// canonical Firebase Auth record (returning `email`, `phoneNumber`, `displayName`, `localId`).
  Future<Map<String, dynamic>?> fetchAuthUserProfile() async {
    if (!isConfigured) await initialize();
    if (!isConfigured || !hasAuthToken) return null;
    await ensureFreshToken();
    try {
      final uri = Uri.parse(
        'https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=$_apiKey',
      );
      final resp = await _sendJson('POST', uri, {'idToken': _idToken});
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final decoded = jsonDecode(resp.body);
        final users = decoded is Map ? (decoded['users'] as List?) : null;
        if (users != null && users.isNotEmpty && users.first is Map) {
          return Map<String, dynamic>.from(users.first as Map);
        }
      }
    } catch (_) {}
    return null;
  }

  Future<bool> ensureFreshToken() async {
    if (_refreshToken == null || _refreshToken!.isEmpty) return hasAuthToken;
    if (_idToken != null && DateTime.now().millisecondsSinceEpoch < _tokenExpiryMs) {
      return true;
    }
    try {
      final uri = Uri.parse('https://securetoken.googleapis.com/v1/token?key=$_apiKey');
      final req = await _http.postUrl(uri);
      req.headers.contentType = ContentType('application', 'x-www-form-urlencoded');
      req.write('grant_type=refresh_token&refresh_token=${Uri.encodeQueryComponent(_refreshToken!)}');
      final res = await req.close();
      final body = await res.transform(utf8.decoder).join();
      if (res.statusCode >= 200 && res.statusCode < 300) {
        final data = Map<String, dynamic>.from(jsonDecode(body) as Map);
        final token = (data['id_token'] ?? '').toString();
        final refresh = (data['refresh_token'] ?? _refreshToken!).toString();
        final uid = (data['user_id'] ?? _firebaseUid ?? '').toString();
        final exp = int.tryParse((data['expires_in'] ?? '3600').toString()) ?? 3600;
        if (token.isNotEmpty) {
          await _saveAuthSession(
            uid: uid,
            idToken: token,
            refreshToken: refresh,
            expiresInSeconds: exp,
          );
          return true;
        }
      }
    } catch (_) {}
    return hasAuthToken;
  }

  // Firestore REST CRUD (:commit & :runQuery)

  /// Creates or replaces a document atomically with genuine Firestore server timestamps
  /// (`REQUEST_TIME` transforms), ensuring `createdAt`/`updatedAt` satisfy `firestore.rules`.
  Future<void> createDocumentStrict({
    required String collectionPath,
    required String docId,
    required Map<String, dynamic> fields,
    List<String> serverTimestampFields = const ['createdAt', 'updatedAt'],
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      throw const FirestoreRestException(
        statusCode: 0,
        code: 'UNCONFIGURED',
        message: 'Firebase configuration is not loaded.',
      );
    }
    await ensureFreshToken();

    final fullPath = '$collectionPath/$docId';
    final documentName = '$_databaseRoot/documents/$fullPath';
    final write = <String, dynamic>{
      'update': {
        'name': documentName,
        'fields': encodeFirestoreFields(fields),
      },
      if (serverTimestampFields.isNotEmpty)
        'updateTransforms': serverTimestampFields
            .map((field) => {
                  'fieldPath': field,
                  'setToServerValue': 'REQUEST_TIME',
                })
            .toList(),
    };

    final uri = Uri.parse('$_firestoreBaseUrl:commit?key=$_apiKey');
    final resp = await _sendJson('POST', uri, {'writes': [write]}, includeAuth: true);
    if (resp.statusCode >= 200 && resp.statusCode < 300) {
      _status = CloudSyncStatus.live;
      _lastSyncedAt = DateTime.now();
      _lastError = null;
      return;
    }
    throw _toRestException(resp, fullPath);
  }

  /// Executes multiple document writes atomically in a single `:commit` batch
  /// with server `REQUEST_TIME` transforms.
  Future<void> commitBatchStrict(
    List<FirestoreBatchWrite> batchWrites, {
    String? diagnosticPath,
  }) async {
    if (batchWrites.isEmpty) return;
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      throw const FirestoreRestException(
        statusCode: 0,
        code: 'UNCONFIGURED',
        message: 'Firebase configuration is not loaded.',
      );
    }
    await ensureFreshToken();

    final writes = batchWrites.map((bw) {
      final fullPath = '${bw.collectionPath}/${bw.docId}';
      final documentName = '$_databaseRoot/documents/$fullPath';
      return <String, dynamic>{
        'update': {
          'name': documentName,
          'fields': encodeFirestoreFields(bw.fields),
        },
        if (bw.updateMaskPaths != null && bw.updateMaskPaths!.isNotEmpty)
          'updateMask': {
            'fieldPaths': bw.updateMaskPaths,
          },
        if (bw.serverTimestampFields.isNotEmpty)
          'updateTransforms': bw.serverTimestampFields
              .map((field) => {
                    'fieldPath': field,
                    'setToServerValue': 'REQUEST_TIME',
                  })
              .toList(),
        if (bw.requireExists) 'currentDocument': {'exists': true},
      };
    }).toList();

    final pathLabel = diagnosticPath ??
        batchWrites.map((w) => '${w.collectionPath}/${w.docId}').join(',');
    final uri = Uri.parse('$_firestoreBaseUrl:commit?key=$_apiKey');
    final resp = await _sendJson('POST', uri, {'writes': writes}, includeAuth: true);
    if (resp.statusCode >= 200 && resp.statusCode < 300) {
      _status = CloudSyncStatus.live;
      _lastSyncedAt = DateTime.now();
      _lastError = null;
      return;
    }
    throw _toRestException(resp, pathLabel);
  }

  /// Partially updates an existing document via Firestore REST `:commit` with `updateMask`,
  /// preserving immutable fields (`createdAt`, `ownerUserId`, `workshopId`) and supporting
  /// atomic server timestamps and field deletions.
  Future<void> patchDocumentStrict({
    required String collectionPath,
    required String docId,
    required Map<String, dynamic> fields,
    List<String> serverTimestampFields = const ['updatedAt'],
    List<String> deleteFields = const [],
    bool requireExists = true,
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      throw const FirestoreRestException(
        statusCode: 0,
        code: 'UNCONFIGURED',
        message: 'Firebase configuration is not loaded.',
      );
    }
    await ensureFreshToken();

    final fullPath = '$collectionPath/$docId';
    final documentName = '$_databaseRoot/documents/$fullPath';
    final fieldPaths = <String>{
      ...fields.keys,
      ...deleteFields,
    }.toList();

    final write = <String, dynamic>{
      'update': {
        'name': documentName,
        'fields': encodeFirestoreFields(fields),
      },
      'updateMask': {
        'fieldPaths': fieldPaths,
      },
      if (serverTimestampFields.isNotEmpty)
        'updateTransforms': serverTimestampFields
            .map((field) => {
                  'fieldPath': field,
                  'setToServerValue': 'REQUEST_TIME',
                })
            .toList(),
      if (requireExists) 'currentDocument': {'exists': true},
    };

    final uri = Uri.parse('$_firestoreBaseUrl:commit?key=$_apiKey');
    final resp = await _sendJson('POST', uri, {'writes': [write]}, includeAuth: true);
    if (resp.statusCode >= 200 && resp.statusCode < 300) {
      _status = CloudSyncStatus.live;
      _lastSyncedAt = DateTime.now();
      _lastError = null;
      return;
    }
    throw _toRestException(resp, fullPath);
  }

  /// Fetches a single document, returning `null` if not found (404) and throwing
  /// [FirestoreRestException] on permission denial or server errors.
  Future<Map<String, dynamic>?> getDocumentStrict(String collectionPath, String docId) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      throw const FirestoreRestException(
        statusCode: 0,
        code: 'UNCONFIGURED',
        message: 'Firebase configuration is not loaded.',
      );
    }
    await ensureFreshToken();

    final fullPath = '$collectionPath/$docId';
    final safeId = Uri.encodeComponent(docId);
    final uri = Uri.parse('$_firestoreBaseUrl/$collectionPath/$safeId?key=$_apiKey');
    final resp = await _sendJson('GET', uri, null, includeAuth: true);
    if (resp.statusCode == 404) {
      return null;
    }
    if (resp.statusCode >= 200 && resp.statusCode < 300) {
      final doc = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
      final fields = (doc['fields'] as Map?) ?? const {};
      final map = decodeFirestoreFields(Map<String, dynamic>.from(fields));
      map['_documentId'] = docId;
      if (map['id'] == null || map['id'].toString().isEmpty) {
        map['id'] = docId;
      }
      _status = CloudSyncStatus.live;
      _lastSyncedAt = DateTime.now();
      _lastError = null;
      return map;
    }
    throw _toRestException(resp, fullPath);
  }

  /// Queries a collection or subcollection via Firestore REST `:runQuery` with optional
  /// equality filters and limit.
  Future<List<Map<String, dynamic>>> queryCollectionStrict(
    String collectionPath, {
    List<FirestoreQueryFilter> filters = const [],
    int limit = 100,
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      throw const FirestoreRestException(
        statusCode: 0,
        code: 'UNCONFIGURED',
        message: 'Firebase configuration is not loaded.',
      );
    }
    await ensureFreshToken();

    final segments = collectionPath.split('/').where((s) => s.isNotEmpty).toList();
    if (segments.isEmpty) return const [];
    final collectionId = segments.last;
    final parentSegments = segments.sublist(0, segments.length - 1);
    final parentUrl = parentSegments.isEmpty
        ? _firestoreBaseUrl
        : '$_firestoreBaseUrl/${parentSegments.join('/')}';

    final structuredQuery = <String, dynamic>{
      'from': [
        {'collectionId': collectionId}
      ],
      'limit': limit.clamp(1, 500),
    };

    if (filters.length == 1) {
      final f = filters.first;
      structuredQuery['where'] = {
        'fieldFilter': {
          'field': {'fieldPath': f.field},
          'op': f.op,
          'value': encodeFirestoreValue(f.value),
        }
      };
    } else if (filters.length > 1) {
      structuredQuery['where'] = {
        'compositeFilter': {
          'op': 'AND',
          'filters': filters
              .map((f) => {
                    'fieldFilter': {
                      'field': {'fieldPath': f.field},
                      'op': f.op,
                      'value': encodeFirestoreValue(f.value),
                    }
                  })
              .toList(),
        }
      };
    }

    final uri = Uri.parse('$parentUrl:runQuery?key=$_apiKey');
    final resp = await _sendJson(
      'POST',
      uri,
      {'structuredQuery': structuredQuery},
      includeAuth: true,
    );
    if (resp.statusCode >= 200 && resp.statusCode < 300) {
      final decoded = jsonDecode(resp.body);
      if (decoded is! List) return const [];
      final out = <Map<String, dynamic>>[];
      for (final row in decoded) {
        if (row is! Map || row['document'] is! Map) continue;
        final doc = Map<String, dynamic>.from(row['document'] as Map);
        final name = (doc['name'] ?? '').toString();
        final docId = name.contains('/') ? name.split('/').last : '';
        final fields = (doc['fields'] as Map?) ?? const {};
        final map = decodeFirestoreFields(Map<String, dynamic>.from(fields));
        map['_documentId'] = docId;
        if (docId.isNotEmpty && (map['id'] == null || map['id'].toString().isEmpty)) {
          map['id'] = docId;
        }
        out.add(map);
      }
      _status = CloudSyncStatus.live;
      _lastSyncedAt = DateTime.now();
      _lastError = null;
      return out;
    }
    throw _toRestException(resp, collectionPath);
  }

  /// Deletes a document strictly, throwing [FirestoreRestException] on permission denial.
  Future<void> deleteDocumentStrict(String collectionPath, String docId) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) {
      throw const FirestoreRestException(
        statusCode: 0,
        code: 'UNCONFIGURED',
        message: 'Firebase configuration is not loaded.',
      );
    }
    await ensureFreshToken();

    final fullPath = '$collectionPath/$docId';
    final safeId = Uri.encodeComponent(docId);
    final uri = Uri.parse('$_firestoreBaseUrl/$collectionPath/$safeId?key=$_apiKey');
    final resp = await _sendJson('DELETE', uri, null, includeAuth: true);
    if ((resp.statusCode >= 200 && resp.statusCode < 300) || resp.statusCode == 404) {
      _status = CloudSyncStatus.live;
      _lastSyncedAt = DateTime.now();
      _lastError = null;
      return;
    }
    throw _toRestException(resp, fullPath);
  }

  FirestoreRestException _toRestException(_HttpResult resp, String path) {
    String code = 'HTTP_${resp.statusCode}';
    String message = 'Firestore request failed (${resp.statusCode})';
    try {
      final decoded = jsonDecode(resp.body);
      final errObj = decoded is List && decoded.isNotEmpty && decoded.first is Map
          ? (decoded.first as Map)['error']
          : (decoded is Map ? decoded['error'] : null);
      if (errObj is Map) {
        code = (errObj['status'] ?? code).toString();
        message = (errObj['message'] ?? message).toString();
      }
    } catch (_) {}
    _lastError = '$code: $message';
    return FirestoreRestException(
      statusCode: resp.statusCode,
      code: code,
      message: message,
      path: path,
    );
  }

  // Repository sync & offline queue helpers

  Future<List<Map<String, dynamic>>?> listCollection(
    String collection, {
    int pageSize = 200,
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured) return null;
    await ensureFreshToken();
    try {
      final uri = Uri.parse('$_firestoreBaseUrl/$collection?pageSize=$pageSize&key=$_apiKey');
      final resp = await _sendJson('GET', uri, null, includeAuth: true);
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final decoded = jsonDecode(resp.body);
        if (decoded is! Map) return [];
        final docs = (decoded['documents'] as List?) ?? const [];
        final out = <Map<String, dynamic>>[];
        for (final doc in docs) {
          if (doc is! Map) continue;
          final name = (doc['name'] ?? '').toString();
          final docId = name.contains('/') ? name.split('/').last : '';
          final fields = (doc['fields'] as Map?) ?? const {};
          final map = decodeFirestoreFields(Map<String, dynamic>.from(fields));
          if (docId.isNotEmpty && (map['id'] == null || map['id'].toString().isEmpty)) {
            map['id'] = docId;
          }
          out.add(map);
        }
        _status = CloudSyncStatus.live;
        _lastSyncedAt = DateTime.now();
        _lastError = null;
        return out;
      }
      if (resp.statusCode == 404) return [];
      _lastError = 'Read $collection (${resp.statusCode})';
      return null;
    } on SocketException {
      _status = CloudSyncStatus.offline;
      return null;
    } catch (e) {
      _lastError = e.toString();
      return null;
    }
  }

  Future<Map<String, dynamic>?> getDocument(String collection, String docId) async {
    if (!isConfigured) await initialize();
    if (!isConfigured || docId.isEmpty) return null;
    await ensureFreshToken();
    try {
      final safeId = Uri.encodeComponent(docId);
      final uri = Uri.parse('$_firestoreBaseUrl/$collection/$safeId?key=$_apiKey');
      final resp = await _sendJson('GET', uri, null, includeAuth: true);
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        final doc = Map<String, dynamic>.from(jsonDecode(resp.body) as Map);
        final fields = (doc['fields'] as Map?) ?? const {};
        final map = decodeFirestoreFields(Map<String, dynamic>.from(fields));
        if (map['id'] == null || map['id'].toString().isEmpty) {
          map['id'] = docId;
        }
        _status = CloudSyncStatus.live;
        _lastSyncedAt = DateTime.now();
        return map;
      }
      return null;
    } on SocketException {
      _status = CloudSyncStatus.offline;
      return null;
    } catch (_) {
      return null;
    }
  }

  Future<bool> upsertDocument(
    String collection,
    String docId,
    Map<String, dynamic> data, {
    bool queueOnFailure = true,
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured || docId.isEmpty) return false;
    await ensureFreshToken();

    final payload = Map<String, dynamic>.from(data);
    payload.remove('_documentId');
    payload.remove('cloudUpdatedAtIso');

    if (_isStrictAllowlistCollection(collection)) {
      try {
        if (collection == 'users' || collection == 'workshops') {
          await patchDocumentStrict(
            collectionPath: collection,
            docId: docId,
            fields: payload,
            serverTimestampFields: const ['updatedAt'],
            requireExists: false,
          );
        } else {
          await createDocumentStrict(
            collectionPath: collection,
            docId: docId,
            fields: payload,
            serverTimestampFields: const ['updatedAt'],
          );
        }
        return true;
      } on SocketException {
        _status = CloudSyncStatus.offline;
        if (queueOnFailure) {
          _enqueueWrite('UPSERT', collection, docId, payload);
        }
        return false;
      } on FirestoreRestException catch (e) {
        if (e.statusCode >= 500 && queueOnFailure) {
          _enqueueWrite('UPSERT', collection, docId, payload);
        }
        return false;
      } catch (e) {
        _lastError = e.toString();
        if (queueOnFailure) {
          _enqueueWrite('UPSERT', collection, docId, payload);
        }
        return false;
      }
    }

    payload['id'] = docId;
    payload['cloudUpdatedAtIso'] = DateTime.now().toUtc().toIso8601String();

    try {
      final safeId = Uri.encodeComponent(docId);
      final uri = Uri.parse('$_firestoreBaseUrl/$collection/$safeId?key=$_apiKey');
      final body = {'fields': encodeFirestoreFields(payload)};
      final resp = await _sendJson('PATCH', uri, body, includeAuth: true);
      if (resp.statusCode >= 200 && resp.statusCode < 300) {
        _status = CloudSyncStatus.live;
        _lastSyncedAt = DateTime.now();
        _lastError = null;
        return true;
      }
      if (resp.statusCode >= 500 && queueOnFailure) {
        _enqueueWrite('UPSERT', collection, docId, payload);
      } else {
        _lastError = 'Write $collection/$docId (${resp.statusCode})';
      }
      return false;
    } on SocketException {
      _status = CloudSyncStatus.offline;
      if (queueOnFailure) {
        _enqueueWrite('UPSERT', collection, docId, payload);
      }
      return false;
    } catch (e) {
      _lastError = e.toString();
      if (queueOnFailure) {
        _enqueueWrite('UPSERT', collection, docId, payload);
      }
      return false;
    }
  }

  Future<bool> deleteDocument(
    String collection,
    String docId, {
    bool queueOnFailure = true,
  }) async {
    if (!isConfigured) await initialize();
    if (!isConfigured || docId.isEmpty) return false;
    await ensureFreshToken();
    try {
      final safeId = Uri.encodeComponent(docId);
      final uri = Uri.parse('$_firestoreBaseUrl/$collection/$safeId?key=$_apiKey');
      final resp = await _sendJson('DELETE', uri, null, includeAuth: true);
      if ((resp.statusCode >= 200 && resp.statusCode < 300) || resp.statusCode == 404) {
        _status = CloudSyncStatus.live;
        _lastSyncedAt = DateTime.now();
        return true;
      }
      if (resp.statusCode >= 500 && queueOnFailure) {
        _enqueueWrite('DELETE', collection, docId, null);
      }
      return false;
    } on SocketException {
      _status = CloudSyncStatus.offline;
      if (queueOnFailure) {
        _enqueueWrite('DELETE', collection, docId, null);
      }
      return false;
    } catch (_) {
      if (queueOnFailure) {
        _enqueueWrite('DELETE', collection, docId, null);
      }
      return false;
    }
  }

  void _enqueueWrite(String op, String collection, String docId, Map<String, dynamic>? data) {
    _pendingWrites.removeWhere((e) => e['collection'] == collection && e['docId'] == docId);
    _pendingWrites.add({
      'op': op,
      'collection': collection,
      'docId': docId,
      if (data != null) 'data': data,
    });
    if (_pendingWrites.length > 250) {
      _pendingWrites.removeRange(0, _pendingWrites.length - 250);
    }
    _savePendingQueue();
  }

  Future<int> flushPendingWrites() async {
    if (_pendingWrites.isEmpty || !isConfigured) return 0;
    final copy = List<Map<String, dynamic>>.from(_pendingWrites);
    var flushed = 0;
    for (final item in copy) {
      final op = item['op']?.toString() ?? 'UPSERT';
      final col = item['collection']?.toString() ?? '';
      final id = item['docId']?.toString() ?? '';
      if (col.isEmpty || id.isEmpty) continue;
      final ok = op == 'DELETE'
          ? await deleteDocument(col, id, queueOnFailure: false)
          : await upsertDocument(
              col,
              id,
              Map<String, dynamic>.from((item['data'] as Map?) ?? const {}),
              queueOnFailure: false,
            );
      if (ok) {
        _pendingWrites.removeWhere((e) => e['collection'] == col && e['docId'] == id && e['op'] == op);
        flushed++;
      }
    }
    _savePendingQueue();
    return flushed;
  }

  void setStatus(CloudSyncStatus newStatus) {
    _status = newStatus;
  }

  // Firestore REST value codec

  static Map<String, dynamic> encodeFirestoreFields(Map<String, dynamic> map) {
    final fields = <String, dynamic>{};
    map.forEach((k, v) {
      if (k.isNotEmpty) {
        fields[k] = encodeFirestoreValue(v);
      }
    });
    return fields;
  }

  static Map<String, dynamic> encodeFirestoreValue(dynamic value) {
    if (value == null) return {'nullValue': null};
    if (value is DateTime) return {'timestampValue': value.toUtc().toIso8601String()};
    if (value is bool) return {'booleanValue': value};
    if (value is int) return {'integerValue': value.toString()};
    if (value is double) {
      if (value.isNaN || value.isInfinite) return {'doubleValue': 0.0};
      return {'doubleValue': value};
    }
    if (value is String) return {'stringValue': value};
    if (value is List) {
      return {
        'arrayValue': {
          'values': value.map(encodeFirestoreValue).toList(),
        }
      };
    }
    if (value is Map) {
      final nested = <String, dynamic>{};
      value.forEach((k, v) {
        nested[k.toString()] = encodeFirestoreValue(v);
      });
      return {
        'mapValue': {'fields': nested}
      };
    }
    return {'stringValue': value.toString()};
  }

  static Map<String, dynamic> decodeFirestoreFields(Map<String, dynamic> fields) {
    final out = <String, dynamic>{};
    fields.forEach((k, v) {
      if (v is Map) {
        out[k] = decodeFirestoreValue(Map<String, dynamic>.from(v));
      }
    });
    return out;
  }

  static dynamic decodeFirestoreValue(Map<String, dynamic> v) {
    if (v.containsKey('nullValue')) return null;
    if (v.containsKey('booleanValue')) return v['booleanValue'] == true;
    if (v.containsKey('integerValue')) {
      final raw = v['integerValue'];
      return raw is int ? raw : int.tryParse(raw.toString()) ?? 0;
    }
    if (v.containsKey('doubleValue')) {
      final raw = v['doubleValue'];
      return raw is num ? raw.toDouble() : double.tryParse(raw.toString()) ?? 0.0;
    }
    if (v.containsKey('stringValue')) return v['stringValue']?.toString() ?? '';
    if (v.containsKey('timestampValue')) return v['timestampValue']?.toString() ?? '';
    if (v.containsKey('arrayValue')) {
      final arr = v['arrayValue'];
      if (arr is Map && arr['values'] is List) {
        return (arr['values'] as List)
            .whereType<Map>()
            .map((e) => decodeFirestoreValue(Map<String, dynamic>.from(e)))
            .toList();
      }
      return <dynamic>[];
    }
    if (v.containsKey('mapValue')) {
      final mv = v['mapValue'];
      if (mv is Map && mv['fields'] is Map) {
        return decodeFirestoreFields(Map<String, dynamic>.from(mv['fields'] as Map));
      }
      return <String, dynamic>{};
    }
    return null;
  }

  // Low-level HTTP helper

  Future<_HttpResult> _sendJson(
    String method,
    Uri uri,
    Map<String, dynamic>? body, {
    bool includeAuth = false,
  }) async {
    final req = await _http.openUrl(method, uri);
    req.headers.set('Accept', 'application/json');
    if (includeAuth && _idToken != null && _idToken!.isNotEmpty) {
      req.headers.set('Authorization', 'Bearer $_idToken');
    }
    if (body != null) {
      req.headers.contentType = ContentType.json;
      req.add(utf8.encode(jsonEncode(body)));
    }
    final res = await req.close().timeout(const Duration(seconds: 14));
    final text = await res.transform(utf8.decoder).join();
    return _HttpResult(res.statusCode, text);
  }

  String _extractErrorMessage(String body) {
    try {
      final m = jsonDecode(body);
      final raw = m['error']?['message']?.toString() ?? 'Authentication failed';
      switch (raw) {
        case 'EMAIL_NOT_FOUND':
          return 'No cloud account found for this email.';
        case 'INVALID_PASSWORD':
        case 'INVALID_LOGIN_CREDENTIALS':
          return 'Invalid email or password.';
        case 'EMAIL_EXISTS':
          return 'An account with this email already exists.';
        case 'WEAK_PASSWORD':
          return 'Password should be at least 6 characters.';
        case 'INVALID_CODE':
          return 'Incorrect 6-digit OTP code. Please check and retry.';
        case 'SESSION_EXPIRED':
          return 'OTP verification session expired. Please request a new OTP.';
        case 'MISSING_CODE':
          return 'Please enter the 6-digit OTP code.';
        case 'CAPTCHA_CHECK_FAILED':
          return 'Google security verification failed. Please retry.';
        case 'TOO_MANY_ATTEMPTS_TRY_LATER':
        case 'QUOTA_EXCEEDED':
          return 'Too many SMS OTP requests. Please wait and try again.';
        case 'INVALID_PHONE_NUMBER':
          return 'Enter a valid mobile number with country code.';
        case 'OPERATION_NOT_ALLOWED':
          return 'Phone SMS sign-in is not enabled on Firebase Console.';
        default:
          return raw;
      }
    } catch (_) {
      return 'Cloud authentication request failed.';
    }
  }
}

class _HttpResult {
  final int statusCode;
  final String body;
  const _HttpResult(this.statusCode, this.body);
}
