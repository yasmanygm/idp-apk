// Caso 1 — Code + PKCE con flutter_appauth (documentado; la APK usa Kotlin)
import 'package:flutter_appauth/flutter_appauth.dart';

const appAuth = FlutterAppAuth();

Future<AuthorizationTokenResponse?> login() async {
  return appAuth.authorizeAndExchangeCode(
    AuthorizationTokenRequest(
      'apk',
      'cu.wallet.app:/oauth2callback',
      issuer: 'http://localhost:8080/realms/idp',
      scopes: ['openid', 'profile', 'email'],
      // PKCE S256 es el comportamiento por defecto de flutter_appauth
    ),
  );
}
