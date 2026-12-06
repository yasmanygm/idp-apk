package cu.idp.apk

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.browser.customtabs.CustomTabsIntent
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * Caso WebView embebido. NO RECOMENDADO (anti-ejemplo documentado):
 * la app controla la página de login, puede leer lo tecleado y rompe
 * passkeys, SSO y la confianza del navegador del sistema.
 * Se implementa solo para comparar con el Caso 1.
 */
class WebViewActivity : AppCompatActivity() {

    private lateinit var salida: TextView
    private lateinit var webView: WebView
    private lateinit var tarjetaAtributos: LinearLayout
    private lateinit var secAtributos: LinearLayout
    private lateinit var cajaToken: EditText
    private lateinit var cajaJson: EditText
    private lateinit var secToken: LinearLayout
    private lateinit var btnSalir: Button
    private var verifier: String = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = this
        val numeroVisible = intent.getIntExtra("numeroVisible", 8)

        val raiz = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 16), Ui.dp(ctx, 16), Ui.dp(ctx, 16))
        }

        // Cabecera
        val cabecera = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.degradadoCabecera(ctx)
            setPadding(Ui.dp(ctx, 20), Ui.dp(ctx, 18), Ui.dp(ctx, 20), Ui.dp(ctx, 18))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 14) }
        }
        cabecera.addView(TextView(ctx).apply {
            text = "Caso $numeroVisible"
            textSize = 12f
            setTextColor(0xFFE0E7FF.toInt())
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        cabecera.addView(TextView(ctx).apply {
            text = "WebView embebido"
            textSize = 20f
            setTextColor(Color.WHITE)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        cabecera.addView(TextView(ctx).apply {
            text = "NO RECOMENDADO"
            textSize = 11f
            setTextColor(0xFF7F1D1D.toInt())
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = Ui.fondoRedondeado(0xFFFECACA.toInt(), 20, ctx)
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 4), Ui.dp(ctx, 10), Ui.dp(ctx, 4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        })
        raiz.addView(cabecera)

        // Descripción
        val tarjetaDesc = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        tarjetaDesc.addView(Ui.texto(ctx, "El login ocurre dentro de un WebView de la app: la app ve la página y podría leer las credenciales. Anti-ejemplo frente al Caso 1.", 14f, Ui.TEXTO))
        tarjetaDesc.addView(Ui.texto(ctx, "Issuer: ${Lab.issuer(ctx)}", 12f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        })
        raiz.addView(seccion(ctx, "Descripción", tarjetaDesc, expandida = true))

        // WebView con el login
        verifier = generarVerifier()
        val challenge = desafioS256(verifier)
        val issuer = Lab.issuer(ctx)
        val url = "$issuer/protocol/openid-connect/auth" +
            "?client_id=${Lab.CLIENT_ID}&response_type=code&scope=openid%20profile%20email" +
            "&redirect_uri=${URLEncoder.encode(Lab.REDIRECT, "UTF-8")}" +
            "&code_challenge=$challenge&code_challenge_method=S256"

        webView = WebView(ctx).apply {
            settings.javaScriptEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 520)
            ).apply { bottomMargin = Ui.dp(ctx, 12) }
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
        raiz.addView(webView)

        // Atributos personales (visible tras autenticar)
        tarjetaAtributos = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        secAtributos = seccion(ctx, "Atributos personales", tarjetaAtributos, expandida = true)
            .apply { visibility = View.GONE }
        raiz.addView(secAtributos)

        // Token y JSON copiables
        val tarjetaToken = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        tarjetaToken.addView(Ui.titulo(ctx, "Token generado (access token)", 14f))
        cajaToken = EditText(ctx).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Ui.TEXTO)
            background = Ui.fondoRedondeado(0xFFF3F4F6.toInt(), 10, ctx)
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10))
            isFocusable = false
            setTextIsSelectable(true)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 110)
            ).apply { topMargin = Ui.dp(ctx, 6) }
        }
        tarjetaToken.addView(cajaToken)
        tarjetaToken.addView(botonSecundario(ctx, "Copiar token") { copiar("Token", cajaToken.text.toString()) })
        tarjetaToken.addView(Ui.titulo(ctx, "JSON del token", 14f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 10) }
        })
        cajaJson = EditText(ctx).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Ui.TEXTO)
            background = Ui.fondoRedondeado(0xFFF3F4F6.toInt(), 10, ctx)
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 10))
            isFocusable = false
            setTextIsSelectable(true)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 180)
            ).apply { topMargin = Ui.dp(ctx, 6) }
        }
        tarjetaToken.addView(cajaJson)
        tarjetaToken.addView(botonSecundario(ctx, "Copiar JSON") { copiar("JSON", cajaJson.text.toString()) })
        secToken = seccion(ctx, "Token y JSON", tarjetaToken, expandida = true)
            .apply { visibility = View.GONE }
        raiz.addView(secToken)

        // Registro técnico
        salida = TextView(ctx).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(0xFFE5E7EB.toInt())
            background = Ui.fondoRedondeado(0xFF111827.toInt(), 12, ctx)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 12))
        }
        raiz.addView(seccion(ctx, "Registro técnico", salida, expandida = true))

        // Cerrar sesión
        btnSalir = Button(ctx).apply {
            text = "Cerrar sesión"
            textSize = 15f
            setTextColor(Ui.PELIGRO)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = Ui.fondoRedondeado(0xFFFEE2E2.toInt(), 14, ctx)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 10) }
            visibility = View.GONE
            setOnClickListener { cerrarSesion() }
        }
        raiz.addView(btnSalir)

        // Volver al menú
        raiz.addView(Button(ctx).apply {
            text = "Volver al menú de casos"
            textSize = 15f
            setTextColor(Ui.PRIMARIO)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = Ui.fondoRedondeado(0xFFE0E7FF.toInt(), 14, ctx)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { finish() }
        })

        setContentView(ScrollView(ctx).apply { addView(raiz) })
        log("Caso $numeroVisible listo. Login dentro de un WebView: la app ve la página y podría leer las credenciales.")
    }

    /** Sección recogible: cabecera tocable que despliega o recoge el cuerpo. */
    private fun seccion(ctx: android.content.Context, titulo: String, cuerpo: View, expandida: Boolean): LinearLayout {
        val contenedor = Ui.tarjeta(ctx)
        val flecha = TextView(ctx).apply {
            text = if (expandida) "▾" else "▸"
            textSize = 16f
            setTextColor(Ui.PRIMARIO)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cab = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            addView(Ui.titulo(ctx, titulo, 16f).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(flecha)
        }
        cuerpo.visibility = if (expandida) View.VISIBLE else View.GONE
        cab.setOnClickListener {
            val abrir = cuerpo.visibility != View.VISIBLE
            cuerpo.visibility = if (abrir) View.VISIBLE else View.GONE
            flecha.text = if (abrir) "▾" else "▸"
        }
        contenedor.addView(cab)
        contenedor.addView(cuerpo.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        })
        return contenedor
    }

    private fun botonSecundario(ctx: android.content.Context, texto: String, accion: () -> Unit): Button =
        Button(ctx).apply {
            text = texto
            textSize = 13f
            setTextColor(Ui.PRIMARIO)
            background = Ui.fondoRedondeado(0xFFE0E7FF.toInt(), 12, ctx)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 8), Ui.dp(ctx, 12), Ui.dp(ctx, 8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 6) }
            setOnClickListener { accion() }
        }

    private fun copiar(etiqueta: String, texto: String) {
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(etiqueta, texto))
        log("$etiqueta copiado al portapapeles.")
    }

    private fun log(msg: String) {
        runOnUiThread { salida.append("\n$msg") }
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

    private fun jsonDeJwt(jwt: String): String = try {
        val payload = jwt.split(".").getOrNull(1) ?: return "(sin payload)"
        JSONObject(String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))).toString(2)
    } catch (e: Exception) { "(sin payload)" }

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
                log("Intercambio manual (${conn.responseCode}).")
                if (conn.responseCode == 200) {
                    val j = JSONObject(text)
                    Lab.tokenStore(this).edit()
                        .putString("access_token", j.optString("access_token"))
                        .putString("refresh_token", j.optString("refresh_token"))
                        .putString("id_token", j.optString("id_token"))
                        .apply()
                    log("Login por WebView OK (recuerda: no recomendado).")
                    mostrarAtributos(j.optString("access_token"))
                } else {
                    log("Error de intercambio: $text")
                }
            } catch (e: Exception) {
                log("Error WebView: ${e.message}")
            }
        }
    }

    /** Tras el login: oculta el WebView y muestra atributos + token/JSON. */
    private fun mostrarAtributos(accessToken: String) {
        thread {
            try {
                val conn = URL("${Lab.issuer(this)}/protocol/openid-connect/userinfo")
                    .openConnection() as HttpURLConnection
                conn.setRequestProperty("Authorization", "Bearer $accessToken")
                val text = conn.inputStream.bufferedReader().readText()
                val u = JSONObject(text)
                log("UserInfo (JSON):\n${u.toString(2)}")
                runOnUiThread {
                    webView.visibility = View.GONE
                    tarjetaAtributos.removeAllViews()
                    fun fila(etiqueta: String, valor: String) {
                        tarjetaAtributos.addView(Ui.texto(this, etiqueta, 12f))
                        tarjetaAtributos.addView(Ui.texto(this, valor.ifEmpty { "—" }, 15f, Ui.TEXTO).apply {
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = Ui.dp(this@WebViewActivity, 8) }
                        })
                    }
                    fila("Nombre", u.optString("name"))
                    fila("Usuario", u.optString("preferred_username"))
                    fila("CI", u.optString("ci"))
                    fila("Correo", u.optString("email"))
                    fila("Nombre(s)", u.optString("given_name"))
                    fila("Apellido(s)", u.optString("family_name"))
                    fila("sub", u.optString("sub"))
                    secAtributos.visibility = View.VISIBLE
                    cajaToken.setText(accessToken)
                    cajaJson.setText(jsonDeJwt(accessToken))
                    secToken.visibility = View.VISIBLE
                    btnSalir.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                log("Error UserInfo: ${e.message}")
            }
        }
    }

    private fun cerrarSesion() {
        val idToken = Lab.tokenStore(this).getString("id_token", null)
        Lab.tokenStore(this).edit().clear().apply()
        val url = buildString {
            append("${Lab.issuer(this@WebViewActivity)}/protocol/openid-connect/logout")
            append("?client_id=${Lab.CLIENT_ID}")
            append("&post_logout_redirect_uri=${URLEncoder.encode(Lab.REDIRECT, "UTF-8")}")
            if (!idToken.isNullOrEmpty()) append("&id_token_hint=$idToken")
        }
        log("Sesión cerrada localmente. Cerrando también en el IdP…")
        CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(url))
        finish()
    }
}
