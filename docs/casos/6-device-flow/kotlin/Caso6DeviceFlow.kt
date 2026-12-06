// Caso 6 — Device Flow (extracto)
val (code, text) = postForm(
    "$issuer/protocol/openid-connect/auth/device",
    mapOf("client_id" to "apk", "scope" to "openid profile email")
)
// mostrar user_code y verification_uri; sondear token cada "interval" s
// con grant_type=urn:ietf:params:oauth:grant-type:device_code
