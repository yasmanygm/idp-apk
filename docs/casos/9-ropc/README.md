# Caso 9 — ROPC / Direct Access Grants [NO RECOMENDADO]

Anti-ejemplo ejecutable: la contraseña se teclea en la app. La app puede
capturarla; se pierden SSO, MFA, WebAuthn, brokering y recuperación guiada.
Keycloak y RFC 9700 lo desaconsejan («MUST NOT be used»).

- Keycloak: cliente `apk-ropc` con Direct Access Grants activado (solo laboratorio).
- Kotlin/Dart: POST `grant_type=password` al endpoint token.
