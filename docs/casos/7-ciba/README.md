# Caso 7 — CIBA (aprobación desacoplada)

Keycloak 17 soporta CIBA (desde 13) en modo poll/ping con clientes
confidenciales. Keycloak no llega al teléfono: delega en el SPI
`ciba-auth-channel`, que hay que desplegar en `providers/` para entregar la
solicitud de aprobación (push/QR) al dispositivo.

- Cliente: `apk-ciba` (confidencial, delivery mode poll).
- Endpoint: `/protocol/openid-connect/ext/ciba/auth` con `login_hint` y
  `binding_message`; token con `grant_type=urn:openid:params:grant-type:ciba`.
- Sin el SPI de canal, el endpoint responde error de canal no configurado:
  es el paso siguiente de este caso.
