package cu.idp.apk

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

/** Sistema visual del laboratorio: tarjetas, degradados y chips. */
object Ui {
    const val FONDO = 0xFFF4F6FB.toInt()
    const val TEXTO = 0xFF111827.toInt()
    const val SECUNDARIO = 0xFF6B7280.toInt()
    const val PRIMARIO = 0xFF4F46E5.toInt()
    const val ACENTO = 0xFF0D9488.toInt()
    const val PELIGRO = 0xFFDC2626.toInt()

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun fondoRedondeado(color: Int, radioDp: Int, ctx: Context): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = dp(ctx, radioDp).toFloat()
        }

    /** Fondo blanco con borde gris para campos de texto (texto oscuro legible). */
    fun fondoCampo(ctx: Context): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(Color.WHITE)
        cornerRadius = dp(ctx, 10).toFloat()
        setStroke(dp(ctx, 1), 0xFFD1D5DB.toInt())
    }

    fun degradadoCabecera(ctx: Context): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(PRIMARIO, 0xFF2563EB.toInt(), ACENTO)
        ).apply { cornerRadius = dp(ctx, 20).toFloat() }

    fun degradadoBoton(ctx: Context): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(PRIMARIO, ACENTO)
        ).apply { cornerRadius = dp(ctx, 14).toFloat() }

    fun circulo(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    fun tarjeta(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = fondoRedondeado(Color.WHITE, 16, ctx)
        elevation = dp(ctx, 2).toFloat()
        setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(ctx, 12) }
    }

    fun titulo(ctx: Context, texto: String, tam: Float = 16f): TextView = TextView(ctx).apply {
        text = texto
        textSize = tam
        setTextColor(TEXTO)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun texto(ctx: Context, texto: String, tam: Float = 14f, color: Int = SECUNDARIO): TextView =
        TextView(ctx).apply {
            text = texto
            textSize = tam
            setTextColor(color)
        }

    /** Chip de etiqueta con color según el veredicto del caso. */
    fun chip(ctx: Context, etiqueta: String): TextView {
        val (fondo, frente) = when (etiqueta) {
            "RECOMENDADO" -> 0xFFD1FAE5.toInt() to 0xFF065F46.toInt()
            "NO RECOMENDADO" -> 0xFFFEE2E2.toInt() to 0xFF991B1B.toInt()
            "SOLO SIN NAVEGADOR", "APROBACIONES" -> 0xFFFEF3C7.toInt() to 0xFF92400E.toInt()
            else -> 0xFFE0E7FF.toInt() to 0xFF3730A3.toInt()
        }
        return TextView(ctx).apply {
            text = etiqueta
            textSize = 10f
            setTextColor(frente)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = fondoRedondeado(fondo, 20, ctx)
            setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
            gravity = Gravity.CENTER
        }
    }
}
