# Caso 1 — Authorization Code + PKCE en navegador del sistema

**Veredicto: recomendado (defecto).** La credencial nunca toca la app; el
IdP conserva SSO, MFA, registro y recuperación.

- Keycloak: cliente público `apk`, PKCE S256 obligatorio
  (`pkce.code.challenge.method=S256`), redirect `cu.wallet.app:/oauth2callback`.
- Kotlin: AppAuth (`AuthorizationRequest` + Custom Tab) — ver `kotlin/`.
- Dart: `flutter_appauth` con `AuthorizationTokenRequest` — ver `dart/`.
- Prueba: `adb reverse tcp:8080 tcp:8080`, issuer `http://localhost:8080/realms/idp`.
