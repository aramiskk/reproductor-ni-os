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

    /** frame 0..3. whip: 0 sin fusta, 1 brazo arriba, 2 brazo abajo. Tamaño: w x 1.25w */
    fun rear(cfg: HorseCfg, frame: Int, w: Int, whip: Int = 0, kid: Boolean = false): Bitmap {
        val bmp = Bitmap.createBitmap(w, (w * 1.25f).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(w / 200f, w / 200f)
        val a = frame * PI / 2
        val bob = (sin(2 * a) * 3).toFloat()
        val coat = cfg.coat
        val dark = shade(coat, 0.72f)
        val hoof = Color.rgb(40, 32, 28)

        oval(c, 100f, 243f, 46f, 6f, Color.argb(70, 0, 0, 0))
        // patas delanteras (más lejos)
        val lf = (max(0.0, sin(a + PI)) * 16).toFloat()
        val rf = (max(0.0, sin(a)) * 16).toFloat()
        c.drawRoundRect(RectF(84f, 150f, 93f, 226f - lf), 5f, 5f, fill(shade(coat, 0.6f)))
        c.drawRoundRect(RectF(107f, 150f, 116f, 226f - rf), 5f, 5f, fill(shade(coat, 0.6f)))
        c.drawRoundRect(RectF(82f, 220f - lf, 95f, 229f - lf), 3f, 3f, fill(hoof))
        c.drawRoundRect(RectF(105f, 220f - rf, 118f, 229f - rf), 3f, 3f, fill(hoof))
        // patas traseras
        val lh = (max(0.0, sin(a)) * 22).toFloat()
        val rh = (max(0.0, sin(a + PI)) * 22).toFloat()
        c.drawRoundRect(RectF(67f, 158f, 82f, 236f - lh), 7f, 7f, fill(dark))
        c.drawRoundRect(RectF(118f, 158f, 133f, 236f - rh), 7f, 7f, fill(dark))
        c.drawRoundRect(RectF(65f, 229f - lh, 84f, 239f - lh), 4f, 4f, fill(hoof))
        c.drawRoundRect(RectF(116f, 229f - rh, 135f, 239f - rh), 4f, 4f, fill(hoof))
        // lomo que se aleja
        oval(c, 100f, 104f + bob, 32f, 22f, shade(coat, 0.88f))
        // anca
        oval(c, 100f, 150f + bob, 46f, 50f, coat)
        oval(c, 100f, 133f + bob, 27f, 19f, lighten(coat, 0.18f))
        c.drawLine(100f, 130f + bob, 100f, 194f + bob, stroke(shade(coat, 0.6f), 2.2f))
        // cola
        val sway = (sin(a) * 12).toFloat()
        val tail = Path().apply {
            moveTo(100f, 112f + bob)
            quadTo(100f + sway * 0.3f, 150f, 100f + sway, 205f)
        }
        c.drawPath(tail, stroke(cfg.mane, 14f))
        c.drawPath(tail, stroke(shade(cfg.mane, 0.75f), 4f))
        // mantilla con número a los lados
        numberTag(c, cfg, 56f, 92f + bob, 73f, 122f + bob, 12f)
        numberTag(c, cfg, 127f, 92f + bob, 144f, 122f + bob, 12f)
        // orejas del caballo
        c.drawPath(Path().apply { moveTo(85f, 34f + bob); lineTo(80f, 12f + bob); lineTo(93f, 28f + bob); close() }, fill(dark))
        c.drawPath(Path().apply { moveTo(115f, 34f + bob); lineTo(120f, 12f + bob); lineTo(107f, 28f + bob); close() }, fill(dark))
        if (kid) {
            // el Vicho montado (chaqueta oscura, pantalón claro, pelo café)
            val jacket = Color.rgb(32, 34, 44)
            oval(c, 73f, 98f + bob, 9f, 9f, Color.rgb(160, 150, 110))
            oval(c, 127f, 98f + bob, 9f, 9f, Color.rgb(160, 150, 110))
            oval(c, 70f, 113f + bob, 7f, 7f, Color.WHITE)
            oval(c, 130f, 113f + bob, 7f, 7f, Color.WHITE)
            c.drawRoundRect(RectF(62f, 50f + bob, 80f, 76f + bob), 9f, 9f, fill(jacket))
            c.drawRoundRect(RectF(120f, 50f + bob, 138f, 76f + bob), 9f, 9f, fill(jacket))
            c.drawRoundRect(RectF(76f, 50f + bob, 124f, 98f + bob), 20f, 20f, fill(jacket))
            c.drawLine(100f, 54f + bob, 100f, 96f + bob, stroke(Color.rgb(90, 92, 104), 2f))
            c.drawCircle(83f, 42f + bob, 4.5f, fill(SKIN))
            c.drawCircle(117f, 42f + bob, 4.5f, fill(SKIN))
            c.drawCircle(100f, 38f + bob, 17f, fill(Color.rgb(45, 32, 25)))
            return bmp
        }
        // jinete: piernas y botas
        oval(c, 73f, 98f + bob, 9f, 9f, Color.WHITE)
        oval(c, 127f, 98f + bob, 9f, 9f, Color.WHITE)
        oval(c, 70f, 113f + bob, 7f, 8f, Color.rgb(25, 25, 25))
        oval(c, 130f, 113f + bob, 7f, 8f, Color.rgb(25, 25, 25))
        // mangas y torso
        silks(c, roundPath(62f, 50f + bob, 80f, 76f + bob, 9f), cfg)
        if (whip == 0) silks(c, roundPath(120f, 50f + bob, 138f, 76f + bob, 9f), cfg)
        silks(c, roundPath(76f, 50f + bob, 124f, 98f + bob, 20f), cfg)
        if (whip != 0) {
            val hx = if (whip == 1) 147f else 151f
            val hy = if (whip == 1) 26f else 90f
            c.drawLine(128f, 58f + bob, hx, hy + bob, stroke(cfg.silks1, 12f))
            c.drawLine(128f, 58f + bob, hx, hy + bob, stroke(OUTLINE, 1.2f))
            val ex = if (whip == 1) 174f else 178f
            val ey = if (whip == 1) 2f else 120f
            c.drawLine(hx, hy + bob, ex, ey + bob, stroke(Color.rgb(70, 45, 25), 3f))
            c.drawCircle(hx, hy + bob, 5.5f, fill(Color.WHITE))
        }
        // casco
        c.drawCircle(100f, 40f + bob, 18f, fill(cfg.cap))
        c.drawRect(82f, 44f + bob, 118f, 50f + bob, fill(shade(cfg.cap, 0.7f)))
        c.drawCircle(100f, 40f + bob, 18f, stroke(OUTLINE, 1.5f))
        c.drawCircle(100f, 23f + bob, 4.5f, fill(cfg.silks2))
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

    // ---------------- De lado (llegada, duelo y premiación) ----------------

    /**
     * Caballo de lado mirando a la derecha. frame 0..3.
     * gallop: patas estiradas y jinete agachado; si no, al paso. Tamaño: w x 0.85w
     */
    fun side(cfg: HorseCfg, frame: Int, w: Int, armUp: Boolean, gallop: Boolean = false, whip: Boolean = false, rider: Boolean = true): Bitmap {
        val bmp = Bitmap.createBitmap(w, (w * 0.85f).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(w / 300f, w / 300f)
        val coat = cfg.coat
        val far = shade(coat, 0.62f)
        val a = frame * PI / 2
        val hoof = Color.rgb(40, 32, 28)
        oval(c, 150f, 240f, 100f, 7f, Color.argb(70, 0, 0, 0))
        val bob = if (gallop) (sin(2 * a) * 5).toFloat() else 0f
        val amp = if (gallop) 0.75 else 0.32

        fun leg(hx: Float, phase: Double, color: Int, front: Boolean) {
            val ang = (sin(a + phase) * amp).toFloat()
            val len1 = 40f
            val kx = hx + sin(ang.toDouble()).toFloat() * len1
            val ky = 140f + bob + cos(ang.toDouble()).toFloat() * len1
            val bend = if (front) ang * 0.2f else ang * 0.9f
            val fx = kx + sin(bend.toDouble()).toFloat() * 46f
            val fy = minOf(236f, ky + cos(bend.toDouble()).toFloat() * 46f)
            c.drawLine(hx, 132f + bob, kx, ky, stroke(color, 13f))
            c.drawLine(kx, ky, fx, fy - 4f, stroke(color, 9f))
            c.drawRoundRect(RectF(fx - 7f, fy - 8f, fx + 8f, fy + 1f), 3f, 3f, fill(hoof))
        }
        leg(96f, if (gallop) 0.0 else PI, far, false)
        leg(202f, if (gallop) PI else 0.0, far, true)
        c.save()
        c.translate(0f, bob)
        // cola
        val tail = Path().apply {
            moveTo(68f, 108f)
            if (gallop) quadTo(36f, 118f, 26f, 150f) else quadTo(42f, 140f, 52f, 196f)
        }
        c.drawPath(tail, stroke(cfg.mane, 13f))
        // cuerpo (delgado)
        oval(c, 150f, 126f, 74f, 30f, coat)
        oval(c, 94f, 122f, 32f, 30f, coat)
        oval(c, 204f, 124f, 27f, 29f, coat)
        // cuello y cabeza
        val hx = if (gallop) 252f else 246f
        val hy = if (gallop) 74f else 62f
        c.drawLine(206f, 110f, hx, hy, stroke(coat, 34f))
        c.save()
        c.rotate(if (gallop) 48f else 35f, hx + 16f, hy + 10f)
        oval(c, hx + 16f, hy + 10f, 30f, 13f, coat)
        oval(c, hx + 40f, hy + 10f, 8f, 10f, shade(coat, 0.8f))
        c.restore()
        c.drawPath(Path().apply { moveTo(hx - 6f, hy - 16f); lineTo(hx, hy - 36f); lineTo(hx + 6f, hy - 16f); close() }, fill(shade(coat, 0.75f)))
        c.drawCircle(hx + 10f, hy - 2f, 3.2f, fill(Color.rgb(25, 20, 20)))
        c.drawLine(204f, 96f, hx - 8f, hy - 14f, stroke(cfg.mane, 8f))
        c.restore()
        // patas cercanas
        leg(100f, if (gallop) 0.35 else 0.0, coat, false)
        leg(198f, if (gallop) PI + 0.35 else PI, coat, true)
        c.save()
        c.translate(0f, bob)
        // mantilla y montura
        c.drawRoundRect(RectF(118f, 98f, 172f, 140f), 6f, 6f, fill(numberBg(cfg.number)))
        c.drawRoundRect(RectF(118f, 98f, 172f, 140f), 6f, 6f, stroke(OUTLINE, 1.5f))
        val tp = fill(numberFg(cfg.number))
        tp.textSize = 24f; tp.typeface = Typeface.DEFAULT_BOLD; tp.textAlign = Paint.Align.CENTER
        c.drawText(cfg.number.toString(), 145f, 128f, tp)
        c.drawRoundRect(RectF(124f, 92f, 166f, 102f), 4f, 4f, fill(Color.rgb(45, 30, 22)))
        if (!rider) {
            c.restore()
            return bmp
        }
        // jinete
        if (gallop) {
            c.drawLine(146f, 92f, 172f, 100f, stroke(Color.WHITE, 12f))
            c.drawLine(172f, 100f, 164f, 120f, stroke(Color.rgb(25, 25, 25), 9f))
            c.save()
            c.rotate(58f, 144f, 94f)
            silks(c, roundPath(130f, 50f, 158f, 98f, 12f), cfg)
            c.drawCircle(146f, 38f, 9f, fill(SKIN))
            c.drawCircle(143f, 32f, 14f, fill(cfg.cap))
            c.drawRect(129f, 32f, 157f, 36f, fill(shade(cfg.cap, 0.7f)))
            c.restore()
            if (whip) {
                c.drawLine(170f, 74f, 150f, 50f, stroke(cfg.silks1, 8f))
                c.drawLine(150f, 50f, 112f, 66f, stroke(Color.rgb(70, 45, 25), 3f))
                c.drawCircle(150f, 50f, 5f, fill(Color.WHITE))
            } else {
                c.drawLine(176f, 80f, 222f, 92f, stroke(cfg.silks1, 8f))
                c.drawCircle(224f, 92f, 5f, fill(Color.WHITE))
                c.drawLine(226f, 92f, hx + 20f, hy + 18f, stroke(Color.rgb(50, 35, 25), 1.8f))
            }
        } else {
            c.drawLine(146f, 92f, 166f, 112f, stroke(Color.WHITE, 12f))
            c.drawLine(166f, 112f, 160f, 136f, stroke(Color.rgb(25, 25, 25), 9f))
            silks(c, roundPath(130f, 46f, 158f, 96f, 12f), cfg)
            if (armUp) {
                c.drawLine(152f, 56f, 170f, 18f, stroke(cfg.silks1, 8f))
                c.drawCircle(171f, 14f, 5.5f, fill(Color.WHITE))
            } else {
                c.drawLine(152f, 58f, 186f, 86f, stroke(cfg.silks1, 8f))
                c.drawCircle(188f, 88f, 5f, fill(Color.WHITE))
                c.drawLine(190f, 88f, hx + 20f, hy + 20f, stroke(Color.rgb(50, 35, 25), 1.8f))
            }
            c.drawCircle(150f, 36f, 9f, fill(SKIN))
            c.drawCircle(146f, 29f, 14f, fill(cfg.cap))
            c.drawRect(132f, 29f, 160f, 33f, fill(shade(cfg.cap, 0.7f)))
        }
        c.restore()
        return bmp
    }
}
