# Caso 6 — Device Flow

Para dispositivos sin navegador útil. La app pide un código de usuario, la
persona lo introduce en otro dispositivo y la app sondea el endpoint token.

- Keycloak: cliente `apk` con `oauth2.device.authorization.grant.enabled=true`.
- Endpoints: `/protocol/openid-connect/auth/device` y token con
  `grant_type=urn:ietf:params:oauth:grant-type:device_code`.
