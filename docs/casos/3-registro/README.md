# Caso 3 — Registro de cuenta nueva

Keycloak 17: endpoint `/protocol/openid-connect/registrations` con los
parámetros del login. La APK lo abre en el navegador del sistema con AppAuth
(registration endpoint). Requiere `registrationAllowed=true` en el realm.
