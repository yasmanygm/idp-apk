# Caso 2 — WebAuthn passwordless en Keycloak 17

En 17 no hay UI de passkeys integrada (llega en 26.4). WebAuthn Passwordless
sí existe: autenticador con verificación de usuario y clave residente.

Configuración en el realm (consola, una vez):
1. Authentication → Flows: duplicar `browser` como `browser-webauthn`.
2. En el subflujo de formularios añadir la ejecución **WebAuthn Passwordless**
   como alternativa, y la acción requerida **Webauthn Register Passwordless**.
3. Asignar `browser-webauthn` como Browser Flow del realm.
4. Realm Settings → WebAuthn Passwordless Policy: attestation `none`,
   User Verification `required`, resident key `Yes`.

La APK lanza Code + PKCE con `kc_action=webauthn-register-passwordless` para
enrolar la credencial; el login posterior usa el mismo flujo por navegador.
