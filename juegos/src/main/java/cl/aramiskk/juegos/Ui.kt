package cl.aramiskk.juegos

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import kotlin.random.Random

object Ui {
    val BG = Color.rgb(42, 29, 94)
    val SURFACE = Color.rgb(59, 42, 122)
    val YELLOW = Color.rgb(255, 201, 60)
    val TEXT_DARK = Color.rgb(34, 24, 77)

    /** Colores grandes y alegres para botones, camisetas y colorear. */
    val KID_COLORS = intArrayOf(
        Color.rgb(239, 68, 68), Color.rgb(249, 115, 22), Color.rgb(250, 204, 21),
        Color.rgb(132, 204, 22), Color.rgb(34, 197, 94), Color.rgb(20, 184, 166),
        Color.rgb(59, 130, 246), Color.rgb(99, 102, 241), Color.rgb(168, 85, 247),
        Color.rgb(236, 72, 153), Color.rgb(120, 72, 40), Color.rgb(255, 255, 255),
        Color.rgb(252, 211, 170), Color.rgb(156, 163, 175), Color.rgb(30, 30, 30)
    )

    val COAT_COLORS = intArrayOf(
        Color.rgb(139, 90, 43), Color.rgb(160, 82, 45), Color.rgb(217, 164, 65),
        Color.rgb(240, 232, 218), Color.rgb(158, 158, 158), Color.rgb(43, 43, 43),
        Color.rgb(205, 133, 63), Color.rgb(250, 200, 220)
    )

    fun dp(c: Context, v: Number): Int = (v.toFloat() * c.resources.displayMetrics.density).toInt()

    fun rounded(color: Int, radiusPx: Float, strokePx: Int = 0, strokeColor: Int = 0) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusPx
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    fun label(c: Context, text: String, sp: Float, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(c).apply {
            this.text = text
            textSize = sp
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    /** Botón grande y redondeado con efecto al apretarlo. */
    @SuppressLint("ClickableViewAccessibility")
    fun button(c: Context, text: String, color: Int = YELLOW, textColor: Int = TEXT_DARK, sp: Float = 20f, onClick: () -> Unit) =
        TextView(c).apply {
            this.text = text
            textSize = sp
            setTextColor(textColor)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            val p = dp(c, 14)
            setPadding(p * 2, p, p * 2, p)
            background = rounded(color, dp(c, 30).toFloat())
            isClickable = true
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(60).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                }
                false
            }
            setOnClickListener { onClick() }
        }

    fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

    fun margins(v: View, l: Int, t: Int, r: Int, b: Int): View {
        val p = v.layoutParams as? LinearLayout.LayoutParams
            ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        p.setMargins(l, t, r, b)
        v.layoutParams = p
        return v
    }

    @Suppress("DEPRECATION")
    fun immersive(a: Activity) {
        a.window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN)
    }

    /** Pregunta para adultos antes de entrar a los ajustes. */
    fun parentGate(a: Activity, onOk: () -> Unit) {
        val x = Random.nextInt(4, 10)
        val y = Random.nextInt(4, 10)
        val input = EditText(a).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Respuesta"
        }
        AlertDialog.Builder(a)
            .setTitle("Solo para adultos")
            .setMessage("¿Cuánto es $x × $y?")
            .setView(input)
            .setPositiveButton("Entrar") { _, _ ->
                if (input.text.toString().trim() == (x * y).toString()) onOk()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
