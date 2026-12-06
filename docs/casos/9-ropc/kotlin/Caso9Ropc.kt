// Caso 9 — ROPC (NO RECOMENDADO, anti-ejemplo)
val (code, text) = postForm(
    "$issuer/protocol/openid-connect/token",
    mapOf(
        "grant_type" to "password",
        "client_id" to "apk-ropc",
        "username" to user,
        "password" to pass, // <-- la contraseña pasa por la app: ese es el problema
        "scope" to "openid"
    )
)
