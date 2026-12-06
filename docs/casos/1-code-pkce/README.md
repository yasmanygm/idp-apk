# Caso 1 — Authorization Code + PKCE en navegador del sistema

**Veredicto: recomendado (defecto).** La credencial nunca toca la app; el
IdP conserva SSO, MFA, registro y recuperación.

- Keycloak: cliente público `apk`, PKCE S256 obligatorio
  (`pkce.code.challenge.method=S256`), redirect `cu.wallet.app:/oauth2callback`.
- Kotlin: AppAuth (`AuthorizationRequest` + Custom Tab) — ver `kotlin/`.
- Dart: `flutter_appauth` con `AuthorizationTokenRequest` — ver `dart/`.
- Prueba: `adb reverse tcp:8080 tcp:8080`, issuer `http://localhost:8080/realms/idp`.

## Atributos personales y cierre de sesión (v0.1.1)

Tras el login, la APK muestra siempre los **atributos personales** de la sesión (UserInfo + claims del ID token) y ofrece **Cerrar sesión** (end session en el IdP con `id_token_hint` y borrado de tokens locales). El realm incluye el atributo de usuario **`ci`** (usuario `ciudadano`, valor de laboratorio `90010112345`) y un *protocol mapper* `oidc-usermodel-attribute-mapper` en los clientes `apk` y `apk-ropc` que lo emite como claim `ci` en ID token, access token y UserInfo.

El redirect de la APK es `cu.idp.apk:/oauth2callback` (único de esta app; el esquema anterior `cu.wallet.app` lo comparte la APK demo y Android mostraba el selector «abrir con»).
