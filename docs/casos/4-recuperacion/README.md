# Caso 4 — Recuperación de contraseña

La APK abre en Custom Tab:
`<issuer>/login-actions/reset-credentials?client_id=apk`.
Requiere `resetPasswordAllowed=true` y un servidor SMTP configurado en el
realm para el correo de recuperación (en laboratorio puede usarse un SMTP
de captura).
