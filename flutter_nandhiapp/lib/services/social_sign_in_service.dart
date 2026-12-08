import 'dart:convert';
import 'dart:math';

import 'package:crypto/crypto.dart';
import 'package:flutter/foundation.dart';
import 'package:google_sign_in/google_sign_in.dart';
import 'package:sign_in_with_apple/sign_in_with_apple.dart';

/// Result of a native Google / Apple sign-in, before it is exchanged with Firebase Auth.
class SocialCredential {
  final String idToken;
  final String? rawNonce;
  final String? displayName;
  final String? email;

  const SocialCredential({required this.idToken, this.rawNonce, this.displayName, this.email});
}

/// Native Google and Apple sign-in. Tokens are exchanged with Firebase Auth by the caller.
class SocialSignInService {
  /// Sign in with Apple is offered on iOS, where Apple requires it next to other social logins.
  static bool get appleAvailable => !kIsWeb && defaultTargetPlatform == TargetPlatform.iOS;

  /// Returns null when the person cancels.
  static Future<SocialCredential?> google({required String webClientId, String? iosClientId}) async {
    final signIn = GoogleSignIn(
      scopes: const ['email', 'profile'],
      serverClientId: webClientId.isEmpty ? null : webClientId,
      clientId: (!kIsWeb && defaultTargetPlatform == TargetPlatform.iOS && (iosClientId ?? '').isNotEmpty)
          ? iosClientId
          : null,
    );
    try {
      await signIn.signOut();
    } catch (_) {}
    final account = await signIn.signIn();
    if (account == null) return null;
    final auth = await account.authentication;
    final idToken = auth.idToken;
    if (idToken == null || idToken.isEmpty) {
      throw StateError('Google did not return an ID token.');
    }
    return SocialCredential(idToken: idToken, displayName: account.displayName, email: account.email);
  }

  /// Returns null when the person cancels.
  static Future<SocialCredential?> apple() async {
    final rawNonce = _randomNonce();
    final hashedNonce = sha256.convert(utf8.encode(rawNonce)).toString();
    try {
      final credential = await SignInWithApple.getAppleIDCredential(
        scopes: const [AppleIDAuthorizationScopes.email, AppleIDAuthorizationScopes.fullName],
        nonce: hashedNonce,
      );
      final idToken = credential.identityToken;
      if (idToken == null || idToken.isEmpty) {
        throw StateError('Apple did not return an identity token.');
      }
      final fullName = [credential.givenName, credential.familyName]
          .where((p) => p != null && p.trim().isNotEmpty)
          .join(' ');
      return SocialCredential(
        idToken: idToken,
        rawNonce: rawNonce,
        displayName: fullName.isEmpty ? null : fullName,
        email: credential.email,
      );
    } on SignInWithAppleAuthorizationException catch (e) {
      if (e.code == AuthorizationErrorCode.canceled) return null;
      rethrow;
    }
  }

  static String _randomNonce([int length = 32]) {
    const charset = '0123456789ABCDEFGHIJKLMNOPQRSTUVXYZabcdefghijklmnopqrstuvwxyz-._';
    final random = Random.secure();
    return List.generate(length, (_) => charset[random.nextInt(charset.length)]).join();
  }
}
