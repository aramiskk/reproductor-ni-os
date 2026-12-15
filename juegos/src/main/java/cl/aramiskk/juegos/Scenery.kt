package cl.aramiskk.juegos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Escenografía del hipódromo: cerros, banderas, arco de meta, tribunas, árboles. */
object Scenery {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun fill(c: Int): Paint {
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.FILL; p.color = c
        return p
    }

    private fun stroke(c: Int, w: Float): Paint {
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.color = c; p.strokeWidth = w
        p.strokeCap = Paint.Cap.ROUND
        return p
    }

    val NAVY = Color.rgb(28, 36, 84)

    /** Fondo panorámico (cielo, cordillera, edificios y árboles). Ancho = 3 pantallas para el desplazamiento. */
    fun background(w: Int, h: Int, horizon: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w * 3, h, Bitmap.Config.RGB_565)
        val c = Canvas(bmp)
        val sky = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, horizon.toFloat(), Color.rgb(70, 140, 225), Color.rgb(170, 210, 245), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, bmp.width.toFloat(), h.toFloat(), sky)
        val rnd = Random(7)
        // nubes
        repeat(8) {
            val x = rnd.nextFloat() * bmp.width
            val y = rnd.nextFloat() * horizon * 0.35f + 4
            val s = 8 + rnd.nextFloat() * 14
            val cp = fill(Color.argb(200, 255, 255, 255))
            c.drawOval(RectF(x, y, x + s * 4, y + s), cp)
            c.drawOval(RectF(x + s, y - s * 0.5f, x + s * 2.6f, y + s * 0.8f), cp)
        }
        // cordillera lejana y cerros cafés
        fun ridge(base: Float, amp: Float, color: Int, seed: Int, freq: Float) {
            val r = Random(seed)
            val ph = FloatArray(4) { r.nextFloat() * 6.28f }
            val path = Path()
            path.moveTo(0f, h.toFloat())
            var x = 0f
            val period = bmp.width.toFloat()
            while (x <= bmp.width) {
                val t = x / period * 2f * PI.toFloat()
                val y = base - amp * (0.55f + 0.25f * sin(t * freq + ph[0]) + 0.15f * sin(t * freq * 2.3f + ph[1]) +
                        0.07f * sin(t * freq * 5.1f + ph[2]) + 0.03f * sin(t * freq * 11f + ph[3]))
                path.lineTo(x, y)
                x += 2f
            }
            path.lineTo(bmp.width.toFloat(), h.toFloat())
            path.close()
            c.drawPath(path, fill(color))
        }
        ridge(horizon * 0.86f, horizon * 0.55f, Color.rgb(150, 140, 150), 3, 3f)
        ridge(horizon * 0.95f, horizon * 0.48f, Color.rgb(176, 140, 104), 5, 4f)
        ridge(horizon * 1.0f, horizon * 0.30f, Color.rgb(150, 116, 84), 9, 6f)
        // edificios de la ciudad
        var x = 10f
        while (x < bmp.width) {
            val bw = 6 + rnd.nextFloat() * 14
            val bh = 6 + rnd.nextFloat() * horizon * 0.28f
            if (rnd.nextFloat() < 0.45f) {
                c.drawRect(x, horizon - bh, x + bw, horizon.toFloat(), fill(Color.rgb(220, 222, 226)))
                var wy = horizon - bh + 3
                while (wy < horizon - 2) {
                    c.drawRect(x + 1.5f, wy, x + bw - 1.5f, wy + 1f, fill(Color.rgb(150, 160, 175))); wy += 3f
                }
            }
            x += bw + rnd.nextFloat() * 30
        }
        // línea de árboles
        x = 0f
        while (x < bmp.width) {
            val r = 4 + rnd.nextFloat() * 7
            c.drawCircle(x, horizon - r * 0.6f, r, fill(if (rnd.nextBoolean()) Color.rgb(46, 110, 52) else Color.rgb(60, 128, 60)))
            x += r * 1.3f
        }
        return bmp
    }

    fun tree(w: Int): Bitmap {
        val h = (w * 1.3f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = w / 100f
        c.scale(s, s)
        c.drawRect(44f, 80f, 56f, 130f, fill(Color.rgb(100, 70, 45)))
        val greens = intArrayOf(Color.rgb(40, 110, 50), Color.rgb(55, 135, 60), Color.rgb(70, 150, 70))
        val blobs = arrayOf(floatArrayOf(50f, 55f, 40f), floatArrayOf(28f, 70f, 26f), floatArrayOf(72f, 70f, 26f), floatArrayOf(50f, 30f, 28f))
        blobs.forEachIndexed { i, b -> c.drawCircle(b[0], b[1], b[2], fill(greens[i % 3])) }
        return bmp
    }

    /** Bandera chilena en un mástil. frame 0..1 para que flamee. */
    fun flagChile(w: Int, frame: Int): Bitmap {
        val h = (w * 2.2f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = w / 100f
        c.scale(s, s)
        c.drawRect(4f, 0f, 9f, 220f, fill(Color.rgb(200, 200, 205)))
        val wave = if (frame == 0) 6f else -6f
        fun band(top: Float, bottom: Float, left: Float, color: Int) {
            val path = Path().apply {
                moveTo(left, top); cubicTo(left + 30, top - wave, left + 60, top + wave, 98f, top)
                lineTo(98f, bottom); cubicTo(left + 60, bottom + wave, left + 30, bottom - wave, left, bottom); close()
            }
            c.drawPath(path, fill(color))
        }
        band(6f, 36f, 9f, Color.WHITE)
        band(36f, 66f, 9f, Color.rgb(213, 43, 30))
        c.drawRect(9f, 6f, 40f, 36f, fill(Color.rgb(0, 57, 166)))
        c.drawPath(HorseArt.star(24.5f, 21f, 9f), fill(Color.WHITE))
        return bmp
    }

    fun flagWhite(w: Int): Bitmap {
        val h = (w * 2.2f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = w / 100f
        c.scale(s, s)
        c.drawRect(4f, 0f, 9f, 220f, fill(Color.rgb(200, 200, 205)))
        c.drawPath(Path().apply { moveTo(9f, 4f); quadTo(60f, 10f, 70f, 90f); quadTo(30f, 70f, 9f, 80f); close() }, fill(Color.WHITE))
        c.drawPath(Path().apply { moveTo(20f, 40f); lineTo(50f, 55f) }, stroke(NAVY, 3f))
        return bmp
    }

    fun flowers(w: Int): Bitmap {
        val h = (w * 0.45f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rnd = Random(w)
        c.drawOval(RectF(0f, h * 0.25f, w.toFloat(), h.toFloat()), fill(Color.rgb(50, 120, 50)))
        repeat(40) {
            val x = rnd.nextFloat() * w
            val y = h * 0.35f + rnd.nextFloat() * h * 0.5f
            val col = if (rnd.nextBoolean()) Color.rgb(230, 60, 70) else Color.rgb(250, 120, 150)
            c.drawCircle(x, y, w * 0.018f, fill(col))
        }
        return bmp
    }

    /** Tribuna con público. */
    fun grandstand(w: Int): Bitmap {
        val h = (w * 0.42f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, h * 0.12f, w.toFloat(), h.toFloat(), fill(Color.rgb(205, 205, 210)))
        c.drawRect(0f, 0f, w.toFloat(), h * 0.14f, fill(NAVY))
        val rnd = Random(11)
        val rows = 6
        for (r in 0 until rows) {
            val y = h * 0.2f + r * h * 0.12f
            c.drawRect(0f, y + h * 0.07f, w.toFloat(), y + h * 0.09f, fill(Color.rgb(90, 120, 90)))
            var x = 4f
            while (x < w) {
                if (rnd.nextFloat() < 0.7f) {
                    val shirt = Ui.KID_COLORS[rnd.nextInt(Ui.KID_COLORS.size)]
                    c.drawCircle(x, y + h * 0.02f, h * 0.022f, fill(Color.rgb(220, 180, 140)))
                    c.drawRoundRect(RectF(x - h * 0.03f, y + h * 0.04f, x + h * 0.03f, y + h * 0.085f), 3f, 3f, fill(shirt))
                }
                x += h * 0.075f
            }
        }
        return bmp
    }

    /** Arco de meta con forma de herradura (inspirado en la línea de meta del hipódromo). */
    fun arch(w: Int, title: String): Bitmap {
        val h = (w * 1.15f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = w / 200f
        c.scale(s, s)
        // poste central
        c.drawRect(94f, 0f, 106f, 220f, fill(Color.rgb(235, 235, 235)))
        c.drawRect(97f, 0f, 103f, 40f, fill(Color.rgb(120, 125, 130)))
        c.drawCircle(100f, 42f, 7f, fill(Color.rgb(170, 120, 70)))
        // herradura blanca
        val outer = RectF(10f, 50f, 190f, 230f)
        val inner = RectF(42f, 82f, 158f, 198f)
        val shoe = Path().apply {
            arcTo(outer, 120f, 300f)
            arcTo(inner, 60f, -300f)
            close()
        }
        c.drawPath(shoe, fill(Color.WHITE))
        c.drawPath(shoe, stroke(Color.rgb(200, 200, 205), 2f))
        // banda azul interior
        c.drawArc(RectF(46f, 86f, 154f, 194f), 125f, 290f, false, stroke(NAVY, 10f))
        // texto curvo
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NAVY; textSize = 17f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }
        val textPath = Path().apply { addArc(RectF(24f, 64f, 176f, 216f), 130f, 280f) }
        c.drawTextOnPath(title, textPath, 0f, 6f, tp)
        // poste central delante
        c.drawRect(92f, 180f, 108f, 230f, fill(Color.rgb(225, 225, 225)))
        return bmp
    }

    /** Poste de distancia (faltan X metros). */
    fun distancePole(w: Int, color: Int): Bitmap {
        val h = w * 4
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(w * 0.35f, 0f, w * 0.65f, h.toFloat(), fill(Color.WHITE))
        var y = 0f
        var i = 0
        while (y < h * 0.4f) {
            if (i % 2 == 0) c.drawRect(w * 0.35f, y, w * 0.65f, y + w * 0.5f, fill(color))
            y += w * 0.5f; i++
        }
        c.drawCircle(w / 2f, w * 0.4f, w * 0.4f, fill(color))
        return bmp
    }

    /** Valla de obstáculos que cruza toda la pista. */
    fun hurdle(w: Int): Bitmap {
        val h = (w * 0.12f).toInt().coerceAtLeast(10)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val post = w * 0.012f
        c.drawRect(0f, h * 0.55f, w.toFloat(), h * 0.68f, fill(Color.WHITE))
        c.drawRect(0f, h * 0.8f, w.toFloat(), h * 0.9f, fill(Color.WHITE))
        var x = 0f
        while (x < w) {
            c.drawRect(x, h * 0.4f, x + post, h.toFloat(), fill(Color.rgb(230, 230, 230))); x += w / 10f
        }
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h * 0.58f), h * 0.2f, h * 0.2f, fill(Color.rgb(46, 125, 50)))
        val rnd = Random(4)
        repeat(60) {
            val bx = rnd.nextFloat() * w
            c.drawLine(bx, h * 0.55f, bx + (rnd.nextFloat() - 0.5f) * h * 0.3f, h * 0.02f, stroke(Color.rgb(70, 160, 70), h * 0.05f))
        }
        return bmp
    }

    /** Fardo de paja (se salta). */
    fun bale(w: Int): Bitmap {
        val h = (w * 0.6f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRoundRect(RectF(0f, h * 0.05f, w.toFloat(), h.toFloat()), h * 0.12f, h * 0.12f, fill(Color.rgb(226, 182, 80)))
        val rnd = Random(2)
        repeat(30) {
            val x = rnd.nextFloat() * w
            val y = h * 0.1f + rnd.nextFloat() * h * 0.8f
            c.drawLine(x, y, x + w * 0.08f, y + (rnd.nextFloat() - 0.5f) * h * 0.1f, stroke(Color.rgb(190, 145, 55), w * 0.012f))
        }
        c.drawRect(w * 0.28f, h * 0.05f, w * 0.32f, h.toFloat(), fill(Color.rgb(150, 90, 40)))
        c.drawRect(w * 0.68f, h * 0.05f, w * 0.72f, h.toFloat(), fill(Color.rgb(150, 90, 40)))
        return bmp
    }

    /** Barrera alta (hay que esquivarla). */
    fun barrier(w: Int): Bitmap {
        val h = (w * 0.9f).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(w * 0.06f, h * 0.1f, w * 0.14f, h.toFloat(), fill(Color.rgb(90, 90, 95)))
        c.drawRect(w * 0.86f, h * 0.1f, w * 0.94f, h.toFloat(), fill(Color.rgb(90, 90, 95)))
        for (k in 0..2) {
            val top = h * (0.12f + k * 0.26f)
            val board = RectF(0f, top, w.toFloat(), top + h * 0.17f)
            c.save()
            c.clipRect(board)
            c.drawRect(board, fill(Color.WHITE))
            var x = -w.toFloat()
            while (x < w) {
                val path = Path().apply {
                    moveTo(x, board.bottom); lineTo(x + w * 0.12f, board.bottom); lineTo(x + w * 0.24f, board.top); lineTo(x + w * 0.12f, board.top); close()
                }
                c.drawPath(path, fill(Color.rgb(220, 38, 38))); x += w * 0.24f
            }
            c.restore()
        }
        return bmp
    }

    /** Herradura dorada (se junta). */
    fun horseshoe(w: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = w / 100f
        c.scale(s, s)
        c.drawArc(RectF(14f, 10f, 86f, 82f), 150f, 240f, false, stroke(Color.rgb(200, 140, 20), 20f))
        c.drawArc(RectF(14f, 10f, 86f, 82f), 150f, 240f, false, stroke(Color.rgb(252, 211, 77), 13f))
        c.drawLine(20f, 70f, 16f, 90f, stroke(Color.rgb(252, 211, 77), 13f))
        c.drawLine(80f, 70f, 84f, 90f, stroke(Color.rgb(252, 211, 77), 13f))
        for (a in listOf(170f, 210f, 250f, 290f, 330f, 10f)) {
            val r = Math.toRadians(a.toDouble())
            c.drawCircle(50f + (Math.cos(r) * 36).toFloat(), 46f + (Math.sin(r) * 36).toFloat(), 2.5f, fill(Color.rgb(150, 100, 10)))
        }
        return bmp
    }
}
