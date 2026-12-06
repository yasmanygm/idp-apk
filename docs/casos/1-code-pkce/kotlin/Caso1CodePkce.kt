// Caso 1 — Code + PKCE con AppAuth (extracto de CasoActivity.kt)
val config = AuthorizationServiceConfiguration(
    Uri.parse("$issuer/protocol/openid-connect/auth"),
    Uri.parse("$issuer/protocol/openid-connect/token")
)
val request = AuthorizationRequest.Builder(
    config, "apk", ResponseTypeValues.CODE, Uri.parse("cu.wallet.app:/oauth2callback")
).setScope("openid profile email").build() // PKCE S256 lo genera AppAuth

authService.performAuthorizationRequest(request, completionIntent, completionIntent)

// Al volver:
val response = AuthorizationResponse.fromIntent(intent)
authService.performTokenRequest(response.createTokenExchangeRequest()) { tokenResponse, ex ->
    // tokenResponse.accessToken / refreshToken / idToken
}
