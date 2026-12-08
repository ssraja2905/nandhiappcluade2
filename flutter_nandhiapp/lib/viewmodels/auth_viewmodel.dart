import 'package:flutter/foundation.dart';
import '../models/models.dart';
import '../repository/nandhi_repository.dart';
import '../services/cloud_firestore_service.dart';
import '../services/social_sign_in_service.dart';

class AuthViewModel extends ChangeNotifier {
  static const List<String> rootAdminEmails = [
    'ssraja2905@gmail.com',
    'nandhiapp@gmail.com',
    'support@nandhiapp.com',
  ];

  static bool isRootAdminEmail(String? email) =>
      rootAdminEmails.contains((email ?? '').trim().toLowerCase());

  final NandhiRepository _repo = NandhiRepository.instance;
  final CloudFirestoreService _cloud = CloudFirestoreService.instance;

  bool _isLoading = false;
  bool get isLoading => _isLoading;

  bool get isRootAdmin =>
      currentRole == UserRole.admin && isRootAdminEmail(currentUser?.email);

  List<Map<String, dynamic>> _adminAccounts = [];
  List<Map<String, dynamic>> get adminAccounts => List.unmodifiable(_adminAccounts);

  String? _pendingPhoneSessionInfo;
  String? _pendingPhoneE164;
  bool get hasPendingPhoneSession =>
      _pendingPhoneSessionInfo != null && _pendingPhoneSessionInfo!.isNotEmpty;

  String? _lastSubmittedWorkshopRef;
  String? get lastSubmittedWorkshopRef => _lastSubmittedWorkshopRef;
  String? _lastSubmittedWorkshopEmail;
  String? get lastSubmittedWorkshopEmail => _lastSubmittedWorkshopEmail;
  String? _lastSubmittedWorkshopName;
  String? get lastSubmittedWorkshopName => _lastSubmittedWorkshopName;

  void clearSubmittedWorkshopRef() {
    _lastSubmittedWorkshopRef = null;
    _lastSubmittedWorkshopEmail = null;
    _lastSubmittedWorkshopName = null;
    notifyListeners();
  }

  static String _generateVerificationRef() {
    final now = DateTime.now();
    final yyyy = now.year.toString().padLeft(4, '0');
    final mm = now.month.toString().padLeft(2, '0');
    final dd = now.day.toString().padLeft(2, '0');
    final suffix = (now.microsecondsSinceEpoch % 900000 + 100000).toString();
    return 'NWP-$yyyy$mm$dd-$suffix';
  }

  Future<String?> _checkRoleExclusivity({
    required String email,
    required String phone,
    required UserRole targetRole,
    required bool isSignUp,
  }) async {
    if (targetRole == UserRole.admin) return null;
    try {
      final res = await _cloud.callCloudFunction(
        'checkRoleExclusivity',
        data: {
          'email': email.trim().toLowerCase(),
          'phone': phone.trim(),
          'targetRole': _firestoreRoleString(targetRole),
          'mode': isSignUp ? 'SIGN_UP' : 'SIGN_IN',
        },
      );
      if (res != null && res['allowed'] == false) {
        return (res['reason'] ??
                'This email or mobile number is already registered under a different account type.')
            .toString();
      }
    } catch (_) {}
    return null;
  }

  String _firestoreRoleString(UserRole role) {
    return switch (role) {
      UserRole.admin => 'ADMIN',
      UserRole.workshopPartner => 'WORKSHOP_PARTNER',
      UserRole.customer => 'CUSTOMER',
    };
  }

  UserRole _parseUserRole(String? raw, UserRole fallback) {
    switch ((raw ?? '').trim().toUpperCase()) {
      case 'ADMIN':
        return UserRole.admin;
      case 'WORKSHOP_PARTNER':
      case 'PARTNER':
        return UserRole.workshopPartner;
      case 'CUSTOMER':
        return UserRole.customer;
      default:
        return fallback;
    }
  }

  AuthViewModel() {
    _repo.addListener(notifyListeners);
  }

  AuthSession get session => _repo.authSession;
  User? get currentUser => _repo.authSession.currentUser;
  bool get isAuthenticated => _repo.authSession.isAuthenticated;
  UserRole get currentRole => currentUser?.role ?? UserRole.customer;

  Future<String?> signInWithEmailAsync({
    required String email,
    required String password,
    required UserRole role,
    String? name,
  }) async {
    final cleanEmail = email.trim();
    if (!cleanEmail.contains('@') || !cleanEmail.contains('.')) {
      return 'Enter a valid email address.';
    }
    if (password.length < 4) {
      return 'Password must be at least 4 characters.';
    }

    _isLoading = true;
    notifyListeners();
    try {
      final cloudRes = await _cloud.signInWithEmailPassword(cleanEmail, password);
      if (!cloudRes.success || cloudRes.uid == null || cloudRes.uid!.isEmpty) {
        return cloudRes.errorMessage ?? 'Invalid email or password.';
      }
      final cloudUid = cloudRes.uid!;

      var resolvedRole = role;
      var resolvedName = (name != null && name.trim().isNotEmpty)
          ? name.trim()
          : (role == UserRole.workshopPartner
              ? 'Sri Nandhi Hub Partner'
              : (role == UserRole.admin ? 'Kenvira Platform Master' : cleanEmail.split('@').first));
      var resolvedPhone = '';
      String? resolvedWsId;
      Map<String, dynamic>? syncedWorkshopMap;

      if (role == UserRole.admin) {
        final verifyRes = await _cloud.callCloudFunctionDetailed('verifyAdminSession');
        var authorized = verifyRes.success && verifyRes.data?['authorized'] == true;
        if (verifyRes.success && verifyRes.data != null) {
          final vName = (verifyRes.data!['name'] ?? '').toString().trim();
          if (vName.isNotEmpty) resolvedName = vName;
          final vPhone = (verifyRes.data!['phone'] ?? '').toString().trim();
          if (vPhone.isNotEmpty) resolvedPhone = vPhone;
          final customToken = (verifyRes.data!['customToken'] ?? '').toString().trim();
          if (customToken.isNotEmpty) {
            await _cloud.signInWithCustomToken(
              customToken,
              expectedUid: cloudUid,
              email: cleanEmail,
            );
          }
        }
        if (!authorized && isRootAdminEmail(cleanEmail)) {
          authorized = true;
        }
        if (!authorized) {
          try {
            final adminAcc = await _cloud.getDocumentStrict('admin_accounts', cloudUid);
            if (adminAcc != null && adminAcc['isActive'] != false) {
              authorized = true;
              final aName = (adminAcc['name'] ?? '').toString().trim();
              if (aName.isNotEmpty) resolvedName = aName;
              final aPhone = (adminAcc['phone'] ?? '').toString().trim();
              if (aPhone.isNotEmpty) resolvedPhone = aPhone;
            }
          } catch (_) {}
        }
        if (!authorized) {
          try {
            final userDoc = await _cloud.getDocumentStrict('users', cloudUid);
            if (userDoc != null && userDoc['role']?.toString().toUpperCase() == 'ADMIN') {
              authorized = true;
            }
          } catch (_) {}
        }
        if (!authorized) {
          await _cloud.clearAuthSession();
          return verifyRes.error ??
              'Access denied. Only authorized NandhiApp owner, support, or approved Admin accounts can sign in.';
        }
        resolvedRole = UserRole.admin;
      } else {
        try {
          final existing = await _cloud.getDocumentStrict('users', cloudUid);
          if (existing != null) {
            final parsedDocRole = _parseUserRole(existing['role']?.toString(), resolvedRole);
            resolvedRole = (role == UserRole.customer && isRootAdminEmail(cleanEmail))
                ? UserRole.customer
                : parsedDocRole;
            if (role == UserRole.workshopPartner && resolvedRole == UserRole.customer) {
              await _cloud.clearAuthSession();
              return 'This account ($cleanEmail) is already registered as a Customer account. One account cannot be used for both Customer and Workshop Partner logins.';
            }
            if (role == UserRole.customer && resolvedRole == UserRole.workshopPartner) {
              await _cloud.clearAuthSession();
              return 'This account ($cleanEmail) is already registered as a Workshop Partner account. One account cannot be used for Customer login.';
            }
            final docName = (existing['name'] ?? '').toString().trim();
            if (docName.isNotEmpty) resolvedName = docName;
            final docPhone = (existing['phone'] ?? '').toString().trim();
            if (docPhone.isNotEmpty) resolvedPhone = docPhone;
            final docWs = (existing['workshopId'] ?? '').toString().trim();
            if (docWs.isNotEmpty) resolvedWsId = docWs;
          }
        } catch (_) {}
      }

      if (resolvedPhone.isEmpty) {
        try {
          final authProfile = await _cloud.fetchAuthUserProfile();
          final authPhone = (authProfile?['phoneNumber'] ?? '').toString().trim();
          if (authPhone.isNotEmpty) resolvedPhone = authPhone;
        } catch (_) {}
      }

      if (role == UserRole.workshopPartner || resolvedRole == UserRole.workshopPartner) {
        try {
          final partnerCall = await _cloud.callCloudFunctionDetailed(
            'ensureWorkshopPartnerProfile',
            data: {
              'name': resolvedName,
              if (resolvedPhone.isNotEmpty) 'phone': resolvedPhone,
              if (resolvedWsId != null && resolvedWsId.isNotEmpty) 'preferredWorkshopId': resolvedWsId,
            },
          );
          if (!partnerCall.success && (partnerCall.error ?? '').toLowerCase().contains('pending admin approval')) {
            await _cloud.clearAuthSession();
            return 'Your workshop partner registration is pending admin approval. You can sign in as a partner once NandhiApp approves it.';
          }
          final partnerRes = partnerCall.data;
          if (partnerRes != null) {
            resolvedRole = _parseUserRole(partnerRes['role']?.toString(), UserRole.workshopPartner);
            final fnWsId = (partnerRes['workshopId'] ?? '').toString().trim();
            if (fnWsId.isNotEmpty) resolvedWsId = fnWsId;
            final fnPhone = (partnerRes['phone'] ?? '').toString().trim();
            if (fnPhone.isNotEmpty && resolvedPhone.isEmpty) resolvedPhone = fnPhone;
            if (partnerRes['workshop'] is Map) {
              syncedWorkshopMap = Map<String, dynamic>.from(partnerRes['workshop'] as Map);
            }
            final customToken = (partnerRes['customToken'] ?? '').toString().trim();
            if (customToken.isNotEmpty) {
              await _cloud.signInWithCustomToken(
                customToken,
                expectedUid: cloudUid,
                email: cleanEmail,
              );
            }
          }
        } catch (_) {}
      }

      if (resolvedRole == UserRole.workshopPartner && (resolvedWsId == null || resolvedWsId.isEmpty)) {
        resolvedWsId = 'ws_1';
      }

      if (syncedWorkshopMap != null) {
        _repo.applyWorkshopFromCloudMap(syncedWorkshopMap);
      } else if (resolvedRole == UserRole.workshopPartner && resolvedWsId != null) {
        await _repo.hydratePartnerWorkshopFromCloud(
          resolvedWsId,
          ownerName: resolvedName,
          ownerEmail: cleanEmail,
          ownerPhone: resolvedPhone,
        );
      }

      _repo.signIn(
        name: resolvedName,
        email: cleanEmail,
        phone: resolvedPhone,
        role: resolvedRole,
        workshopId: resolvedWsId,
        provider: AuthProvider.emailPassword,
        customUserId: cloudUid,
      );
      return null;
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<String?> signUpWithEmailAsync({
    required String name,
    required String email,
    required String phone,
    required String password,
    required UserRole role,
    String? workshopName,
  }) async {
    if (role == UserRole.admin) {
      return 'Public Admin account creation is disabled. Please sign in with an authorized Admin account.';
    }
    if (name.trim().length < 2) return 'Enter your full name (min 2 characters).';
    final cleanEmail = email.trim();
    if (!cleanEmail.contains('@') || !cleanEmail.contains('.')) {
      return 'Enter a valid email address.';
    }
    final digits = phone.replaceAll(RegExp(r'[^0-9]'), '');
    if (digits.length < 10) return 'Enter a valid 10-digit mobile number.';
    if (password.length < 6) return 'Create a password with at least 6 characters.';

    _isLoading = true;
    notifyListeners();
    try {
      final lowerEmail = cleanEmail.toLowerCase();
      final e164Phone = '+91${digits.substring(digits.length - 10)}';

      final conflict = await _checkRoleExclusivity(
        email: lowerEmail,
        phone: e164Phone,
        targetRole: role,
        isSignUp: true,
      );
      if (conflict != null) return conflict;

      if (role == UserRole.workshopPartner) {
        final wsTitle = (workshopName ?? '').trim().isNotEmpty
            ? workshopName!.trim()
            : '${name.trim()} Workshop';
        String? refNumber;
        try {
          final regRes = await _cloud.callCloudFunction(
            'submitWorkshopRegistration',
            data: {
              'workshopName': wsTitle,
              'ownerName': name.trim(),
              'email': lowerEmail,
              'phone': e164Phone,
              'password': password,
              'authProvider': 'EMAIL_PASSWORD',
            },
          );
          if (regRes != null && regRes['referenceNumber'] != null) {
            refNumber = regRes['referenceNumber'].toString();
          }
        } catch (fnErr) {
          final errMsg = fnErr.toString().replaceFirst('Exception: ', '');
          if (errMsg.contains('already registered') ||
              errMsg.contains('already exists') ||
              errMsg.contains('cannot be used') ||
              errMsg.contains('under verification') ||
              errMsg.contains('Reference Number')) {
            return errMsg;
          }
          final generatedRef = _generateVerificationRef();
          try {
            await _cloud.createDocumentStrict(
              collectionPath: 'workshopRegistrations',
              docId: generatedRef,
              fields: <String, dynamic>{
                'referenceNumber': generatedRef,
                'workshopName': wsTitle,
                'ownerName': name.trim(),
                'email': lowerEmail,
                'phone': e164Phone,
                'authProvider': 'EMAIL_PASSWORD',
                'status': 'PENDING_VERIFICATION',
                'emailNotificationStatus': 'QUEUED',
              },
              serverTimestampFields: const ['createdAt', 'updatedAt'],
            );
            refNumber = generatedRef;
          } catch (fsErr) {
            return 'Failed to submit workshop verification request to Cloud Firestore: ${fsErr.toString().replaceFirst('Exception: ', '')}';
          }
        }
        if (refNumber != null && refNumber.isNotEmpty) {
          _lastSubmittedWorkshopRef = refNumber;
          _lastSubmittedWorkshopEmail = lowerEmail;
          _lastSubmittedWorkshopName = wsTitle;
          _repo.recordLocalWorkshopRegistration(
            WorkshopRegistrationRequest(
              referenceNumber: refNumber,
              workshopName: wsTitle,
              ownerName: name.trim(),
              email: lowerEmail,
              phone: e164Phone,
              authProvider: 'EMAIL_PASSWORD',
              status: ApprovalStatus.pending,
              emailNotificationStatus: 'QUEUED',
              createdAt: DateTime.now().toIso8601String(),
              updatedAt: DateTime.now().toIso8601String(),
            ),
          );
          notifyListeners();
          return null;
        }
        return 'Unable to submit workshop verification request. Please try again.';
      }

      final cloudRes = await _cloud.signUpWithEmailPassword(cleanEmail, password);
      if (!cloudRes.success || cloudRes.uid == null || cloudRes.uid!.isEmpty) {
        return cloudRes.errorMessage ?? 'Registration failed.';
      }
      final cloudUid = cloudRes.uid!;

      final safeRole = role == UserRole.admin ? UserRole.customer : role;
      final displayName = name.trim();
      String? wsId;

      if (safeRole == UserRole.customer) {
        try {
          await _cloud.createDocumentStrict(
            collectionPath: 'users',
            docId: cloudUid,
            fields: <String, dynamic>{
              'uid': cloudUid,
              'name': displayName,
              'email': cleanEmail,
              'phone': e164Phone,
              'role': _firestoreRoleString(safeRole),
              'authProvider': 'EMAIL_PASSWORD',
            },
            serverTimestampFields: const ['createdAt', 'updatedAt'],
          );
        } catch (_) {}
      }

      // Bind mobile number onto Firebase Auth user + phone_mappings so subsequent Phone OTP
      // sign-in resolves to this exact account.
      try {
        await _cloud.callCloudFunction(
          'syncPhoneWithEmailAccount',
          data: {
            'phone': e164Phone,
            'name': displayName,
            'role': _firestoreRoleString(safeRole),
          },
        );
      } catch (_) {}

      if (safeRole == UserRole.workshopPartner) {
        try {
          final partnerRes = await _cloud.callCloudFunction(
            'ensureWorkshopPartnerProfile',
            data: {
              'name': name.trim(),
              'phone': e164Phone,
              if ((workshopName ?? '').trim().isNotEmpty) 'workshopName': workshopName!.trim(),
            },
          );
          if (partnerRes != null) {
            final fnWsId = (partnerRes['workshopId'] ?? '').toString().trim();
            if (fnWsId.isNotEmpty) wsId = fnWsId;
            if (partnerRes['workshop'] is Map) {
              _repo.applyWorkshopFromCloudMap(Map<String, dynamic>.from(partnerRes['workshop'] as Map));
            }
            final customToken = (partnerRes['customToken'] ?? '').toString().trim();
            if (customToken.isNotEmpty) {
              await _cloud.signInWithCustomToken(
                customToken,
                expectedUid: cloudUid,
                email: cleanEmail,
              );
            }
          }
        } catch (_) {}
        if (wsId != null) {
          await _repo.hydratePartnerWorkshopFromCloud(
            wsId,
            ownerName: name.trim(),
            ownerEmail: cleanEmail,
            ownerPhone: e164Phone,
            workshopName: workshopName?.trim(),
          );
        }
      }

      _repo.signIn(
        name: displayName,
        email: cleanEmail,
        phone: e164Phone,
        role: safeRole,
        workshopId: wsId,
        provider: AuthProvider.emailPassword,
        customUserId: cloudUid,
      );
      return null;
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<String?> sendPhoneOtpAsync(String phone) async {
    final digits = phone.replaceAll(RegExp(r'[^0-9]'), '');
    if (digits.length < 10) return 'Enter a valid 10-digit mobile number.';
    final e164 = '+91${digits.substring(digits.length - 10)}';

    _isLoading = true;
    notifyListeners();
    try {
      final recaptchaToken = await _cloud.requestPhoneRecaptchaToken();
      if (recaptchaToken == null || recaptchaToken.isEmpty) {
        return 'Google verification was cancelled or unavailable. Please retry.';
      }
      final codeRes = await _cloud.sendPhoneVerificationCode(
        phoneE164: e164,
        recaptchaToken: recaptchaToken,
      );
      if (!codeRes.success || (codeRes.sessionInfo ?? '').isEmpty) {
        return codeRes.errorMessage ?? 'Failed to dispatch SMS OTP.';
      }
      _pendingPhoneSessionInfo = codeRes.sessionInfo;
      _pendingPhoneE164 = e164;
      return null;
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<String?> verifyPhoneOtpAsync({
    required String phone,
    required String otp,
    required UserRole role,
    String? name,
    String? workshopName,
  }) async {
    final digits = phone.replaceAll(RegExp(r'[^0-9]'), '');
    if (digits.length < 10) return 'Enter a valid 10-digit mobile number.';
    final cleanOtp = otp.trim();
    if (cleanOtp.length != 6) return 'Enter the valid 6-digit SMS OTP.';
    final sessionInfo = _pendingPhoneSessionInfo;
    if (sessionInfo == null || sessionInfo.isEmpty) {
      return 'Verification session expired. Please request a new OTP.';
    }

    _isLoading = true;
    notifyListeners();
    try {
      final cloudRes = await _cloud.verifyPhoneOtpCode(
        sessionInfo: sessionInfo,
        otpCode: cleanOtp,
      );
      if (!cloudRes.success || cloudRes.uid == null || cloudRes.uid!.isEmpty) {
        return cloudRes.errorMessage ?? 'Invalid OTP verification code.';
      }
      final cloudUid = cloudRes.uid!;
      final e164 = _pendingPhoneE164 ?? '+91${digits.substring(digits.length - 10)}';
      _pendingPhoneSessionInfo = null;
      _pendingPhoneE164 = null;

      final safeRole = role == UserRole.admin ? UserRole.customer : role;
      var resolvedUid = cloudUid;
      var resolvedRole = safeRole;
      var resolvedName = (name != null && name.trim().isNotEmpty)
          ? name.trim()
          : (safeRole == UserRole.workshopPartner
              ? ((workshopName ?? '').trim().isNotEmpty ? workshopName!.trim() : 'Sri Nandhi Hub Partner')
              : 'User ${digits.substring(digits.length - 4)}');
      var resolvedEmail = '${e164.replaceAll('+', '')}@nandhiapp.co.in';
      String? resolvedWsId = safeRole == UserRole.workshopPartner ? 'ws_1' : null;

      // Resolve unified account across Email/Password and Phone OTP logins so
      // logging in with a phone linked to an existing email opens the same UID.
      try {
        final unified = await _cloud.callCloudFunction(
          'resolveUnifiedPhoneSession',
          data: {'phone': e164},
        );
        if (unified != null) {
          final primaryUid = (unified['primaryUid'] ?? '').toString().trim();
          final customToken = (unified['customToken'] ?? '').toString().trim();
          final profile = unified['profile'] is Map
              ? Map<String, dynamic>.from(unified['profile'] as Map)
              : null;
          final pEmail = (profile?['email'] ?? '').toString().trim();
          if (pEmail.isNotEmpty) resolvedEmail = pEmail;
          final pName = (profile?['name'] ?? '').toString().trim();
          if (pName.isNotEmpty) resolvedName = pName;
          final pRole = _parseUserRole(profile?['role']?.toString(), resolvedRole);
          resolvedRole = pRole;
          final pWs = (profile?['workshopId'] ?? '').toString().trim();
          if (pWs.isNotEmpty) resolvedWsId = pWs;

          if (primaryUid.isNotEmpty && customToken.isNotEmpty) {
            final swapped = await _cloud.signInWithCustomToken(
              customToken,
              expectedUid: primaryUid,
              email: resolvedEmail,
            );
            if (swapped.success && swapped.uid != null && swapped.uid!.isNotEmpty) {
              resolvedUid = swapped.uid!;
            }
          }
        }
      } catch (_) {}

      try {
        final existing = await _cloud.getDocumentStrict('users', resolvedUid);
        if (existing != null) {
          resolvedRole = _parseUserRole(existing['role']?.toString(), resolvedRole);
          final docName = (existing['name'] ?? '').toString().trim();
          if (docName.isNotEmpty) resolvedName = docName;
          final docEmail = (existing['email'] ?? '').toString().trim();
          if (docEmail.isNotEmpty) resolvedEmail = docEmail;
          final docWs = (existing['workshopId'] ?? '').toString().trim();
          if (docWs.isNotEmpty) resolvedWsId = docWs;
        } else if (resolvedRole == UserRole.customer) {
          await _cloud.createDocumentStrict(
            collectionPath: 'users',
            docId: resolvedUid,
            fields: <String, dynamic>{
              'uid': resolvedUid,
              'name': resolvedName,
              'phone': e164,
              'role': _firestoreRoleString(resolvedRole),
              'authProvider': 'PHONE',
            },
            serverTimestampFields: const ['createdAt', 'updatedAt'],
          );
        }
      } catch (_) {}

      if (resolvedRole == UserRole.workshopPartner) {
        try {
          final partnerRes = await _cloud.callCloudFunction(
            'ensureWorkshopPartnerProfile',
            data: {
              'name': resolvedName,
              'phone': e164,
              if ((workshopName ?? '').trim().isNotEmpty) 'workshopName': workshopName!.trim(),
            },
          );
          if (partnerRes != null) {
            final fnWsId = (partnerRes['workshopId'] ?? '').toString().trim();
            if (fnWsId.isNotEmpty) resolvedWsId = fnWsId;
            if (partnerRes['workshop'] is Map) {
              _repo.applyWorkshopFromCloudMap(Map<String, dynamic>.from(partnerRes['workshop'] as Map));
            }
            final customToken = (partnerRes['customToken'] ?? '').toString().trim();
            if (customToken.isNotEmpty) {
              await _cloud.signInWithCustomToken(
                customToken,
                expectedUid: resolvedUid,
                email: resolvedEmail,
              );
            }
          }
        } catch (_) {}
        if (resolvedWsId != null) {
          await _repo.hydratePartnerWorkshopFromCloud(
            resolvedWsId,
            ownerName: resolvedName,
            ownerEmail: resolvedEmail,
            ownerPhone: e164,
            workshopName: workshopName?.trim(),
          );
        }
      }

      _repo.signIn(
        name: resolvedName,
        email: resolvedEmail,
        phone: e164,
        role: resolvedRole,
        workshopId: resolvedWsId,
        provider: AuthProvider.phone,
        customUserId: resolvedUid,
      );
      return null;
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  void clearPendingPhoneOtp() {
    _pendingPhoneSessionInfo = null;
    _pendingPhoneE164 = null;
  }

  String? signInWithPhone({
    required String phone,
    required String otp,
    required UserRole role,
    String? name,
  }) {
    final digits = phone.replaceAll(RegExp(r'[^0-9]'), '');
    if (digits.length < 10) return 'Enter a valid 10-digit mobile number.';
    if (otp.trim().length < 4) return 'Enter the 4-6 digit verification OTP.';
    final resolvedName = (name != null && name.trim().isNotEmpty)
        ? name.trim()
        : (role == UserRole.workshopPartner
            ? 'Sri Nandhi Hub Partner'
            : (role == UserRole.admin ? 'Kenvira Platform Master' : 'Raja Prasanna'));
    _repo.signIn(
      name: resolvedName,
      email: '${digits.substring(digits.length - 6)}@nandhiapp.co.in',
      phone: '+91${digits.substring(digits.length - 10)}',
      role: role,
      provider: AuthProvider.phone,
    );
    return null;
  }

  Future<String?> resetPasswordAsync(String email) async {
    final clean = email.trim();
    if (!clean.contains('@') || !clean.contains('.')) {
      return 'Enter a valid registered email address.';
    }
    await _cloud.sendPasswordResetEmail(clean);
    return null;
  }

  String? resetPassword(String email) {
    final clean = email.trim();
    if (!clean.contains('@') || !clean.contains('.')) {
      return 'Enter a valid registered email address.';
    }
    _cloud.sendPasswordResetEmail(clean);
    return null;
  }

  /// Google / Apple sign-in for customer accounts. Returns an error message, or null on success or cancel.
  Future<String?> signInWithSocialAsync(AuthProvider provider, UserRole role) async {
    if (role != UserRole.customer) {
      return 'Google and Apple sign-in are available for Customer accounts. Workshop partners sign in with email and password.';
    }
    _isLoading = true;
    notifyListeners();
    try {
      if (!_cloud.isConfigured) await _cloud.initialize();
      SocialCredential? credential;
      try {
        credential = provider == AuthProvider.apple
            ? await SocialSignInService.apple()
            : await SocialSignInService.google(
                webClientId: _cloud.webClientId,
                iosClientId: _cloud.iosClientId,
              );
      } catch (_) {
        return 'Could not complete sign-in. Please try again or use your mobile number or email.';
      }
      if (credential == null) return null;

      final cloudRes = provider == AuthProvider.apple
          ? await _cloud.signInWithAppleIdToken(credential.idToken, credential.rawNonce ?? '')
          : await _cloud.signInWithGoogleIdToken(credential.idToken);
      if (!cloudRes.success || cloudRes.uid == null || cloudRes.uid!.isEmpty) {
        return cloudRes.errorMessage ?? 'Sign-in failed. Please try again.';
      }
      final cloudUid = cloudRes.uid!;
      final resolvedEmail = (cloudRes.email ?? credential.email ?? '').trim();
      var resolvedName = (credential.displayName ?? '').trim();
      var resolvedPhone = '';

      try {
        final existing = await _cloud.getDocumentStrict('users', cloudUid);
        if (existing != null) {
          final docRole = _parseUserRole(existing['role']?.toString(), UserRole.customer);
          if (docRole != UserRole.customer) {
            await _cloud.clearAuthSession();
            return 'This account is registered as a Workshop Partner or Admin account. Please sign in with your email and password.';
          }
          final docName = (existing['name'] ?? '').toString().trim();
          if (docName.isNotEmpty) resolvedName = docName;
          final docPhone = (existing['phone'] ?? '').toString().trim();
          if (docPhone.isNotEmpty) resolvedPhone = docPhone;
        }
      } catch (_) {}

      if (resolvedName.isEmpty) {
        resolvedName = resolvedEmail.contains('@') ? resolvedEmail.split('@').first : 'Customer';
      }

      _repo.signIn(
        name: resolvedName,
        email: resolvedEmail,
        phone: resolvedPhone,
        role: UserRole.customer,
        provider: provider,
        customUserId: cloudUid,
      );
      return null;
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<String?> changePasswordAsync({
    String currentPassword = '',
    required String newPassword,
  }) async {
    if (newPassword.length < 6) {
      return 'New password must be at least 6 characters.';
    }
    _isLoading = true;
    notifyListeners();
    try {
      final res = await _cloud.changePasswordWithRest(
        currentPassword: currentPassword,
        newPassword: newPassword,
      );
      if (res.success) return null;
      return res.errorMessage ?? 'Unable to update password.';
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<void> refreshAdminAccountsAsync() async {
    if (!_cloud.hasAuthToken) return;
    final res = await _cloud.callCloudFunctionDetailed('listAdminAccounts');
    if (res.success && res.data != null && res.data!['accounts'] is List) {
      _adminAccounts = (res.data!['accounts'] as List)
          .whereType<Map>()
          .map((e) => Map<String, dynamic>.from(e))
          .toList();
      notifyListeners();
    }
  }

  Future<({bool ok, String message})> createAdminAccountAsync({
    required String name,
    required String email,
    required String password,
    required String phone,
  }) async {
    if (!isRootAdmin) {
      return (
        ok: false,
        message: 'Only owner & support master Admin accounts can create new Admin logins.',
      );
    }
    if (email.trim().isEmpty || !email.contains('@')) {
      return (ok: false, message: 'Enter a valid admin email address.');
    }
    if (password.length < 6) {
      return (ok: false, message: 'Password must be at least 6 characters.');
    }
    _isLoading = true;
    notifyListeners();
    try {
      final res = await _cloud.callCloudFunctionDetailed(
        'createAdminAccount',
        data: {
          'name': name.trim(),
          'email': email.trim().toLowerCase(),
          'password': password,
          'phone': phone.trim(),
        },
      );
      if (res.success) {
        await refreshAdminAccountsAsync();
        return (
          ok: true,
          message: "Admin account '${email.trim().toLowerCase()}' created and synced to Cloud.",
        );
      }
      return (ok: false, message: res.error ?? 'Failed to create Admin account.');
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<String?> toggleAdminAccountStatusAsync(String targetUid, bool isActive) async {
    if (!isRootAdmin) return 'Only master Admin accounts can change Admin access.';
    final res = await _cloud.callCloudFunctionDetailed(
      'toggleAdminAccountStatus',
      data: {'targetUid': targetUid, 'isActive': isActive},
    );
    if (res.success) {
      await refreshAdminAccountsAsync();
      return null;
    }
    return res.error ?? 'Failed to update Admin status.';
  }

  /// Deletes the account on the backend, then signs out locally. Returns an error message or null.
  Future<String?> deleteAccountAsync() async {
    final err = await _repo.deleteAccountPermanently();
    if (err != null) return err;
    signOut();
    return null;
  }

  void signOut() {
    _adminAccounts = [];
    _repo.signOut();
  }

  @override
  void dispose() {
    _repo.removeListener(notifyListeners);
    super.dispose();
  }
}
