package cu.idp.apk

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Configuración compartida del laboratorio. */
object Lab {
    const val ISSUER_DEFECTO = "http://localhost:8080/realms/idp"
    const val CLIENT_ID = "apk"
    const val REDIRECT = "cu.wallet.app:/oauth2callback"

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
    Caso(3, "Registro de cuenta nueva", "RECOMENDADO"),
    Caso(4, "Recuperación de contraseña", "RECOMENDADO"),
    Caso(5, "Desbloqueo local con biometría", "RECOMENDADO"),
    Caso(6, "Device Flow", "SOLO SIN NAVEGADOR"),
    Caso(7, "CIBA: aprobación desacoplada", "APROBACIONES"),
    Caso(8, "Token Exchange (vía backend)", "BACKEND"),
    Caso(9, "ROPC / Direct Access Grants", "NO RECOMENDADO"),
    Caso(10, "WebView embebido", "NO RECOMENDADO"),
    Caso(11, "Client Credentials", "SOLO BACKEND")
)

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        val titulo = TextView(this).apply {
            text = "IdP APK Lab — formas de integración"
            textSize = 20f
        }
        layout.addView(titulo)

        val issuerInput = EditText(this).apply {
            setText(Lab.issuer(this@MainActivity))
            hint = "Issuer (realm)"
        }
        layout.addView(issuerInput)

        val lista = ListView(this)
        val textos = CASOS.map { "${it.numero}. ${it.titulo}  [${it.etiqueta}]" }
        lista.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, textos)
        lista.setOnItemClickListener { _, _, pos, _ ->
            Lab.prefs(this).edit().putString("issuer", issuerInput.text.toString().trim()).apply()
            val caso = CASOS[pos]
            val intent = if (caso.numero == 10) {
                Intent(this, WebViewActivity::class.java)
            } else {
                Intent(this, CasoActivity::class.java).putExtra("caso", caso.numero)
            }
            startActivity(intent)
        }
        layout.addView(lista)

        setContentView(layout)
    }
}
