# APK de integración con el IdP — arquitectura y casos

Objetivo: una APK Android que integre **todas las formas posibles de
autenticación** contra el IdP Keycloak 17 del laboratorio, con una primera
pantalla que lista las formas de integración; al escoger una, se ejecuta su
proceso de autenticación completo.

## Casos de integración (pantalla inicial)

| # | Caso | Estado recomendado | Cliente Keycloak |
|---|---|---|---|
| 1 | Authorization Code + PKCE en navegador del sistema (Custom Tabs / AppAuth) | **Recomendado (defecto)** | `apk` (público) |
| 2 | Code + PKCE con WebAuthn passwordless (en 17: sin UI de passkeys integrada; requiere flujo de navegador personalizado con WebAuthn Passwordless + acción requerida de registro) | Recomendado | `apk` (público) + flujo WebAuthn del realm |
| 3 | Registro de cuenta nueva (flujo de registro del IdP) | Recomendado | `apk` (público) |
| 4 | Recuperación de contraseña (reset credentials del IdP) | Recomendado | `apk` (público) |
| 5 | Desbloqueo local con biometría del teléfono (tokens cifrados en Keystore + BiometricPrompt) | Recomendado (tras login) | — (local) |
| 6 | Device Flow (código de usuario en otro dispositivo) | Solo sin navegador | `apk` (público, device flow) |
| 7 | CIBA: aprobación desacoplada con mensaje de operación | Aprobaciones sensibles | cliente confidencial + SPI de canal (**decisión**) |
| 8 | Token Exchange / BFF (backend negocia tokens) | Backend, no APK directa | cliente confidencial backend (**decisión**) |
| 9 | ROPC / Direct Access Grants (usuario y contraseña en la app) | **No recomendado** (anti-ejemplo documentado) | cliente con direct grants (**decisión**) |
| 10 | WebView embebido | **No recomendado** (anti-ejemplo documentado) | `apk` (público) |
| 11 | Client Credentials | Solo servicio a servicio; se documenta, no se ejecuta desde la APK | cliente confidencial (**decisión**) |

## Decisiones que se consultan antes de implementar

1. Tecnología de la APK: Kotlin nativo (AppAuth) / Flutter (Dart) / ambas
   (app en una, código documentado de la otra por caso).
2. Incluir los anti-ejemplos (ROPC, WebView) como casos ejecutables
   etiquetados «no recomendado», o solo documentados sin ejecutar.
3. CIBA y Token Exchange: fase inmediata (requieren clientes confidenciales
   y, para CIBA, un SPI de canal de autenticación) o fase posterior.
4. Realms y clientes nuevos: cualquier alta se consulta antes de crearla.

## Documentación de código por caso

Cada caso implementado deja su código documentado en el repo:

```
docs/casos/<n>-<caso>/
  README.md      (flujo, diagrama, configuración Keycloak, veredicto)
  kotlin/        (código Kotlin del caso)
  dart/          (código Dart equivalente, si aplica)
```

## Pruebas desde el teléfono

El teléfono se conecta a la laptop por USB. Keycloak corre en la laptop
(`localhost:8080`); para que el teléfono lo vea como `localhost` se usa
redirección de puertos ADB:

```bash
adb reverse tcp:8080 tcp:8080
```

Así la APK usa el issuer `http://localhost:8080/realms/idp` y el discovery,
el login y el intercambio de tokens funcionan sin exponer la laptop a la red
ni pelear con certificados. La APK se instala con:

```bash
adb install -r app-debug.apk
```
