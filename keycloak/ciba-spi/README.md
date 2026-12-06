# Canal CIBA de laboratorio (Keycloak 17.0.1)

SPI que desbloquea el **Caso 7 (CIBA)** de idp-apk. Keycloak 17.0.1 trae el flujo CIBA
pero su único canal integrado (`ciba-http-auth-channel`) exige un servidor externo de
autenticación desacoplada; sin un canal válido, el endpoint de backchannel responde
503. Este SPI aporta un canal de laboratorio autocontenido.

## ADVERTENCIA

Canal de **laboratorio**: el endpoint de aprobación no exige autenticación fuerte del
usuario. Quien conozca un `auth_req_id` puede aprobar la solicitud. No usar en
producción ni exponer este Keycloak a redes no confiables con este JAR instalado.

## Cómo funciona en 17.0.1 (verificado en las fuentes de keycloak-services 17.0.1)

- El SPI se llama `ciba-auth-channel`; la interfaz es
  `org.keycloak.protocol.oidc.grants.ciba.channel.AuthenticationChannelProvider`
  (en versiones posteriores: `CibaAuthChannelProvider`).
- `BackchannelAuthenticationEndpoint` obtiene el canal con
  `session.getProvider(AuthenticationChannelProvider.class)`: el **proveedor por
  defecto** del SPI. Se selecciona al arrancar con
  `--spi-ciba-auth-channel--provider=lab-ciba-channel` (sin eso compite con el canal
  HTTP integrado y el defecto no es determinista).
- Al aceptar la solicitud (`requestAuthentication` devuelve `true`), Keycloak guarda
  el estado en su `OAuth2DeviceTokenStoreProvider`: device code indexado por el id
  del JWT de la solicitud y user code = `authResultId`. El `auth_req_id` que recibe
  el cliente es ese JWT cifrado como JWE.
- El polling del token endpoint (`CibaGrantType`) deserializa el JWE y lee el device
  code: pendiente → `authorization_pending`; denegado → `access_denied`; aprobado →
  crea la sesión del usuario (subject del JWT) y entrega los tokens.
- La transición de estado es la misma del callback del canal HTTP
  (`BackchannelAuthenticationCallbackEndpoint`): `store.approve(realm, authResultId,
  ...)` / `store.deny(realm, authResultId)`. Este SPI la invoca desde su endpoint de
  laboratorio en vez de desde un dispositivo de autenticación real.
- La feature CIBA es de tipo DEFAULT en 17.0.1: activa sin `--features`.
- El cliente necesita el atributo `oidc.ciba.grant.enabled=true` (ya añadido a
  `apk-ciba` en `realm-idp.json`; el script de instalación también lo asegura por API).

## Componentes

| Clase | Rol |
|---|---|
| `LabCibaAuthChannelProvider` | Registra la solicitud como pendiente y la deja esperando aprobación. |
| `LabCibaAuthChannelProviderFactory` | Id `lab-ciba-channel`. |
| `LabCibaStore` | Almacén en memoria (usuario, binding message, expiración) para el endpoint. |
| `LabCibaRealmResourceProvider` + factory | Recurso en `/realms/{realm}/ciba-lab/`. |
| `LabCibaResource` | Endpoints `pending`, `approve`, `deny`. |

## Endpoints de laboratorio

Base: `http://localhost:8080/realms/idp/ciba-lab/`

- `GET pending/{authReqId}` → `{authReqId, authResultId, user, bindingMessage, status, expiresAt}` o 404.
- `POST approve/{authReqId}` → `{"status":"SUCCEED"}` (409 si ya no está pendiente).
- `POST deny/{authReqId}` → `{"status":"FAILED"}`.

`{authReqId}` acepta el `auth_req_id` completo (JWE), el `authResultId` o el
`requestId`. El proveedor registra ambos ids en el log de Keycloak
(`CIBA lab: solicitud pendiente registrada ...`).

## Instalación

```powershell
# desde la raíz del repo idp-apk
powershell -ExecutionPolicy Bypass -File .\keycloak\instalar-ciba.ps1
```

El script copia el JAR al contenedor, selecciona el canal en el comando de arranque,
recrea Keycloak, verifica el discovery y hace una prueba de humo completa
(solicitud → pending → deny → polling `access_denied`).

## Compilación (sin Gradle/Maven)

Requiere los artefactos 17.0.1 de Maven Central: `keycloak-services`,
`keycloak-server-spi`, `keycloak-server-spi-private`, `keycloak-common`,
`keycloak-core`, `jboss-logging` 3.4.3.Final, `jboss-jaxrs-api_2.1_spec` 2.0.2.Final
y `jackson-annotations` 2.13.2. Con un JDK 17:

```bash
javac -encoding UTF-8 -cp '<jars>' -d build/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/* build/classes/
jar cf idp-ciba-channel-1.0.0.jar -C build/classes .
```

En 17.0.1 la API JAX-RS es `javax.ws.rs` (no Jakarta). El JAR resultante se instala
en `/opt/keycloak/providers/` (en idp-apk es el volumen `keycloak-providers`).
