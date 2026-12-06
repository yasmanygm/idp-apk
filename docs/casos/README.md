# Casos de integración APK ↔ IdP

Cada caso implementado deja aquí su documentación y su código:

- `README.md`: flujo, configuración Keycloak necesaria y veredicto.
- `kotlin/`: código Kotlin (la APK implementa en Kotlin).
- `dart/`: código Dart equivalente (documentado; no forma parte de la APK).

| Caso | Carpeta | Estado |
|---|---|---|
| 1 Code + PKCE | `1-code-pkce/` | Implementado |
| 2 WebAuthn passwordless (17) | `2-webauthn/` | Implementado (requiere flujo en el realm) |
| 3 Registro | `3-registro/` | Implementado |
| 4 Recuperación | `4-recuperacion/` | Implementado |
| 5 Biometría local | `5-biometria/` | Implementado |
| 6 Device Flow | `6-device-flow/` | Implementado |
| 7 CIBA | `7-ciba/` | Implementado (requiere SPI de canal) |
| 8 Token Exchange | `8-token-exchange/` | Implementado (permiso en consola) |
| 9 ROPC | `9-ropc/` | Implementado como anti-ejemplo |
| 10 WebView | `10-webview/` | Implementado como anti-ejemplo |
| 11 Client Credentials | `11-client-credentials/` | Implementado como documentación backend |
