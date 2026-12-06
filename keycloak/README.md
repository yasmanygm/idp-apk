# Keycloak — configuración del laboratorio

## Paso 2: realm `idp` + cliente `apk`

Archivo: `realm-idp.json` (importación de realm para Keycloak 17).

Contenido:

- Realm `idp` con registro de usuarios permitido y recuperación de contraseña.
- Cliente público `apk`: Authorization Code + PKCE S256 obligatorio,
  sin Direct Access Grants (ROPC) ni flujo implícito.
  Redirect URIs: `cu.wallet.app:/oauth2callback` (APK) y `http://localhost/*` (pruebas).
- Usuario de prueba: `ciudadano` / `ciudadano`.
- Tokens: acceso 300 s, SSO idle 1800 s, SSO máximo 36000 s.

### Importar

1. Consola: http://localhost:8080/admin (admin/admin).
2. Menú del realm (arriba a la izquierda) → **Create realm**.
3. **Browse** → selecciona `realm-idp.json` → **Create**.

### Verificar

- Discovery: http://localhost:8080/realms/idp/.well-known/openid-configuration
- Login de prueba (navegador):
  http://localhost:8080/realms/idp/protocol/openid-connect/auth?client_id=apk&response_type=code&scope=openid&redirect_uri=http://localhost/callback&code_challenge=<S256>&code_challenge_method=S256

## Atributo ci (v0.1.1)

El usuario `ciudadano` lleva el atributo `ci=90010112345` (valor ficticio de laboratorio). Los clientes `apk` y `apk-ropc` incluyen el mapper `ci` (User Attribute → claim `ci` en ID token, access token y UserInfo). El cliente `apk` usa el redirect `cu.idp.apk:/oauth2callback`.

## User Profile (atributos del perfil)

El compose arranca Keycloak con `--features=declarative-user-profile`. Con la feature activa aparece **Realm Settings → User Profile**, donde se definen los atributos del perfil (nombre, validaciones, permisos). El realm ya define `ci` (11 dígitos, editable solo por admin) junto a los atributos base. Para añadir otro atributo: User Profile → Create attribute → nombre, validaciones y permisos → Save; después, para que viaje en el token, añade un mapper *User Attribute* en el cliente (como el mapper `ci` de `apk`).
