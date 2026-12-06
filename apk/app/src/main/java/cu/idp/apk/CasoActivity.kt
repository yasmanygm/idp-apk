package cu.idp.apk

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import net.openid.appauth.TokenRequest
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

/**
 * Ejecuta el caso escogido en la pantalla inicial.
 * Casos 1-4: navegador del sistema (AppAuth / Custom Tabs).
 * Caso 5: desbloqueo biométrico de tokens guardados.
 * Casos 6-9 y 11: llamadas HTTP directas a los endpoints del IdP.
 */
class CasoActivity : AppCompatActivity() {

    private lateinit var salida: TextView
    private lateinit var btnSalir: Button
    private var authService: AuthorizationService? = null
    private var caso: Int = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        caso = intent.getIntExtra("caso", 1)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        val info = CASOS.first { it.numero == caso }
        layout.addView(TextView(this).apply {
            text = "Caso ${info.numero}: ${info.titulo} [${info.etiqueta}]"
            textSize = 18f
        })

        val userInput = EditText(this).apply { hint = "Usuario"; setText("ciudadano") }
        val passInput = EditText(this).apply {
            hint = "Contraseña"; setText("ciudadano")
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        if (caso == 9) { layout.addView(userInput); layout.addView(passInput) }

        val boton = Button(this).apply {
            text = when (caso) {
                1 -> "Iniciar sesión (Code + PKCE)"
                2 -> "Registrar WebAuthn y entrar"
                3 -> "Crear cuenta nueva"
                4 -> "Recuperar contraseña"
                5 -> "Desbloquear con biometría y usar token"
                6 -> "Iniciar Device Flow"
                7 -> "Solicitar aprobación CIBA"
                8 -> "Intercambiar token (Token Exchange)"
                9 -> "Entrar con usuario y contraseña (ROPC)"
                11 -> "Pedir token de servicio (Client Credentials)"
                else -> "Ejecutar"
            }
            setOnClickListener {
                when (caso) {
                    1 -> flujoNavegador(registrations = false, kcAction = null)
                    2 -> flujoNavegador(registrations = false, kcAction = "webauthn-register-passwordless")
                    3 -> flujoNavegador(registrations = true, kcAction = null)
                    4 -> recuperar()
                    5 -> biometria()
                    6 -> deviceFlow()
                    7 -> ciba()
                    8 -> tokenExchange()
                    9 -> ropc(userInput.text.toString(), passInput.text.toString())
                    11 -> clientCredentials()
                }
            }
        }
        layout.addView(boton)

        btnSalir = Button(this).apply {
            text = "Cerrar sesión"
            visibility = android.view.View.GONE
            setOnClickListener { cerrarSesion() }
        }
        layout.addView(btnSalir)

        salida = TextView(this).apply { textSize = 13f }
        val scroll = ScrollView(this).apply { addView(salida) }
        layout.addView(scroll)
        setContentView(layout)

        log("Issuer: ${Lab.issuer(this)}")
        log(descripcion(caso))
        val guardado = Lab.tokenStore(this).getString("access_token", null)
        if (!guardado.isNullOrEmpty() && caso in 1..5) {
            log("Sesión existente: cargando atributos…")
            userinfo(guardado)
        }
    }

    private fun descripcion(c: Int): String = when (c) {
        1 -> "Authorization Code + PKCE S256 en Custom Tab. La credencial nunca toca la app."
        2 -> "En Keycloak 17 no hay UI de passkeys: se usa WebAuthn Passwordless con kc_action de registro. Requiere el flujo WebAuthn configurado en el realm (ver docs/casos/2-webauthn)."
        3 -> "Abre el endpoint /registrations del IdP (forma propia de Keycloak 17) en el navegador del sistema."
        4 -> "Abre el flujo reset-credentials del IdP en el navegador del sistema."
        5 -> "Tras un login del Caso 1, los tokens quedan cifrados en Keystore; la biometría del teléfono los desbloquea localmente."
        6 -> "La app muestra un código de usuario; la persona lo introduce en otro dispositivo y la app sondea el token."
        7 -> "CIBA: la app pide aprobación con mensaje de operación (cliente confidencial apk-ciba, modo poll). La aprobación llega por el canal SPI del IdP."
        8 -> "Token Exchange: el token del Caso 1 se intercambia por uno de menor alcance usando el cliente backend."
        9 -> "NO RECOMENDADO: la contraseña se teclea en la app. Se incluye solo como anti-ejemplo documentado."
        11 -> "SOLO BACKEND: token de servicio sin persona. Se ejecuta aquí solo para documentar el flujo."
        else -> ""
    }

    private fun log(msg: String) {
        runOnUiThread { salida.append("\n$msg") }
    }

    // ---------- Casos 1-3: navegador del sistema con AppAuth ----------

    private fun flujoNavegador(registrations: Boolean, kcAction: String?) {
        val issuer = Lab.issuer(this)
        val config = AuthorizationServiceConfiguration(
            Uri.parse("$issuer/protocol/openid-connect/" + if (registrations) "registrations" else "auth"),
            Uri.parse("$issuer/protocol/openid-connect/token"),
            Uri.parse("$issuer/protocol/openid-connect/registrations"),
            Uri.parse("$issuer/protocol/openid-connect/logout")
        )
        val builder = AuthorizationRequest.Builder(
            config, Lab.CLIENT_ID, ResponseTypeValues.CODE, Uri.parse(Lab.REDIRECT)
        ).setScope("openid profile email")
        if (kcAction != null) builder.setAdditionalParameters(mapOf("kc_action" to kcAction))
        val request = builder.build()

        authService = AuthorizationService(this)
        val completion = PendingIntent.getActivity(
            this, 0,
            Intent(this, CasoActivity::class.java).putExtra("caso", caso)
                .setAction("AUTH_COMPLETE"),
            PendingIntent.FLAG_MUTABLE
        )
        log("Abriendo navegador del sistema…")
        authService!!.performAuthorizationRequest(request, completion, completion)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val response = AuthorizationResponse.fromIntent(intent)
        val ex = AuthorizationException.fromIntent(intent)
        if (response != null) {
            log("Código recibido. Intercambiando por tokens (PKCE)…")
            authService?.performTokenRequest(response.createTokenExchangeRequest()) { tokenResponse, tokenEx ->
                if (tokenResponse != null) {
                    guardarTokens(tokenResponse.accessToken, tokenResponse.refreshToken, tokenResponse.idToken)
                    log("Login OK. Access token: ${tokenResponse.accessToken?.take(24)}…")
                    log("ID token: ${tokenResponse.idToken?.take(24)}…")
                    userinfo(tokenResponse.accessToken)
                } else {
                    log("Error de token: ${tokenEx?.error} ${tokenEx?.errorDescription}")
                }
            }
        } else if (ex != null) {
            log("Error de autorización: ${ex.error} ${ex.errorDescription}")
        }
    }

    // ---------- Caso 4: recuperación ----------

    private fun recuperar() {
        val url = "${Lab.issuer(this)}/login-actions/reset-credentials?client_id=${Lab.CLIENT_ID}"
        log("Abriendo recuperación en el navegador: $url")
        CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(url))
    }

    // ---------- Caso 5: biometría local ----------

    private fun biometria() {
        val can = BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            log("Biometría no disponible en este dispositivo (código $can).")
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val token = Lab.tokenStore(this@CasoActivity).getString("access_token", null)
                    if (token == null) {
                        log("No hay token guardado: haz primero el Caso 1.")
                    } else {
                        log("Biometría OK. Usando el token guardado…")
                        userinfo(token)
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    log("Error biométrico: $errString")
                }
            })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Desbloquear sesión")
                .setSubtitle("Confirma tu identidad para usar el token guardado")
                .setNegativeButtonText("Cancelar")
                .build()
        )
    }

    // ---------- Casos HTTP directos ----------

    private fun postForm(url: String, params: Map<String, String>, basicAuth: Pair<String, String>? = null): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        if (basicAuth != null) {
            val cred = android.util.Base64.encodeToString(
                "${basicAuth.first}:${basicAuth.second}".toByteArray(), android.util.Base64.NO_WRAP
            )
            conn.setRequestProperty("Authorization", "Basic $cred")
        }
        val body = params.entries.joinToString("&") {
            "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}"
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body) }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText() ?: ""
        return code to text
    }

    private fun deviceFlow() {
        thread {
            try {
                val issuer = Lab.issuer(this)
                val (code, text) = postForm(
                    "$issuer/protocol/openid-connect/auth/device",
                    mapOf("client_id" to Lab.CLIENT_ID, "scope" to "openid profile email")
                )
                log("Device authorization ($code): $text")
                val json = JSONObject(text)
                val deviceCode = json.getString("device_code")
                val interval = json.optInt("interval", 5)
                log("Introduce el código ${json.getString("user_code")} en ${json.getString("verification_uri")}")
                while (true) {
                    Thread.sleep(interval * 1000L)
                    val (c2, t2) = postForm(
                        "$issuer/protocol/openid-connect/token",
                        mapOf(
                            "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                            "device_code" to deviceCode,
                            "client_id" to Lab.CLIENT_ID
                        )
                    )
                    if (c2 == 200) {
                        val j = JSONObject(t2)
                        guardarTokens(j.optString("access_token"), j.optString("refresh_token"), j.optString("id_token"))
                        log("Device Flow OK. Access token: ${j.optString("access_token").take(24)}…")
                        userinfo(j.optString("access_token"))
                        break
                    } else if (!t2.contains("authorization_pending")) {
                        log("Device Flow detenido ($c2): $t2")
                        break
                    }
                }
            } catch (e: Exception) {
                log("Error Device Flow: ${e.message}")
            }
        }
    }

    private fun ciba() {
        thread {
            try {
                val issuer = Lab.issuer(this)
                val (code, text) = postForm(
                    "$issuer/protocol/openid-connect/ext/ciba/auth",
                    mapOf(
                        "scope" to "openid",
                        "login_hint" to "ciudadano",
                        "binding_message" to "Aprobar acceso desde la APK de laboratorio"
                    ),
                    basicAuth = Lab.CIBA_CLIENT to Lab.CIBA_SECRET
                )
                log("CIBA backchannel ($code): $text")
                if (code != 200) return@thread
                val authReqId = JSONObject(text).getString("auth_req_id")
                log("Esperando aprobación (poll)…")
                while (true) {
                    Thread.sleep(5000)
                    val (c2, t2) = postForm(
                        "$issuer/protocol/openid-connect/token",
                        mapOf(
                            "grant_type" to "urn:openid:params:grant-type:ciba",
                            "auth_req_id" to authReqId
                        ),
                        basicAuth = Lab.CIBA_CLIENT to Lab.CIBA_SECRET
                    )
                    if (c2 == 200) {
                        log("CIBA OK: $t2")
                        break
                    } else if (!t2.contains("authorization_pending")) {
                        log("CIBA detenido ($c2): $t2")
                        break
                    }
                }
            } catch (e: Exception) {
                log("Error CIBA: ${e.message}")
            }
        }
    }

    private fun tokenExchange() {
        thread {
            try {
                val token = Lab.tokenStore(this).getString("access_token", null)
                if (token == null) {
                    log("No hay token guardado: haz primero el Caso 1.")
                    return@thread
                }
                val issuer = Lab.issuer(this)
                val (code, text) = postForm(
                    "$issuer/protocol/openid-connect/token",
                    mapOf(
                        "grant_type" to "urn:ietf:params:oauth:grant-type:token-exchange",
                        "subject_token" to token,
                        "subject_token_type" to "urn:ietf:params:oauth:token-type:access_token",
                        "audience" to "apk"
                    ),
                    basicAuth = Lab.BACKEND_CLIENT to Lab.BACKEND_SECRET
                )
                log("Token Exchange ($code): $text")
            } catch (e: Exception) {
                log("Error Token Exchange: ${e.message}")
            }
        }
    }

    private fun ropc(user: String, pass: String) {
        thread {
            try {
                log("NO RECOMENDADO: la contraseña viaja desde la app (anti-ejemplo).")
                val issuer = Lab.issuer(this)
                val (code, text) = postForm(
                    "$issuer/protocol/openid-connect/token",
                    mapOf(
                        "grant_type" to "password",
                        "client_id" to Lab.ROPC_CLIENT,
                        "username" to user,
                        "password" to pass,
                        "scope" to "openid"
                    )
                )
                log("ROPC ($code): $text")
                if (code == 200) {
                    val j = JSONObject(text)
                    guardarTokens(j.optString("access_token"), j.optString("refresh_token"), j.optString("id_token"))
                    userinfo(j.optString("access_token"))
                }
            } catch (e: Exception) {
                log("Error ROPC: ${e.message}")
            }
        }
    }

    private fun clientCredentials() {
        thread {
            try {
                log("SOLO BACKEND: token de servicio sin persona (documentado).")
                val issuer = Lab.issuer(this)
                val (code, text) = postForm(
                    "$issuer/protocol/openid-connect/token",
                    mapOf("grant_type" to "client_credentials"),
                    basicAuth = Lab.BACKEND_CLIENT to Lab.BACKEND_SECRET
                )
                log("Client Credentials ($code): $text")
            } catch (e: Exception) {
                log("Error Client Credentials: ${e.message}")
            }
        }
    }

    // ---------- Utilidades ----------

    private fun guardarTokens(access: String?, refresh: String?, id: String?) {
        Lab.tokenStore(this).edit()
            .putString("access_token", access)
            .putString("refresh_token", refresh)
            .putString("id_token", id)
            .apply()
        log("Tokens guardados cifrados en Keystore.")
    }

    private fun userinfo(accessToken: String?) {
        if (accessToken.isNullOrEmpty()) return
        thread {
            try {
                val conn = URL("${Lab.issuer(this)}/protocol/openid-connect/userinfo")
                    .openConnection() as HttpURLConnection
                conn.setRequestProperty("Authorization", "Bearer $accessToken")
                val text = conn.inputStream.bufferedReader().readText()
                log("UserInfo: $text")
                mostrarAtributos(text)
            } catch (e: Exception) {
                log("Error UserInfo: ${e.message}")
            }
        }
    }

    /** Muestra los atributos personales de la sesión (UserInfo + claims del ID token, incluido ci). */
    private fun mostrarAtributos(userinfoJson: String) {
        val sb = StringBuilder("\n—— Atributos personales ——")
        try {
            val ui = JSONObject(userinfoJson)
            val etiquetas = listOf(
                "name" to "Nombre", "given_name" to "Nombre(s)", "family_name" to "Apellidos",
                "preferred_username" to "Usuario", "email" to "Correo", "ci" to "CI",
                "sub" to "Identificador (sub)"
            )
            for ((clave, etiqueta) in etiquetas) {
                if (ui.has(clave)) sb.append("\n$etiqueta: ${ui.optString(clave)}")
            }
            val idToken = Lab.tokenStore(this).getString("id_token", null)
            if (!idToken.isNullOrEmpty()) {
                val payload = idToken.split(".").getOrNull(1)
                if (payload != null) {
                    val claims = JSONObject(
                        String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP))
                    )
                    if (claims.has("ci") && !ui.has("ci")) sb.append("\nCI (ID token): ${claims.optString("ci")}")
                    if (claims.has("acr")) sb.append("\nNivel de aseguramiento (acr): ${claims.optString("acr")}")
                    if (claims.has("auth_time")) sb.append("\nHora de autenticación: ${claims.optLong("auth_time")}")
                }
            }
        } catch (e: Exception) {
            sb.append("\n(No se pudieron leer los atributos: ${e.message})")
        }
        log(sb.toString())
        runOnUiThread { btnSalir.visibility = android.view.View.VISIBLE }
    }

    /** Cierra la sesión en el IdP (end session) y borra los tokens guardados. */
    private fun cerrarSesion() {
        val idToken = Lab.tokenStore(this).getString("id_token", null)
        Lab.tokenStore(this).edit().clear().apply()
        runOnUiThread { btnSalir.visibility = android.view.View.GONE }
        val url = buildString {
            append("${Lab.issuer(this@CasoActivity)}/protocol/openid-connect/logout")
            append("?post_logout_redirect_uri=${URLEncoder.encode(Lab.REDIRECT, "UTF-8")}")
            if (!idToken.isNullOrEmpty()) append("&id_token_hint=$idToken")
        }
        log("Sesión cerrada localmente. Cerrando también en el IdP…")
        CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(url))
    }

    override fun onDestroy() {
        authService?.dispose()
        super.onDestroy()
    }
}
