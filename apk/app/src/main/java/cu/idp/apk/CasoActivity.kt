package cu.idp.apk

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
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
 * Tras autenticar muestra siempre los atributos personales y el cierre de sesión.
 */
class CasoActivity : AppCompatActivity() {

    private lateinit var salida: TextView
    private lateinit var tarjetaAtributos: LinearLayout
    private lateinit var secAtributos: LinearLayout
    private lateinit var tarjetaToken: LinearLayout
    private lateinit var secToken: LinearLayout
    private lateinit var cajaToken: EditText
    private lateinit var cajaJson: EditText
    private lateinit var btnSalir: Button
    private lateinit var tarjetaCiba: LinearLayout
    private lateinit var secCiba: LinearLayout
    private lateinit var txtCibaMensaje: TextView
    private lateinit var txtCibaUsuario: TextView
    private lateinit var txtCibaEstado: TextView
    private lateinit var btnAprobarCiba: Button
    private lateinit var btnDenegarCiba: Button
    private lateinit var secDevice: LinearLayout
    private lateinit var txtDeviceCodigo: TextView
    private lateinit var txtDeviceUri: TextView
    private var deviceUriCompleta: String = ""
    private var cibaIssuer: String? = null
    private var cibaAuthReqId: String? = null
    @Volatile private var cibaPolling = false
    private var authService: AuthorizationService? = null
    private var caso: Int = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        caso = intent.getIntExtra("caso", 1)
        val ctx = this
        val info = CASOS.first { it.numero == caso }

        val raiz = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.FONDO)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 16), Ui.dp(ctx, 16), Ui.dp(ctx, 24))
        }

        // Cabecera del caso
        val cabecera = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.degradadoCabecera(ctx)
            setPadding(Ui.dp(ctx, 20), Ui.dp(ctx, 18), Ui.dp(ctx, 20), Ui.dp(ctx, 18))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 14) }
        }
        cabecera.addView(TextView(ctx).apply {
            text = "Caso ${intent.getIntExtra("numeroVisible", info.numero)}"
            textSize = 12f
            setTextColor(0xFFE0E7FF.toInt())
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        cabecera.addView(TextView(ctx).apply {
            text = info.titulo
            textSize = 20f
            setTextColor(Color.WHITE)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        cabecera.addView(Ui.chip(ctx, info.etiqueta).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        })
        raiz.addView(cabecera)

        // Descripción (sección recogible)
        val cuerpoDesc = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        cuerpoDesc.addView(Ui.texto(ctx, descripcion(caso), 14f, Ui.TEXTO))
        cuerpoDesc.addView(Ui.texto(ctx, "Issuer: ${Lab.issuer(ctx)}", 12f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 6) }
        })
        raiz.addView(seccion(ctx, "Descripción", cuerpoDesc, expandida = true))

        // Campos del anti-ejemplo ROPC
        val userInput = EditText(ctx).apply {
            hint = "Usuario"; setText("ciudadano")
            setTextColor(Ui.TEXTO)
            setHintTextColor(Ui.SECUNDARIO)
            background = Ui.fondoCampo(ctx)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 10))
        }
        val passInput = EditText(ctx).apply {
            hint = "Contraseña"; setText("ciudadano")
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Ui.TEXTO)
            setHintTextColor(Ui.SECUNDARIO)
            background = Ui.fondoCampo(ctx)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8); bottomMargin = Ui.dp(ctx, 8) }
        }
        if (caso == 9) { raiz.addView(userInput); raiz.addView(passInput) }

        // Botón principal
        val boton = Button(ctx).apply {
            text = when (caso) {
                1 -> "Iniciar sesión (Code + PKCE)"
                2 -> "Entrar sin contraseña (WebAuthn)"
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
            textSize = 16f
            setTextColor(Color.WHITE)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = Ui.degradadoBoton(ctx)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 14), Ui.dp(ctx, 16), Ui.dp(ctx, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 12) }
            setOnClickListener {
                when (caso) {
                    1 -> flujoNavegador(registrations = false, kcAction = null)
                    2 -> flujoNavegador(registrations = false, kcAction = null)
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
        raiz.addView(boton)

        // Tarjeta de aprobación CIBA (solo Caso 7; visible tras la petición backchannel)
        tarjetaCiba = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        tarjetaCiba.addView(Ui.titulo(ctx, "Solicitud de aprobación", 15f))
        tarjetaCiba.addView(Ui.texto(ctx, "Mensaje de operación", 12f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        })
        txtCibaMensaje = Ui.texto(ctx, "—", 15f, Ui.TEXTO).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        tarjetaCiba.addView(txtCibaMensaje)
        tarjetaCiba.addView(Ui.texto(ctx, "Usuario", 12f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        })
        txtCibaUsuario = Ui.texto(ctx, "—", 14f, Ui.TEXTO)
        tarjetaCiba.addView(txtCibaUsuario)
        txtCibaEstado = Ui.texto(ctx, "Estado: esperando solicitud…", 13f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 10); bottomMargin = Ui.dp(ctx, 10) }
        }
        tarjetaCiba.addView(txtCibaEstado)
        btnAprobarCiba = Button(ctx).apply {
            text = "Aprobar en este teléfono"
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = Ui.degradadoBoton(ctx)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 8) }
            setOnClickListener { decidirCiba(apruebo = true) }
        }
        tarjetaCiba.addView(btnAprobarCiba)
        btnDenegarCiba = Button(ctx).apply {
            text = "Denegar"
            textSize = 15f
            setTextColor(Ui.PELIGRO)
            background = Ui.fondoRedondeado(Color.WHITE, 14, ctx)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { decidirCiba(apruebo = false) }
        }
        tarjetaCiba.addView(btnDenegarCiba)
        secCiba = seccion(ctx, "Aprobación en este teléfono", tarjetaCiba, expandida = true)
            .apply { visibility = View.GONE }
        if (caso == 7) raiz.addView(secCiba)

        // Tarjeta del Device Flow (solo Caso 6): código en grande y URI copiable
        val tarjetaDevice = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        tarjetaDevice.addView(Ui.texto(ctx, "Código de usuario (escríbelo en la página de aprobación)", 12f))
        txtDeviceCodigo = Ui.texto(ctx, "—", 30f, Ui.TEXTO).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
        }
        tarjetaDevice.addView(txtDeviceCodigo)
        tarjetaDevice.addView(Ui.texto(ctx, "Página de aprobación", 12f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        })
        txtDeviceUri = Ui.texto(ctx, "—", 13f, Ui.TEXTO).apply { typeface = Typeface.MONOSPACE }
        tarjetaDevice.addView(txtDeviceUri)
        tarjetaDevice.addView(Button(ctx).apply {
            text = "Copiar URI completa (con el código puesto)"
            textSize = 14f
            setTextColor(Color.WHITE)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = Ui.degradadoBoton(ctx)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 10) }
            setOnClickListener {
                if (deviceUriCompleta.isNotEmpty()) copiar("URI de aprobación", deviceUriCompleta)
                else log("Aún no hay URI: pulsa «Iniciar Device Flow».")
            }
        })
        secDevice = seccion(ctx, "Código para aprobar en otro dispositivo", tarjetaDevice, expandida = true)
            .apply { visibility = View.GONE }
        if (caso == 6) raiz.addView(secDevice)

        if (caso == 2) {
            raiz.addView(Button(ctx).apply {
                text = "Registrar credencial WebAuthn"
                textSize = 14f
                setTextColor(Ui.PRIMARIO)
                background = Ui.fondoRedondeado(0xFFE0E7FF.toInt(), 12, ctx)
                setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 10), Ui.dp(ctx, 16), Ui.dp(ctx, 10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = Ui.dp(ctx, 12) }
                setOnClickListener {
                    log("Registro WebAuthn: tras iniciar sesión se pedirá la credencial.")
                    flujoNavegador(registrations = false, kcAction = "webauthn-register-passwordless")
                }
            })
        }

        // Sección de atributos personales (recogible; visible tras autenticar)
        tarjetaAtributos = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        secAtributos = seccion(ctx, "Atributos personales", tarjetaAtributos, expandida = true)
            .apply { visibility = View.GONE }
        raiz.addView(secAtributos)

        // Sección de token: cuadros copiables del token y su JSON (recogible)
        tarjetaToken = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        tarjetaToken.addView(Ui.titulo(ctx, "Token generado (access token)", 14f))
        cajaToken = EditText(ctx).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Ui.TEXTO)
            background = Ui.fondoRedondeado(0xFFF3F4F6.toInt(), 10, ctx)
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 8), Ui.dp(ctx, 10), Ui.dp(ctx, 8))
            isFocusable = false
            setTextIsSelectable(true)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        }
        tarjetaToken.addView(cajaToken)
        tarjetaToken.addView(Button(ctx).apply {
            text = "Copiar token"
            textSize = 13f
            setTextColor(Ui.PRIMARIO)
            background = Ui.fondoRedondeado(0xFFE0E7FF.toInt(), 10, ctx)
            setOnClickListener { copiar("token", cajaToken.text.toString()) }
        })
        tarjetaToken.addView(Ui.titulo(ctx, "JSON del token", 14f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 14) }
        })
        cajaJson = EditText(ctx).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Ui.TEXTO)
            background = Ui.fondoRedondeado(0xFFF3F4F6.toInt(), 10, ctx)
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 8), Ui.dp(ctx, 10), Ui.dp(ctx, 8))
            isFocusable = false
            setTextIsSelectable(true)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        }
        tarjetaToken.addView(cajaJson)
        tarjetaToken.addView(Button(ctx).apply {
            text = "Copiar JSON"
            textSize = 13f
            setTextColor(Ui.PRIMARIO)
            background = Ui.fondoRedondeado(0xFFE0E7FF.toInt(), 10, ctx)
            setOnClickListener { copiar("JSON del token", cajaJson.text.toString()) }
        })
        secToken = seccion(ctx, "Token y JSON", tarjetaToken, expandida = true)
            .apply { visibility = View.GONE }
        raiz.addView(secToken)

        btnSalir = Button(ctx).apply {
            text = "Cerrar sesión"
            textSize = 15f
            setTextColor(Ui.PELIGRO)
            background = Ui.fondoRedondeado(Color.WHITE, 14, ctx)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 12) }
            visibility = View.GONE
            setOnClickListener { cerrarSesion() }
        }
        raiz.addView(btnSalir)

        // Panel de registro técnico (sección recogible)
        salida = TextView(ctx).apply {
            textSize = 12f
            setTextColor(0xFFE2E8F0.toInt())
            typeface = Typeface.MONOSPACE
            background = Ui.fondoRedondeado(0xFF0F172A.toInt(), 14, ctx)
            setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 12), Ui.dp(ctx, 14), Ui.dp(ctx, 12))
        }
        raiz.addView(seccion(ctx, "Registro técnico", salida, expandida = true))

        // Última sección: código utilizado para autenticar (recogible)
        val cuerpoCodigo = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val cajaCodigo = EditText(ctx).apply {
            setText(codigoDelCaso(caso))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Ui.TEXTO)
            background = Ui.fondoRedondeado(0xFFF3F4F6.toInt(), 10, ctx)
            setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 8), Ui.dp(ctx, 10), Ui.dp(ctx, 8))
            isFocusable = false
            setTextIsSelectable(true)
        }
        cuerpoCodigo.addView(cajaCodigo)
        cuerpoCodigo.addView(Button(ctx).apply {
            text = "Copiar código"
            textSize = 13f
            setTextColor(Ui.PRIMARIO)
            background = Ui.fondoRedondeado(0xFFE0E7FF.toInt(), 10, ctx)
            setOnClickListener { copiar("código del caso", cajaCodigo.text.toString()) }
        })
        raiz.addView(seccion(ctx, "Código de autenticación (Kotlin)", cuerpoCodigo, expandida = false))

        // Botón para volver al menú de casos
        raiz.addView(Button(ctx).apply {
            text = "Volver al menú de casos"
            textSize = 15f
            setTextColor(Ui.PRIMARIO)
            background = Ui.fondoRedondeado(Color.WHITE, 14, ctx)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 12) }
            setOnClickListener { finish() }
        })

        setContentView(ScrollView(ctx).apply { addView(raiz) })

        log("Caso ${intent.getIntExtra("numeroVisible", info.numero)} listo.")
        procesarRespuesta(intent)
        val guardado = Lab.tokenStore(ctx).getString("access_token", null)
        if (!guardado.isNullOrEmpty() && caso == 5) {
            log("Hay una sesión guardada. Desbloquea con biometría o PIN para verla.")
        } else if (!guardado.isNullOrEmpty() && caso in 1..4) {
            log("Sesión existente: cargando atributos…")
            userinfo(guardado)
        }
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
        val cabecera = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            addView(Ui.titulo(ctx, titulo, 15f).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(flecha)
        }
        cuerpo.visibility = if (expandida) View.VISIBLE else View.GONE
        cuerpo.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = Ui.dp(ctx, 10) }
        cabecera.setOnClickListener {
            val visible = cuerpo.visibility == View.VISIBLE
            cuerpo.visibility = if (visible) View.GONE else View.VISIBLE
            flecha.text = if (visible) "▸" else "▾"
        }
        contenedor.addView(cabecera)
        contenedor.addView(cuerpo)
        return contenedor
    }

    /** Fragmento crítico de código de cada caso, para mostrarlo en la demostración. */
    private fun codigoDelCaso(c: Int): String = when (c) {
        1 -> """
// 1) URL de autorización con PKCE S256 (Custom Tab)
val url = "${'$'}issuer/protocol/openid-connect/auth" +
  "?client_id=apk&response_type=code" +
  "&scope=openid profile email" +
  "&redirect_uri=cu.idp.apk:/oauth2callback" +
  "&code_challenge=${'$'}challenge&code_challenge_method=S256"
CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(url))

// 2) Retorno por deep link: llega el código
val codigo = intent.data?.getQueryParameter("code")

// 3) Intercambio código -> tokens con el verificador
postForm("${'$'}issuer/protocol/openid-connect/token", mapOf(
  "grant_type" to "authorization_code",
  "code" to codigo,
  "redirect_uri" to "cu.idp.apk:/oauth2callback",
  "client_id" to "apk",
  "code_verifier" to verifier))
""".trimIndent()
        2 -> """
// WebAuthn passwordless: kc_action en la URL de autorización
// (requiere el flujo browser-webauthn en el realm)
val url = "${'$'}issuer/protocol/openid-connect/auth?client_id=apk" +
  "&response_type=code&code_challenge=${'$'}challenge" +
  "&code_challenge_method=S256" +
  "&kc_action=webauthn-register-passwordless"
""".trimIndent()
        3 -> """
// Registro: endpoint /registrations (forma de Keycloak 17)
val url = "${'$'}issuer/protocol/openid-connect/registrations" +
  "?client_id=apk&response_type=code" +
  "&code_challenge=${'$'}challenge&code_challenge_method=S256"
""".trimIndent()
        4 -> """
// Recuperación: flujo reset-credentials del IdP
val url = "${'$'}issuer/login-actions/reset-credentials?client_id=apk"
CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(url))
""".trimIndent()
        5 -> """
// Biometría local: desbloquea el token guardado en Keystore
BiometricPrompt(this, executor, callback).authenticate(promptInfo)
// al autenticar: userinfo(tokenGuardado)
""".trimIndent()
        6 -> """
// Device Flow: pedir código de dispositivo
postForm("${'$'}issuer/protocol/openid-connect/auth/device",
  mapOf("client_id" to "apk", "scope" to "openid profile email"))
// sondear el token con device_code hasta authorization_pending = false
""".trimIndent()
        7 -> """
// CIBA 1) petición backchannel con mensaje de operación
val (c, t) = postForm("${'$'}issuer/protocol/openid-connect/ext/ciba/auth",
  mapOf("scope" to "openid profile email", "login_hint" to "ciudadano",
        "binding_message" to "Aprobar acceso…"),
  basicAuth = "apk-ciba" to "ciba-secret")
val authReqId = JSONObject(t).getString("auth_req_id")
val interval = JSONObject(t).optInt("interval", 5)

// 2) verificar la solicitud y mostrar la tarjeta en el teléfono
getJson("${'$'}issuer/ciba-lab/pending/${'$'}authReqId")
// botones «Aprobar en este teléfono» / «Denegar»:
postVacio("${'$'}issuer/ciba-lab/approve/${'$'}authReqId")
postVacio("${'$'}issuer/ciba-lab/deny/${'$'}authReqId")

// 3) sondeo del token hasta la decisión
postForm("${'$'}issuer/protocol/openid-connect/token",
  mapOf("grant_type" to "urn:openid:params:grant-type:ciba",
        "auth_req_id" to authReqId),
  basicAuth = "apk-ciba" to "ciba-secret")
// authorization_pending: seguir · access_denied: detener
""".trimIndent()
        8 -> """
// Token Exchange (vía backend confidencial)
postForm("${'$'}issuer/protocol/openid-connect/token", mapOf(
  "grant_type" to "urn:ietf:params:oauth:grant-type:token-exchange",
  "subject_token" to token, "audience" to "apk"),
  basicAuth = "apk-backend" to "backend-secret")
""".trimIndent()
        9 -> """
// ROPC (NO RECOMENDADO): la contraseña se teclea en la app
postForm("${'$'}issuer/protocol/openid-connect/token", mapOf(
  "grant_type" to "password", "client_id" to "apk-ropc",
  "username" to user, "password" to pass, "scope" to "openid"))
""".trimIndent()
        10 -> """
// WebView (NO RECOMENDADO): la credencial queda expuesta a la app
webView.loadUrl(urlDeAutorizacion)
// intercepta la redirección y extrae el código
""".trimIndent()
        11 -> """
// Client Credentials (solo backend): token sin persona
postForm("${'$'}issuer/protocol/openid-connect/token",
  mapOf("grant_type" to "client_credentials"),
  basicAuth = "apk-backend" to "backend-secret")
""".trimIndent()
        else -> ""
    }

    private fun descripcion(c: Int): String = when (c) {
        1 -> "Authorization Code + PKCE S256 en Custom Tab. La credencial nunca toca la app."
        2 -> "En Keycloak 17 no hay UI de passkeys: se usa WebAuthn Passwordless con kc_action de registro. Requiere el flujo WebAuthn configurado en el realm (ver docs/casos/2-webauthn)."
        3 -> "Abre el endpoint /registrations del IdP (forma propia de Keycloak 17) en el navegador del sistema."
        4 -> "Abre el flujo reset-credentials del IdP en el navegador del sistema."
        5 -> "Tras un login del Caso 1, los tokens quedan cifrados en Keystore; la biometría del teléfono los desbloquea localmente."
        6 -> "La app muestra un código de usuario; la persona lo introduce en otro dispositivo y la app sondea el token."
        7 -> "CIBA: la app pide aprobación con mensaje de operación (cliente confidencial apk-ciba, modo poll). La solicitud se aprueba o deniega en este mismo teléfono mediante el canal de laboratorio del IdP (/ciba-lab); el sondeo recoge los tokens tras la decisión."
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
        // Flujo manual Code + PKCE en Custom Tab con retorno por deep link (cu.idp.apk:/oauth2callback)
        val issuer = Lab.issuer(this)
        val verifier = generarAleatorio()
        val challenge = desafioS256(verifier)
        val state = generarAleatorio()
        Lab.prefs(this).edit()
            .putString("pkce_verifier", verifier)
            .putString("pkce_state", state)
            .apply()
        val endpoint = if (registrations) "registrations" else "auth"
        val url = buildString {
            append("$issuer/protocol/openid-connect/$endpoint")
            append("?client_id=${Lab.CLIENT_ID}")
            append("&response_type=code")
            append("&scope=${URLEncoder.encode("openid profile email", "UTF-8")}")
            append("&redirect_uri=${URLEncoder.encode(Lab.REDIRECT, "UTF-8")}")
            append("&code_challenge=$challenge")
            append("&code_challenge_method=S256")
            append("&state=$state")
            if (kcAction != null) append("&kc_action=$kcAction")
        }
        log("Abriendo navegador del sistema (Custom Tab)…")
        CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(url))
    }

    private fun generarAleatorio(): String {
        val bytes = ByteArray(32)
        java.security.SecureRandom().nextBytes(bytes)
        return android.util.Base64.encodeToString(
            bytes, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
        )
    }

    private fun desafioS256(verifier: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())
        return android.util.Base64.encodeToString(
            digest, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        procesarRespuesta(intent)
    }

    /** Procesa el retorno del navegador (código de autorización) venga por onCreate u onNewIntent. */
    private fun procesarRespuesta(intent: Intent) {
        val claves = intent.extras?.keySet()?.joinToString(",") ?: "sin extras"
        log("Retorno recibido. Acción: ${intent.action} · Datos: ${intent.data} · Extras: $claves")
        val response = AuthorizationResponse.fromIntent(intent)
        if (response == null) {
            // Respaldo: código en el enlace de retorno (deep link)
            val codigo = intent.data?.getQueryParameter("code")
            if (!codigo.isNullOrEmpty()) {
                log("Código en el enlace de retorno. Intercambio manual (PKCE)…")
                intercambioManual(codigo)
                return
            }
        }
        val ex = AuthorizationException.fromIntent(intent)
        if (response != null) {
            log("Código recibido. Intercambiando por tokens (PKCE)…")
            if (authService == null) authService = AuthorizationService(this)
            authService!!.performTokenRequest(response.createTokenExchangeRequest()) { tokenResponse, tokenEx ->
                if (tokenResponse != null) {
                    guardarTokens(tokenResponse.accessToken, tokenResponse.refreshToken, tokenResponse.idToken)
                    log("Login OK.")
                    log("ACCESS TOKEN:\n${tokenResponse.accessToken}")
                    log("ID TOKEN:\n${tokenResponse.idToken}")
                    log("REFRESH TOKEN:\n${tokenResponse.refreshToken}")
                    userinfo(tokenResponse.accessToken)
                } else {
                    log("Error de token: ${tokenEx?.error} ${tokenEx?.errorDescription}")
                }
            }
        } else if (ex != null) {
            log("Error de autorización: ${ex.error} ${ex.errorDescription}")
        }
    }

    /** Intercambio código→tokens manual con el verificador PKCE guardado (respaldo). */
    private fun intercambioManual(codigo: String) {
        thread {
            try {
                val verifier = Lab.prefs(this).getString("pkce_verifier", null)
                if (verifier.isNullOrEmpty()) {
                    log("Sin verificador PKCE guardado: repite el inicio de sesión.")
                    return@thread
                }
                val (code, text) = postForm(
                    "${Lab.issuer(this)}/protocol/openid-connect/token",
                    mapOf(
                        "grant_type" to "authorization_code",
                        "code" to codigo,
                        "redirect_uri" to Lab.REDIRECT,
                        "client_id" to Lab.CLIENT_ID,
                        "code_verifier" to verifier
                    )
                )
                log("Intercambio manual ($code): ${text.take(200)}")
                if (code == 200) {
                    val j = JSONObject(text)
                    guardarTokens(j.optString("access_token"), j.optString("refresh_token"), j.optString("id_token"))
                    log("Login OK (manual).")
                    log("ACCESS TOKEN:\n${j.optString("access_token")}")
                    userinfo(j.optString("access_token"))
                }
            } catch (e: Exception) {
                log("Error en intercambio manual: ${e.message}")
            }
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
        val autenticadores = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val can = BiometricManager.from(this).canAuthenticate(autenticadores)
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            log("Desbloqueo no disponible en este dispositivo (código $can).")
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val token = Lab.tokenStore(this@CasoActivity).getString("access_token", null)
                    if (token == null) {
                        log("No hay token guardado: haz primero el Caso 1.")
                    } else {
                        log("Desbloqueo OK. Usando la sesión guardada…")
                        usarSesionGuardada(token)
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
                .setAllowedAuthenticators(autenticadores)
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
                val verifier = generarAleatorio()
                val (code, text) = postForm(
                    "$issuer/protocol/openid-connect/auth/device",
                    mapOf(
                        "client_id" to Lab.CLIENT_ID,
                        "scope" to "openid profile email",
                        "code_challenge" to desafioS256(verifier),
                        "code_challenge_method" to "S256"
                    )
                )
                log("Device authorization ($code): $text")
                val json = JSONObject(text)
                val deviceCode = json.getString("device_code")
                var interval = json.optInt("interval", 5)
                log("Introduce el código ${json.getString("user_code")} en ${json.getString("verification_uri")}")
                json.optString("verification_uri_complete").takeIf { it.isNotEmpty() }?.let {
                    log("O abre directamente: $it")
                }
                deviceUriCompleta = json.optString("verification_uri_complete")
                runOnUiThread {
                    txtDeviceCodigo.text = json.getString("user_code")
                    txtDeviceUri.text = json.getString("verification_uri")
                    secDevice.visibility = View.VISIBLE
                }
                while (true) {
                    Thread.sleep(interval * 1000L)
                    val (c2, t2) = postForm(
                        "$issuer/protocol/openid-connect/token",
                        mapOf(
                            "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                            "device_code" to deviceCode,
                            "client_id" to Lab.CLIENT_ID,
                            "code_verifier" to verifier
                        )
                    )
                    if (c2 == 200) {
                        val j = JSONObject(t2)
                        guardarTokens(j.optString("access_token"), j.optString("refresh_token"), j.optString("id_token"))
                        log("Device Flow OK. Access token: ${j.optString("access_token").take(24)}…")
                        userinfo(j.optString("access_token"))
                        break
                    } else if (t2.contains("slow_down")) {
                        interval += 5
                        log("Sondeo demasiado rápido: intervalo a ${interval}s.")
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

    /** GET JSON simple (sin cabeceras extra). */
    private fun getJson(url: String): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText() ?: ""
        return code to text
    }

    /** POST sin cuerpo (decisiones del canal /ciba-lab). */
    private fun postVacio(url: String): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(0)
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText() ?: ""
        return code to text
    }

    /** Muestra la tarjeta de aprobación CIBA con los datos verificados de la solicitud. */
    private fun mostrarTarjetaCiba(issuer: String, authReqId: String, usuario: String, mensaje: String, estado: String) {
        cibaIssuer = issuer
        cibaAuthReqId = authReqId
        runOnUiThread {
            txtCibaMensaje.text = mensaje
            txtCibaUsuario.text = usuario
            txtCibaEstado.text = "Estado: $estado — decide en este teléfono."
            btnAprobarCiba.isEnabled = true
            btnDenegarCiba.isEnabled = true
            secCiba.visibility = View.VISIBLE
        }
    }

    private fun actualizarEstadoCiba(texto: String) {
        runOnUiThread { txtCibaEstado.text = "Estado: $texto" }
    }

    private fun botonesCibaHabilitados(habilitados: Boolean) {
        runOnUiThread {
            btnAprobarCiba.isEnabled = habilitados
            btnDenegarCiba.isEnabled = habilitados
        }
    }

    /** Envía la decisión (aprobar/denegar) al canal de laboratorio del IdP. */
    private fun decidirCiba(apruebo: Boolean) {
        val issuer = cibaIssuer
        val authReqId = cibaAuthReqId
        if (issuer == null || authReqId == null) {
            log("CIBA: no hay solicitud activa que decidir.")
            return
        }
        botonesCibaHabilitados(false)
        thread {
            try {
                val accion = if (apruebo) "approve" else "deny"
                val (code, text) = postVacio("$issuer/ciba-lab/$accion/${Uri.encode(authReqId)}")
                log("CIBA $accion ($code): $text")
                if (code in 200..299) {
                    actualizarEstadoCiba(
                        if (apruebo) "aprobada en este teléfono. Esperando tokens…"
                        else "denegada en este teléfono. Esperando confirmación del IdP…"
                    )
                } else {
                    log("CIBA: el IdP no aceptó la decisión (HTTP $code). Puedes reintentar.")
                    botonesCibaHabilitados(true)
                }
            } catch (e: Exception) {
                log("Error de red al enviar la decisión CIBA: ${e.message}")
                botonesCibaHabilitados(true)
            }
        }
    }

    private fun ciba() {
        if (cibaPolling) {
            log("CIBA: ya hay una solicitud en curso; decide en la tarjeta de aprobación.")
            return
        }
        thread {
            try {
                val issuer = Lab.issuer(this)
                val mensaje = "Aprobar acceso desde la APK de laboratorio"
                val (code, text) = postForm(
                    "$issuer/protocol/openid-connect/ext/ciba/auth",
                    mapOf(
                        "scope" to "openid profile email",
                        "login_hint" to "ciudadano",
                        "binding_message" to mensaje
                    ),
                    basicAuth = Lab.CIBA_CLIENT to Lab.CIBA_SECRET
                )
                log("CIBA backchannel ($code): $text")
                if (code != 200) {
                    log("CIBA: la petición backchannel falló; revisa que el canal SPI esté desplegado.")
                    return@thread
                }
                val json = JSONObject(text)
                val authReqId = json.getString("auth_req_id")
                val interval = json.optInt("interval", 5).coerceAtLeast(1)
                val expiresIn = json.optInt("expires_in", 0)
                log("auth_req_id recibido. Sondeo cada ${interval}s" +
                    if (expiresIn > 0) "; la solicitud caduca en ${expiresIn}s." else ".")

                // Verificar que la solicitud existe en el canal antes de pedir la decisión
                var usuario = "ciudadano"
                var binding = mensaje
                var estado = "pendiente"
                try {
                    val (pc, pt) = getJson("$issuer/ciba-lab/pending/${Uri.encode(authReqId)}")
                    log("CIBA pending ($pc): $pt")
                    if (pc == 200) {
                        val pj = JSONObject(pt)
                        usuario = pj.optString("user", usuario)
                        binding = pj.optString("bindingMessage", binding)
                        estado = pj.optString("status", estado)
                        val expira = pj.optString("expiresAt")
                        if (expira.isNotEmpty()) log("La solicitud expira en: $expira")
                    } else {
                        log("Aviso: no se pudo verificar la solicitud pendiente (HTTP $pc); " +
                            "se muestra la tarjeta con los datos de la petición.")
                    }
                } catch (e: Exception) {
                    log("Aviso: error de red al verificar la solicitud pendiente: ${e.message}; " +
                        "se muestra la tarjeta con los datos de la petición.")
                }
                mostrarTarjetaCiba(issuer, authReqId, usuario, binding, estado)
                log("Aprueba o deniega en la tarjeta «Aprobación en este teléfono».")

                // Sondeo del token en segundo plano mientras la persona decide
                cibaPolling = true
                val limite = if (expiresIn > 0) System.currentTimeMillis() + expiresIn * 1000L else Long.MAX_VALUE
                while (cibaPolling && System.currentTimeMillis() < limite) {
                    Thread.sleep(interval * 1000L)
                    if (!cibaPolling) break
                    val (c2, t2) = try {
                        postForm(
                            "$issuer/protocol/openid-connect/token",
                            mapOf(
                                "grant_type" to "urn:openid:params:grant-type:ciba",
                                "auth_req_id" to authReqId
                            ),
                            basicAuth = Lab.CIBA_CLIENT to Lab.CIBA_SECRET
                        )
                    } catch (e: Exception) {
                        log("Error de red en el sondeo CIBA: ${e.message}; reintentando…")
                        continue
                    }
                    when {
                        c2 == 200 -> {
                            val j = JSONObject(t2)
                            guardarTokens(
                                j.optString("access_token"),
                                j.optString("refresh_token"),
                                j.optString("id_token")
                            )
                            log("CIBA OK. Access token: ${j.optString("access_token").take(24)}…")
                            actualizarEstadoCiba("aprobada: tokens recibidos.")
                            botonesCibaHabilitados(false)
                            userinfo(j.optString("access_token"))
                            break
                        }
                        t2.contains("access_denied") -> {
                            log("CIBA denegada por la persona (access_denied). Sondeo detenido.")
                            actualizarEstadoCiba("denegada (access_denied).")
                            botonesCibaHabilitados(false)
                            break
                        }
                        t2.contains("expired_token") -> {
                            log("CIBA: la solicitud caducó (expired_token). Sondeo detenido.")
                            actualizarEstadoCiba("caducada sin decisión.")
                            botonesCibaHabilitados(false)
                            break
                        }
                        t2.contains("authorization_pending") -> {
                            // Sin decisión todavía: seguir sondeando
                        }
                        t2.contains("slow_down") -> {
                            log("CIBA: el IdP pide sondear más despacio (slow_down).")
                            Thread.sleep(interval * 1000L)
                        }
                        else -> {
                            log("CIBA detenido ($c2): $t2")
                            actualizarEstadoCiba("error del IdP (HTTP $c2).")
                            botonesCibaHabilitados(false)
                            break
                        }
                    }
                }
                if (cibaPolling && System.currentTimeMillis() >= limite) {
                    log("CIBA: la solicitud caducó sin decisión (expires_in agotado).")
                    actualizarEstadoCiba("caducada sin decisión.")
                    botonesCibaHabilitados(false)
                }
            } catch (e: Exception) {
                log("Error CIBA: ${e.message}")
            } finally {
                cibaPolling = false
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
                if (code == 200) {
                    val j = JSONObject(text)
                    val nuevo = j.optString("access_token")
                    log("Token intercambiado OK. Nuevo access token (JSON):\n${jsonDeJwt(nuevo)}")
                    runOnUiThread {
                        cajaToken.setText(nuevo)
                        cajaJson.setText(jsonDeJwt(nuevo))
                        secToken.visibility = View.VISIBLE
                    }
                    userinfo(nuevo)
                } else if (text.contains("not_authorized") || text.contains("access_denied")) {
                    log("Falta el permiso token-exchange: en la consola, Clients → apk-backend → Permissions → token-exchange → permitir el cliente apk.")
                }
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
                if (code == 200) {
                    val j = JSONObject(text)
                    val access = j.optString("access_token")
                    log("Token de servicio (JSON):\n${jsonDeJwt(access)}")
                    log("Observa: sub es la cuenta de servicio, azp=apk-backend, sin persona ni ID token.")
                    runOnUiThread {
                        cajaToken.setText(access)
                        cajaJson.setText(jsonDeJwt(access))
                        secToken.visibility = View.VISIBLE
                    }
                }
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

    /** Usa el access token guardado; si caducó, lo renueva con el refresh token. */
    private fun usarSesionGuardada(accessToken: String) {
        thread {
            var token = accessToken
            val exp = try {
                val payload = token.split(".").getOrNull(1)
                val json = JSONObject(String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)))
                json.optLong("exp", 0)
            } catch (e: Exception) { 0L }
            if (exp in 1..(System.currentTimeMillis() / 1000)) {
                val refresh = Lab.tokenStore(this).getString("refresh_token", null)
                if (refresh.isNullOrEmpty()) {
                    log("El access token caducó y no hay refresh token: haz el Caso 1.")
                    return@thread
                }
                log("Access token caducado: renovando con el refresh token…")
                val (code, body) = postForm(
                    "${Lab.issuer(this)}/protocol/openid-connect/token",
                    mapOf("grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to "apk")
                )
                if (code != 200) {
                    log("No se pudo renovar ($code): la sesión SSO terminó. Haz el Caso 1.")
                    return@thread
                }
                val j = JSONObject(body)
                guardarTokens(j.optString("access_token"), j.optString("refresh_token"), j.optString("id_token"))
                token = j.optString("access_token")
                log("Sesión renovada sin teclear credenciales.")
            }
            userinfo(token)
        }
    }

    private fun userinfo(accessToken: String?) {
        if (accessToken.isNullOrEmpty()) return
        thread {
            try {
                val conn = URL("${Lab.issuer(this)}/protocol/openid-connect/userinfo")
                    .openConnection() as HttpURLConnection
                conn.setRequestProperty("Authorization", "Bearer $accessToken")
                val text = conn.inputStream.bufferedReader().readText()
                log("UserInfo (JSON):\n${JSONObject(text).toString(2)}")
                log("ACCESS TOKEN:\n$accessToken")
                log("ACCESS TOKEN (JSON):\n${jsonDeJwt(accessToken)}")
                val idToken = Lab.tokenStore(this).getString("id_token", null)
                if (!idToken.isNullOrEmpty()) log("ID TOKEN (JSON):\n${jsonDeJwt(idToken)}")
                mostrarAtributos(text)
            } catch (e: Exception) {
                log("Error UserInfo: ${e.message}")
            }
        }
    }

    /** Copia texto al portapapeles. */
    private fun copiar(etiqueta: String, texto: String) {
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(etiqueta, texto))
        log("$etiqueta copiado al portapapeles.")
    }

    /** Decodifica el payload de un JWT y lo devuelve como JSON con sangría. */
    private fun jsonDeJwt(jwt: String): String = try {
        val payload = jwt.split(".").getOrNull(1) ?: return "(sin payload)"
        val json = JSONObject(
            String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP))
        )
        json.toString(2)
    } catch (e: Exception) {
        "(no se pudo decodificar: ${e.message})"
    }

    /** Rellena la tarjeta de atributos personales (UserInfo + claims del ID token, incluido ci). */
    private fun mostrarAtributos(userinfoJson: String) {
        val ctx = this
        runOnUiThread {
            try {
                val ui = JSONObject(userinfoJson)
                tarjetaAtributos.removeAllViews()

                val nombre = ui.optString("name").ifEmpty { ui.optString("preferred_username", "—") }
                val iniciales = nombre.split(" ").filter { it.isNotEmpty() }
                    .take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

                val filaCabecera = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                filaCabecera.addView(TextView(ctx).apply {
                    text = iniciales
                    textSize = 18f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    background = Ui.circulo(Ui.ACENTO)
                    layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 52), Ui.dp(ctx, 52))
                })
                val textos = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { leftMargin = Ui.dp(ctx, 12) }
                }
                textos.addView(Ui.titulo(ctx, nombre, 18f))
                textos.addView(Ui.texto(ctx, "@${ui.optString("preferred_username", "—")}", 13f))
                filaCabecera.addView(textos)
                tarjetaAtributos.addView(filaCabecera)

                tarjetaAtributos.addView(Ui.titulo(ctx, "Atributos personales", 14f).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = Ui.dp(ctx, 14); bottomMargin = Ui.dp(ctx, 6) }
                })

                fun fila(etiqueta: String, valor: String) {
                    val f = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, Ui.dp(ctx, 6), 0, Ui.dp(ctx, 6))
                    }
                    f.addView(Ui.texto(ctx, etiqueta, 13f).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    f.addView(Ui.texto(ctx, valor, 14f, Ui.TEXTO).apply {
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        gravity = Gravity.END
                    })
                    tarjetaAtributos.addView(f)
                }

                if (ui.has("ci")) fila("CI", ui.optString("ci"))
                if (ui.has("email")) fila("Correo", ui.optString("email"))
                if (ui.has("given_name")) fila("Nombre(s)", ui.optString("given_name"))
                if (ui.has("family_name")) fila("Apellidos", ui.optString("family_name"))
                if (ui.has("sub")) fila("Identificador (sub)", ui.optString("sub").take(18) + "…")

                val idToken = Lab.tokenStore(ctx).getString("id_token", null)
                if (!idToken.isNullOrEmpty()) {
                    val payload = idToken.split(".").getOrNull(1)
                    if (payload != null) {
                        val claims = JSONObject(
                            String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP))
                        )
                        if (claims.has("ci") && !ui.has("ci")) fila("CI (ID token)", claims.optString("ci"))
                        if (claims.has("acr")) fila("Nivel de aseguramiento", claims.optString("acr"))
                        if (claims.has("auth_time")) fila("Hora de autenticación", claims.optLong("auth_time").toString())
                    }
                }

                // Datos del access token
                val access = Lab.tokenStore(ctx).getString("access_token", null)
                if (!access.isNullOrEmpty()) {
                    tarjetaAtributos.addView(Ui.titulo(ctx, "Datos del token", 14f).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = Ui.dp(ctx, 14); bottomMargin = Ui.dp(ctx, 6) }
                    })
                    val payload = access.split(".").getOrNull(1)
                    if (payload != null) {
                        val tc = JSONObject(
                            String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP))
                        )
                        if (tc.has("aud")) fila("Audiencia (aud)", tc.optString("aud"))
                        if (tc.has("azp")) fila("Cliente (azp)", tc.optString("azp"))
                        if (tc.has("scope")) fila("Alcances (scope)", tc.optString("scope"))
                        if (tc.has("exp")) {
                            val fecha = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
                                .format(java.util.Date(tc.optLong("exp") * 1000))
                            fila("Expira", fecha)
                        }
                        if (tc.has("session_state")) fila("Sesión", tc.optString("session_state").take(18) + "…")
                    }
                    fila("Access token", access.take(24) + "…")
                }

                secAtributos.visibility = View.VISIBLE
                btnSalir.visibility = View.VISIBLE
                val accessGuardado = Lab.tokenStore(ctx).getString("access_token", null)
                if (!accessGuardado.isNullOrEmpty()) {
                    cajaToken.setText(accessGuardado)
                    cajaJson.setText(jsonDeJwt(accessGuardado))
                    secToken.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                log("No se pudieron leer los atributos: ${e.message}")
            }
        }
    }

    /** Cierra la sesión en el IdP (end session) y borra los tokens guardados. */
    private fun cerrarSesion() {
        val idToken = Lab.tokenStore(this).getString("id_token", null)
        Lab.tokenStore(this).edit().clear().apply()
        runOnUiThread {
            secAtributos.visibility = View.GONE
            secToken.visibility = View.GONE
            btnSalir.visibility = View.GONE
        }
        // El id_token_hint fija el cliente contra el que Keycloak valida la
        // redirección de salida: solo se envía si el token es del cliente apk
        // (un token ROPC de apk-ropc haría fallar la validación).
        val azp = try {
            val payload = idToken?.split(".")?.getOrNull(1)
            JSONObject(String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP))).optString("azp")
        } catch (e: Exception) { "" }
        val url = buildString {
            append("${Lab.issuer(this@CasoActivity)}/protocol/openid-connect/logout")
            append("?client_id=${Lab.CLIENT_ID}")
            append("&post_logout_redirect_uri=${URLEncoder.encode(Lab.REDIRECT, "UTF-8")}")
            if (!idToken.isNullOrEmpty() && azp == Lab.CLIENT_ID) append("&id_token_hint=$idToken")
        }
        log("Sesión cerrada localmente. Cerrando también en el IdP…")
        CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(url))
    }

    override fun onDestroy() {
        cibaPolling = false
        authService?.dispose()
        super.onDestroy()
    }
}
