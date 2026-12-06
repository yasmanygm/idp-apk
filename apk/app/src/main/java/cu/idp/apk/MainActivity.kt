package cu.idp.apk

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Configuración compartida del laboratorio. */
object Lab {
    const val ISSUER_DEFECTO = "http://localhost:8080/realms/idp"
    const val CLIENT_ID = "apk"
    const val REDIRECT = "cu.idp.apk:/oauth2callback"

    // Clientes de laboratorio para CIBA / backend (secretos solo de laboratorio)
    const val CIBA_CLIENT = "apk-ciba"
    const val CIBA_SECRET = "ciba-secret"
    const val BACKEND_CLIENT = "apk-backend"
    const val BACKEND_SECRET = "backend-secret"
    const val ROPC_CLIENT = "apk-ropc"

    fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("lab", Context.MODE_PRIVATE)

    fun issuer(ctx: Context): String =
        prefs(ctx).getString("issuer", ISSUER_DEFECTO) ?: ISSUER_DEFECTO

    /** Almacén cifrado de tokens (Android Keystore). */
    fun tokenStore(ctx: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(ctx)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            ctx, "tokens", masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
}

data class Caso(val numero: Int, val titulo: String, val etiqueta: String)

val CASOS = listOf(
    Caso(1, "Code + PKCE en navegador del sistema", "RECOMENDADO"),
    Caso(2, "WebAuthn passwordless (17: flujo personalizado)", "RECOMENDADO"),
    Caso(5, "Desbloqueo local con biometría", "RECOMENDADO"),
    Caso(6, "Device Flow", "SOLO SIN NAVEGADOR"),
    Caso(7, "CIBA: aprobación desacoplada", "APROBACIONES"),
    Caso(8, "Token Exchange (vía backend)", "BACKEND"),
    Caso(9, "ROPC / Direct Access Grants", "NO RECOMENDADO"),
    Caso(10, "WebView embebido", "NO RECOMENDADO")
)

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = this

        val raiz = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.FONDO)
            setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 16), Ui.dp(ctx, 16), Ui.dp(ctx, 24))
        }

        // Cabecera con degradado
        val cabecera = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.degradadoCabecera(ctx)
            setPadding(Ui.dp(ctx, 20), Ui.dp(ctx, 20), Ui.dp(ctx, 20), Ui.dp(ctx, 20))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 16) }
        }
        cabecera.addView(TextView(ctx).apply {
            text = "IdP APK Lab"
            textSize = 26f
            setTextColor(Color.WHITE)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        cabecera.addView(TextView(ctx).apply {
            text = "Formas de integración con Keycloak 17 · Laboratorio de identidad digital"
            textSize = 13f
            setTextColor(0xFFE0E7FF.toInt())
        })
        raiz.addView(cabecera)

        // Tarjeta del issuer
        val tarjetaIssuer = Ui.tarjeta(ctx)
        tarjetaIssuer.addView(Ui.titulo(ctx, "Servidor de identidad (issuer)", 14f))
        val issuerInput = EditText(ctx).apply {
            setText(Lab.issuer(ctx))
            hint = "Issuer (realm)"
            textSize = 14f
            setTextColor(Ui.TEXTO)
            setHintTextColor(Ui.SECUNDARIO)
            background = Ui.fondoCampo(ctx)
            setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8) }
        }
        tarjetaIssuer.addView(issuerInput)
        tarjetaIssuer.addView(Ui.texto(ctx, "Con adb reverse, localhost apunta a tu Keycloak en la laptop.", 12f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 6) }
        })
        raiz.addView(tarjetaIssuer)

        // Tarjeta de sesión
        val tarjetaSesion = Ui.tarjeta(ctx)
        val haySesion = !Lab.tokenStore(ctx).getString("access_token", null).isNullOrEmpty()
        tarjetaSesion.addView(Ui.titulo(ctx, if (haySesion) "Sesión activa" else "Sin sesión", 14f))
        tarjetaSesion.addView(Ui.texto(
            ctx,
            if (haySesion) "Hay tokens guardados. Entra al Caso 1 para ver tus atributos o cerrar sesión."
            else "Inicia sesión con el Caso 1 para ver tus atributos personales.",
            13f
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 4) }
        })
        raiz.addView(tarjetaSesion)

        raiz.addView(Ui.titulo(ctx, "Casos de integración", 16f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 10) }
        })

        // Tarjetas de casos (numeración visible secuencial, sin saltos)
        for ((indice, caso) in CASOS.withIndex()) {
            val numeroVisible = indice + 1
            val tarjeta = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = Ui.fondoRedondeado(Color.WHITE, 16, ctx)
                elevation = Ui.dp(ctx, 2).toFloat()
                setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 12), Ui.dp(ctx, 14), Ui.dp(ctx, 12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = Ui.dp(ctx, 10) }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    Lab.prefs(ctx).edit().putString("issuer", issuerInput.text.toString().trim()).apply()
                    val intent = if (caso.numero == 10) {
                        Intent(ctx, WebViewActivity::class.java)
                    } else {
                        Intent(ctx, CasoActivity::class.java).putExtra("caso", caso.numero)
                    }
                    intent.putExtra("numeroVisible", numeroVisible)
                    startActivity(intent)
                }
            }
            tarjeta.addView(TextView(ctx).apply {
                text = numeroVisible.toString()
                textSize = 16f
                setTextColor(Color.WHITE)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                gravity = Gravity.CENTER
                background = Ui.circulo(Ui.PRIMARIO)
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 40), Ui.dp(ctx, 40))
            })
            val textos = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { leftMargin = Ui.dp(ctx, 12) }
            }
            textos.addView(Ui.titulo(ctx, caso.titulo, 15f))
            textos.addView(Ui.chip(ctx, caso.etiqueta).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = Ui.dp(ctx, 6) }
            })
            tarjeta.addView(textos)
            tarjeta.addView(TextView(ctx).apply {
                text = "›"
                textSize = 24f
                setTextColor(Ui.SECUNDARIO)
            })
            raiz.addView(tarjeta)
        }

        setContentView(ScrollView(ctx).apply { addView(raiz) })
    }
}
