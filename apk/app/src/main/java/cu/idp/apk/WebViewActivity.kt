package cu.idp.apk

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * Caso 10 — WebView embebido. NO RECOMENDADO (anti-ejemplo documentado):
 * la app controla la página de login, puede leer lo tecleado y rompe
 * passkeys, SSO y la confianza del navegador del sistema.
 * Se implementa solo para comparar con el Caso 1.
 */
class WebViewActivity : AppCompatActivity() {

    private lateinit var salida: TextView
    private lateinit var webView: WebView
    private var verifier: String = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }
        layout.addView(TextView(this).apply {
            text = "Caso ${intent.getIntExtra("numeroVisible", 10)}: WebView embebido [NO RECOMENDADO]"
            textSize = 18f
        })
        salida = TextView(this).apply { textSize = 13f }
        layout.addView(salida)

        verifier = generarVerifier()
        val challenge = desafioS256(verifier)
        val issuer = Lab.issuer(this)
        val url = "$issuer/protocol/openid-connect/auth" +
            "?client_id=${Lab.CLIENT_ID}&response_type=code&scope=openid%20profile%20email" +
            "&redirect_uri=${URLEncoder.encode(Lab.REDIRECT, "UTF-8")}" +
            "&code_challenge=$challenge&code_challenge_method=S256"

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val u = request.url.toString()
                    if (u.startsWith(Lab.REDIRECT)) {
                        val code = Uri.parse(u).getQueryParameter("code")
                        log("Código interceptado en el WebView. Intercambiando (PKCE)…")
                        if (code != null) intercambiar(code)
                        return true
                    }
                    return false
                }
            }
            loadUrl(url)
        }
        layout.addView(webView)
        setContentView(layout)
        log("Login dentro de un WebView: la app ve la página y podría leer las credenciales.")
    }

    private fun log(msg: String) {
        runOnUiThread { salida.append("\n$msg") }
    }

    /** Tras el login: oculta el WebView y muestra atributos + JSON del token. */
    private fun mostrarAtributos(accessToken: String) {
        thread {
            try {
                val conn = URL("${Lab.issuer(this)}/protocol/openid-connect/userinfo")
                    .openConnection() as HttpURLConnection
                conn.setRequestProperty("Authorization", "Bearer $accessToken")
                val text = conn.inputStream.bufferedReader().readText()
                val u = JSONObject(text)
                val payload = accessToken.split(".").getOrNull(1)
                val jwtJson = try {
                    JSONObject(String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))).toString(2)
                } catch (e: Exception) { "(sin payload)" }
                runOnUiThread {
                    webView.visibility = android.view.View.GONE
                    salida.text = buildString {
                        appendLine("Login por WebView OK (recuerda: no recomendado).")
                        appendLine()
                        appendLine("Atributos personales:")
                        appendLine("Nombre: ${u.optString("name")}")
                        appendLine("Usuario: ${u.optString("preferred_username")}")
                        appendLine("CI: ${u.optString("ci")}")
                        appendLine("Correo: ${u.optString("email")}")
                        appendLine("Nombre(s): ${u.optString("given_name")}")
                        appendLine("Apellido(s): ${u.optString("family_name")}")
                        appendLine("sub: ${u.optString("sub")}")
                        appendLine()
                        appendLine("UserInfo (JSON):")
                        appendLine(u.toString(2))
                        appendLine()
                        appendLine("Access token (JSON):")
                        appendLine(jwtJson)
                    }
                }
            } catch (e: Exception) {
                log("Error UserInfo: ${e.message}")
            }
        }
    }

    private fun generarVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun desafioS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun intercambiar(code: String) {
        thread {
            try {
                val issuer = Lab.issuer(this)
                val conn = URL("$issuer/protocol/openid-connect/token")
                    .openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                val body = listOf(
                    "grant_type" to "authorization_code",
                    "client_id" to Lab.CLIENT_ID,
                    "code" to code,
                    "redirect_uri" to Lab.REDIRECT,
                    "code_verifier" to verifier
                ).joinToString("&") {
                    "${URLEncoder.encode(it.first, "UTF-8")}=${URLEncoder.encode(it.second, "UTF-8")}"
                }
                OutputStreamWriter(conn.outputStream).use { it.write(body) }
                val text = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.readText() ?: ""
                log("Token (${conn.responseCode}): $text")
                if (conn.responseCode == 200) {
                    val j = JSONObject(text)
                    Lab.tokenStore(this).edit()
                        .putString("access_token", j.optString("access_token"))
                        .putString("refresh_token", j.optString("refresh_token"))
                        .putString("id_token", j.optString("id_token"))
                        .apply()
                    log("Login por WebView OK (recuerda: no recomendado).")
                    mostrarAtributos(j.optString("access_token"))
                }
            } catch (e: Exception) {
                log("Error WebView: ${e.message}")
            }
        }
    }
}
