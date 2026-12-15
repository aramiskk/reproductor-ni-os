package cl.aramiskk.juegos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Dibujos de los caballos (de espaldas, de frente y de lado), generados por código. */
object HorseArt {
    /** Colores tradicionales de los números de partida. */
    private val NUM_BG = intArrayOf(
        Color.rgb(220, 38, 38), Color.WHITE, Color.rgb(37, 99, 235), Color.rgb(250, 204, 21),
        Color.rgb(22, 163, 74), Color.rgb(20, 20, 20), Color.rgb(249, 115, 22), Color.rgb(236, 72, 153),
        Color.rgb(20, 184, 166), Color.rgb(147, 51, 234), Color.rgb(156, 163, 175), Color.rgb(163, 230, 53)
    )

    fun numberBg(n: Int): Int = NUM_BG[(n - 1).mod(NUM_BG.size)]
    fun numberFg(n: Int): Int = when ((n - 1).mod(12) + 1) {
        2, 4, 12 -> Color.BLACK
        6 -> Color.rgb(250, 204, 21)
        else -> Color.WHITE
    }

    fun shade(c: Int, f: Float): Int = Color.rgb(
        (Color.red(c) * f).toInt().coerceIn(0, 255),
        (Color.green(c) * f).toInt().coerceIn(0, 255),
        (Color.blue(c) * f).toInt().coerceIn(0, 255)
    )

    fun lighten(c: Int, f: Float): Int = Color.rgb(
        (Color.red(c) + (255 - Color.red(c)) * f).toInt(),
        (Color.green(c) + (255 - Color.green(c)) * f).toInt(),
        (Color.blue(c) + (255 - Color.blue(c)) * f).toInt()
    )

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val SKIN = Color.rgb(233, 190, 150)
    private val OUTLINE = Color.argb(110, 0, 0, 0)

    private fun fill(c: Int): Paint {
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.FILL; p.color = c
        return p
    }

    private fun stroke(c: Int, w: Float): Paint {
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.color = c
        p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        return p
    }

    private fun oval(c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int) =
        c.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), fill(color))

    /** Rellena una forma con el diseño de la camiseta. */
    fun silks(c: Canvas, shape: Path, cfg: HorseCfg) {
        val b = RectF()
        shape.computeBounds(b, true)
        c.save()
        c.clipPath(shape)
        c.drawRect(b, fill(cfg.silks1))
        val pc = fill(cfg.silks2)
        when (cfg.pattern) {
            Pattern.CHECKS -> {
                val s = b.width() / 4f
                var y = b.top
                var row = 0
                while (y < b.bottom) {
                    var x = b.left + if (row % 2 == 0) 0f else s
                    while (x < b.right) {
                        c.drawRect(x, y, x + s, y + s, pc); x += 2 * s
                    }
                    y += s; row++
                }
            }
            Pattern.STRIPES -> {
                val s = b.width() / 6f
                var x = b.left + s
                while (x < b.right) {
                    c.drawRect(x, b.top, x + s, b.bottom, pc); x += 2 * s
                }
            }
            Pattern.DOTS -> {
                val s = b.width() / 4f
                var y = b.top + s / 2
                var row = 0
                while (y < b.bottom + s) {
                    var x = b.left + s / 2 + if (row % 2 == 0) 0f else s / 2
                    while (x < b.right + s) {
                        c.drawCircle(x, y, s * 0.26f, pc); x += s
                    }
                    y += s * 0.85f; row++
                }
            }
            Pattern.STAR -> c.drawPath(star(b.centerX(), b.centerY(), minOf(b.width(), b.height()) * 0.36f), pc)
        }
        c.restore()
        c.drawPath(shape, stroke(OUTLINE, 1.6f))
    }

    fun star(cx: Float, cy: Float, r: Float): Path {
        val path = Path()
        for (i in 0 until 10) {
            val a = -PI / 2 + i * PI / 5
            val rr = if (i % 2 == 0) r else r * 0.45f
            val x = cx + (cos(a) * rr).toFloat()
            val y = cy + (sin(a) * rr).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun roundPath(l: Float, t: Float, r: Float, b: Float, rad: Float) =
        Path().apply { addRoundRect(RectF(l, t, r, b), rad, rad, Path.Direction.CW) }

    private fun numberTag(c: Canvas, cfg: HorseCfg, l: Float, t: Float, r: Float, b: Float, textSize: Float) {
        c.drawRoundRect(RectF(l, t, r, b), 3f, 3f, fill(numberBg(cfg.number)))
        c.drawRoundRect(RectF(l, t, r, b), 3f, 3f, stroke(OUTLINE, 1.2f))
        val tp = fill(numberFg(cfg.number))
        tp.textSize = textSize
        tp.typeface = Typeface.DEFAULT_BOLD
        tp.textAlign = Paint.Align.CENTER
        c.drawText(cfg.number.toString(), (l + r) / 2, (t + b) / 2 + textSize * 0.36f, tp)
    }

    // ---------------- De espaldas (durante la carrera) ----------------

    /** frame 0..3. Tamaño: w x 1.25w */
    fun rear(cfg: HorseCfg, frame: Int, w: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, (w * 1.25f).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(w / 200f, w / 200f)
        val a = frame * PI / 2
        val bob = (sin(2 * a) * 3).toFloat()
        val coat = cfg.coat
        val dark = shade(coat, 0.72f)
        val hoof = Color.rgb(40, 32, 28)

        oval(c, 100f, 243f, 62f, 7f, Color.argb(70, 0, 0, 0))
        // patas delanteras (más lejos)
        val lf = (max(0.0, sin(a + PI)) * 16).toFloat()
        val rf = (max(0.0, sin(a)) * 16).toFloat()
        c.drawRoundRect(RectF(76f, 150f, 89f, 226f - lf), 6f, 6f, fill(shade(coat, 0.6f)))
        c.drawRoundRect(RectF(111f, 150f, 124f, 226f - rf), 6f, 6f, fill(shade(coat, 0.6f)))
        c.drawRoundRect(RectF(74f, 220f - lf, 91f, 230f - lf), 3f, 3f, fill(hoof))
        c.drawRoundRect(RectF(109f, 220f - rf, 126f, 230f - rf), 3f, 3f, fill(hoof))
        // patas traseras
        val lh = (max(0.0, sin(a)) * 22).toFloat()
        val rh = (max(0.0, sin(a + PI)) * 22).toFloat()
        c.drawRoundRect(RectF(55f, 160f, 78f, 236f - lh), 9f, 9f, fill(dark))
        c.drawRoundRect(RectF(122f, 160f, 145f, 236f - rh), 9f, 9f, fill(dark))
        c.drawRoundRect(RectF(53f, 229f - lh, 80f, 240f - lh), 4f, 4f, fill(hoof))
        c.drawRoundRect(RectF(120f, 229f - rh, 147f, 240f - rh), 4f, 4f, fill(hoof))
        // lomo que se aleja
        oval(c, 100f, 104f + bob, 46f, 26f, shade(coat, 0.88f))
        // anca
        oval(c, 100f, 150f + bob, 63f, 52f, coat)
        oval(c, 100f, 133f + bob, 40f, 22f, lighten(coat, 0.18f))
        c.drawLine(100f, 128f + bob, 100f, 196f + bob, stroke(shade(coat, 0.6f), 2.5f))
        // cola
        val sway = (sin(a) * 14).toFloat()
        val tail = Path().apply {
            moveTo(100f, 112f + bob)
            quadTo(100f + sway * 0.3f, 150f, 100f + sway, 205f)
        }
        c.drawPath(tail, stroke(cfg.mane, 20f))
        c.drawPath(tail, stroke(shade(cfg.mane, 0.75f), 6f))
        // mantilla con número a los lados
        numberTag(c, cfg, 46f, 92f + bob, 70f, 124f + bob, 14f)
        numberTag(c, cfg, 130f, 92f + bob, 154f, 124f + bob, 14f)
        // orejas del caballo
        c.drawPath(Path().apply { moveTo(80f, 34f + bob); lineTo(74f, 10f + bob); lineTo(90f, 28f + bob); close() }, fill(dark))
        c.drawPath(Path().apply { moveTo(120f, 34f + bob); lineTo(126f, 10f + bob); lineTo(110f, 28f + bob); close() }, fill(dark))
        // jinete: piernas y botas
        oval(c, 68f, 98f + bob, 12f, 10f, Color.WHITE)
        oval(c, 132f, 98f + bob, 12f, 10f, Color.WHITE)
        oval(c, 63f, 114f + bob, 8f, 9f, Color.rgb(25, 25, 25))
        oval(c, 137f, 114f + bob, 8f, 9f, Color.rgb(25, 25, 25))
        // mangas y torso
        silks(c, roundPath(56f, 50f + bob, 78f, 78f + bob, 10f), cfg)
        silks(c, roundPath(122f, 50f + bob, 144f, 78f + bob, 10f), cfg)
        silks(c, roundPath(70f, 50f + bob, 130f, 100f + bob, 22f), cfg)
        // casco
        c.drawCircle(100f, 40f + bob, 20f, fill(cfg.cap))
        c.drawRect(80f, 44f + bob, 120f, 50f + bob, fill(shade(cfg.cap, 0.7f)))
        c.drawCircle(100f, 40f + bob, 20f, stroke(OUTLINE, 1.5f))
        c.drawCircle(100f, 21f + bob, 5f, fill(cfg.silks2))
        return bmp
    }

    // ---------------- De frente (en las gateras) ----------------

    /** Tamaño: w x 1.25w */
    fun front(cfg: HorseCfg, w: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, (w * 1.25f).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(w / 160f, w / 160f)
        val coat = cfg.coat
        val dark = shade(coat, 0.7f)
        // pecho
        oval(c, 80f, 182f, 50f, 34f, dark)
        // jinete detrás de la cabeza
        silks(c, roundPath(36f, 44f, 124f, 104f, 26f), cfg)
        oval(c, 80f, 34f, 11f, 12f, SKIN)
        c.drawCircle(80f, 26f, 19f, fill(cfg.cap))
        c.drawRect(61f, 28f, 99f, 34f, fill(shade(cfg.cap, 0.7f)))
        c.drawRoundRect(RectF(68f, 36f, 92f, 44f), 4f, 4f, fill(Color.rgb(60, 70, 90)))
        c.drawCircle(80f, 8f, 5f, fill(cfg.silks2))
        // orejas
        c.drawPath(Path().apply { moveTo(60f, 62f); lineTo(52f, 36f); lineTo(70f, 56f); close() }, fill(dark))
        c.drawPath(Path().apply { moveTo(100f, 62f); lineTo(108f, 36f); lineTo(90f, 56f); close() }, fill(dark))
        // cabeza
        oval(c, 80f, 80f, 27f, 25f, coat)
        oval(c, 80f, 108f, 21f, 36f, coat)
        oval(c, 80f, 134f, 18f, 14f, shade(coat, 0.8f))
        c.drawRoundRect(RectF(76f, 66f, 84f, 122f), 4f, 4f, fill(Color.argb(if (isLight(coat)) 0 else 200, 255, 255, 255)))
        oval(c, 72f, 138f, 4f, 3f, Color.rgb(30, 20, 20))
        oval(c, 88f, 138f, 4f, 3f, Color.rgb(30, 20, 20))
        c.drawCircle(57f, 80f, 4.5f, fill(Color.rgb(25, 20, 20)))
        c.drawCircle(103f, 80f, 4.5f, fill(Color.rgb(25, 20, 20)))
        c.drawCircle(58f, 78.5f, 1.4f, fill(Color.WHITE))
        c.drawCircle(104f, 78.5f, 1.4f, fill(Color.WHITE))
        // copete y cabezada
        oval(c, 80f, 58f, 9f, 7f, cfg.mane)
        c.drawLine(58f, 118f, 102f, 118f, stroke(Color.rgb(50, 35, 25), 3f))
        c.drawLine(56f, 72f, 60f, 118f, stroke(Color.rgb(50, 35, 25), 2.5f))
        c.drawLine(104f, 72f, 100f, 118f, stroke(Color.rgb(50, 35, 25), 2.5f))
        return bmp
    }

    private fun isLight(c: Int) = Color.red(c) + Color.green(c) + Color.blue(c) > 560

    // ---------------- De lado (premiación) ----------------

    /** Caballo de lado mirando a la derecha. frame 0..3 (al paso). Tamaño: w x 0.85w */
    fun side(cfg: HorseCfg, frame: Int, w: Int, armUp: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w, (w * 0.85f).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(w / 300f, w / 300f)
        val coat = cfg.coat
        val far = shade(coat, 0.62f)
        val a = frame * PI / 2
        val hoof = Color.rgb(40, 32, 28)
        oval(c, 150f, 240f, 110f, 8f, Color.argb(70, 0, 0, 0))

        fun leg(hx: Float, phase: Double, color: Int) {
            val ang = (sin(a + phase) * 0.32).toFloat()
            val kx = hx + sin(ang.toDouble()).toFloat() * 42f
            val ky = 150f + cos(ang.toDouble()).toFloat() * 42f
            val fx = kx + sin((ang * 0.4f).toDouble()).toFloat() * 44f
            val fy = 234f
            c.drawLine(hx, 140f, kx, ky, stroke(color, 15f))
            c.drawLine(kx, ky, fx, fy - 4f, stroke(color, 11f))
            c.drawRoundRect(RectF(fx - 8f, fy - 8f, fx + 9f, fy + 2f), 3f, 3f, fill(hoof))
        }
        leg(92f, PI, far)
        leg(204f, 0.0, far)
        // cola
        val tail = Path().apply { moveTo(66f, 110f); quadTo(40f, 140f, 50f, 196f) }
        c.drawPath(tail, stroke(cfg.mane, 16f))
        // cuerpo
        oval(c, 150f, 128f, 78f, 38f, coat)
        oval(c, 92f, 124f, 38f, 36f, coat)
        oval(c, 206f, 126f, 32f, 34f, coat)
        // cuello y cabeza
        c.drawLine(206f, 112f, 246f, 62f, stroke(coat, 36f))
        c.save()
        c.rotate(35f, 262f, 72f)
        oval(c, 262f, 72f, 32f, 15f, coat)
        oval(c, 288f, 72f, 9f, 11f, shade(coat, 0.8f))
        c.restore()
        c.drawPath(Path().apply { moveTo(240f, 44f); lineTo(246f, 22f); lineTo(252f, 44f); close() }, fill(shade(coat, 0.75f)))
        c.drawCircle(256f, 60f, 3.5f, fill(Color.rgb(25, 20, 20)))
        c.drawLine(204f, 98f, 238f, 46f, stroke(cfg.mane, 9f))
        // cabezada y riendas
        c.drawLine(248f, 54f, 270f, 92f, stroke(Color.rgb(50, 35, 25), 2.5f))
        // patas cercanas
        leg(96f, 0.0, coat)
        leg(200f, PI, coat)
        // mantilla y montura
        c.drawRoundRect(RectF(116f, 98f, 172f, 144f), 6f, 6f, fill(numberBg(cfg.number)))
        c.drawRoundRect(RectF(116f, 98f, 172f, 144f), 6f, 6f, stroke(OUTLINE, 1.5f))
        val tp = fill(numberFg(cfg.number))
        tp.textSize = 24f; tp.typeface = Typeface.DEFAULT_BOLD; tp.textAlign = Paint.Align.CENTER
        c.drawText(cfg.number.toString(), 144f, 130f, tp)
        c.drawRoundRect(RectF(124f, 92f, 166f, 102f), 4f, 4f, fill(Color.rgb(45, 30, 22)))
        // jinete
        c.drawLine(146f, 92f, 166f, 112f, stroke(Color.WHITE, 13f))
        c.drawLine(166f, 112f, 160f, 136f, stroke(Color.rgb(25, 25, 25), 10f))
        silks(c, roundPath(128f, 44f, 160f, 96f, 12f), cfg)
        if (armUp) {
            c.drawLine(152f, 54f, 170f, 18f, stroke(cfg.silks1, 9f))
            c.drawCircle(171f, 14f, 6f, fill(Color.WHITE))
        } else {
            c.drawLine(152f, 56f, 186f, 86f, stroke(cfg.silks1, 9f))
            c.drawCircle(188f, 88f, 5f, fill(Color.WHITE))
            c.drawLine(190f, 88f, 268f, 88f, stroke(Color.rgb(50, 35, 25), 1.8f))
        }
        c.drawCircle(150f, 34f, 10f, fill(SKIN))
        c.drawCircle(146f, 27f, 15f, fill(cfg.cap))
        c.drawRect(131f, 27f, 161f, 31f, fill(shade(cfg.cap, 0.7f)))
        c.drawRect(152f, 31f, 166f, 34f, fill(shade(cfg.cap, 0.7f)))
        return bmp
    }
}
