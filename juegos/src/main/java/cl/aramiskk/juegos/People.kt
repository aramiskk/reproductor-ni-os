package cl.aramiskk.juegos

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/** Personajes de la historia del Galope sin fin: el Vicho (niño con anteojos) y el Papá gui. */
object People {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val SKIN = Color.rgb(222, 178, 140)
    private val HAIR = Color.rgb(45, 32, 25)
    private val KID_JACKET = Color.rgb(32, 34, 44)
    private val KID_PANTS = Color.rgb(160, 150, 110)
    private val DAD_JACKET = Color.rgb(40, 52, 92)
    private val DAD_PANTS = Color.rgb(60, 90, 150)

    private fun fill(c: Int): Paint {
        p.style = Paint.Style.FILL; p.color = c; return p
    }

    private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, w: Float) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.color = color; p.strokeWidth = w
        c.drawLine(x1, y1, x2, y2, p)
    }

    /**
     * Persona de costado mirando a la derecha.
     * kid: el Vicho (con anteojos); si no, el Papá gui (con bigote).
     * x, ground: pies; h: altura en px; phase: animación de carrera; run: corriendo o quieto; reach: brazos estirados.
     */
    fun side(c: Canvas, kid: Boolean, x: Float, ground: Float, h: Float, phase: Float, run: Boolean, reach: Boolean = false, armsUp: Boolean = false) {
        val jacket = if (kid) KID_JACKET else DAD_JACKET
        val pants = if (kid) KID_PANTS else DAD_PANTS
        val headR = h * (if (kid) 0.13f else 0.1f)
        val hipY = ground - h * 0.46f
        val shY = ground - h * 0.78f
        val lean = if (run) h * 0.06f else 0f
        val sw = if (run) 0.75f else 0.1f
        val legW = h * 0.1f
        // piernas
        for (k in 0..1) {
            val ang = sin(phase + k * Math.PI.toFloat()) * sw
            val kx = x + sin(ang) * h * 0.24f
            val ky = hipY + cos(ang) * h * 0.24f
            val fx = kx + sin(ang * 0.3f - 0.3f) * h * 0.22f
            val fy = minOf(ground, ky + h * 0.22f)
            val col = if (k == 0) pants else darker(pants)
            line(c, x, hipY, kx, ky, col, legW)
            line(c, kx, ky, fx, fy, col, legW * 0.9f)
            line(c, fx - h * 0.01f, fy, fx + h * 0.06f, fy, if (kid) Color.WHITE else Color.rgb(60, 40, 30), legW * 0.7f)
        }
        // brazo de atrás
        val armA = if (run) sin(phase) * 0.9f else 0f
        armLine(c, x + lean, shY, h, if (reach) 1.3f else if (armsUp) 2.6f else armA, darker(jacket), kid)
        // torso
        val tw = h * (if (kid) 0.22f else 0.2f)
        c.drawRoundRect(RectF(x + lean - tw / 2, shY - h * 0.02f, x + lean + tw / 2, hipY + h * 0.04f), tw * 0.4f, tw * 0.4f, fill(jacket))
        // cabeza
        val hx = x + lean * 1.3f
        val hy = shY - headR * 1.05f
        c.drawCircle(hx, hy, headR, fill(SKIN))
        // pelo
        c.drawArc(RectF(hx - headR * 1.05f, hy - headR * 1.1f, hx + headR * 1.0f, hy + headR * 0.5f), 180f, 200f, true, fill(HAIR))
        c.drawCircle(hx - headR * 0.75f, hy - headR * 0.1f, headR * 0.45f, fill(HAIR))
        // ojo / anteojos / bigote
        if (kid) {
            p.style = Paint.Style.STROKE; p.color = Color.BLACK; p.strokeWidth = headR * 0.12f
            c.drawCircle(hx + headR * 0.55f, hy - headR * 0.05f, headR * 0.28f, p)
            c.drawLine(hx + headR * 0.27f, hy - headR * 0.08f, hx - headR * 0.1f, hy - headR * 0.15f, p)
            c.drawCircle(hx + headR * 0.55f, hy - headR * 0.05f, headR * 0.07f, fill(Color.BLACK))
        } else {
            c.drawCircle(hx + headR * 0.55f, hy - headR * 0.15f, headR * 0.09f, fill(Color.BLACK))
            c.drawRoundRect(RectF(hx + headR * 0.35f, hy + headR * 0.3f, hx + headR * 1.0f, hy + headR * 0.48f), headR * 0.1f, headR * 0.1f, fill(HAIR))
        }
        c.drawCircle(hx + headR * 0.95f, hy + headR * 0.1f, headR * 0.12f, fill(SKIN))
        // brazo de adelante
        armLine(c, x + lean, shY, h, if (reach) 1.4f else if (armsUp) 2.8f else -armA, jacket, kid)
    }

    /** Brazo desde el hombro. ang: 0 = hacia abajo, positivo = hacia adelante (derecha). */
    private fun armLine(c: Canvas, sx: Float, sy: Float, h: Float, ang: Float, color: Int, @Suppress("UNUSED_PARAMETER") kid: Boolean) {
        val len = h * 0.3f
        val hx = sx + sin(ang) * len
        val hy = sy + h * 0.02f + cos(ang) * len
        line(c, sx, sy + h * 0.02f, hx, hy, color, h * 0.075f)
        c.drawCircle(hx, hy, h * 0.04f, fill(SKIN))
    }

    /** El Papá gui corriendo, visto de espaldas (aparece detrás del caballo). */
    fun rearDad(c: Canvas, cx: Float, bottom: Float, h: Float, phase: Float) {
        val legW = h * 0.12f
        val hipY = bottom - h * 0.45f
        for (k in 0..1) {
            val lift = (sin(phase + k * Math.PI.toFloat()) * 0.5f + 0.5f) * h * 0.08f
            val lx = cx + (if (k == 0) -1 else 1) * h * 0.07f
            line(c, lx, hipY, lx, bottom - lift, DAD_PANTS, legW)
            line(c, lx, bottom - lift, lx, bottom - lift, Color.rgb(60, 40, 30), legW * 1.1f)
        }
        val shY = bottom - h * 0.8f
        val tw = h * 0.36f
        for (k in 0..1) {
            val sxv = cx + (if (k == 0) -1 else 1) * tw * 0.5f
            val swing = sin(phase + k * Math.PI.toFloat()) * h * 0.08f
            line(c, sxv, shY + h * 0.03f, sxv + (if (k == 0) -1 else 1) * h * 0.06f, shY + h * 0.25f + swing, DAD_JACKET, h * 0.09f)
            c.drawCircle(sxv + (if (k == 0) -1 else 1) * h * 0.06f, shY + h * 0.27f + swing, h * 0.045f, fill(SKIN))
        }
        c.drawRoundRect(RectF(cx - tw / 2, shY - h * 0.02f, cx + tw / 2, hipY + h * 0.05f), tw * 0.3f, tw * 0.3f, fill(DAD_JACKET))
        val r = h * 0.11f
        c.drawCircle(cx - r * 0.95f, shY - r * 0.9f, r * 0.25f, fill(SKIN))
        c.drawCircle(cx + r * 0.95f, shY - r * 0.9f, r * 0.25f, fill(SKIN))
        c.drawCircle(cx, shY - r * 1.0f, r, fill(HAIR))
    }

    private fun darker(c: Int) = Color.rgb((Color.red(c) * 0.75f).toInt(), (Color.green(c) * 0.75f).toInt(), (Color.blue(c) * 0.75f).toInt())
}
