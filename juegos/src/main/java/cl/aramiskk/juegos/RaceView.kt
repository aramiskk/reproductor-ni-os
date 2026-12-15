package cl.aramiskk.juegos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Carrera con cámara detrás del caballo (pista en perspectiva tipo "carreras clásicas").
 * Escenas: gateras -> carrera -> llegada -> premiación.
 */
@SuppressLint("ViewConstructor")
class RaceView(
    context: Context,
    private val horses: List<HorseCfg>,
    private val playerIdx: Int,
    private val difficulty: Int,
    private val a: RaceAssets,
    private val trackName: String,
    private val raceName: String,
    private val sfx: Sfx,
    private val voice: Voice,
    private val listener: Listener
) : View(context) {

    interface Listener {
        fun onRaceDone(order: List<Int>)
        fun onPauseRequested()
    }

    companion object {
        const val SEG = 50f
        const val ROAD_W = 1000f
        const val CAM_H = 500f
        const val DEPTH = 0.84f
        const val DRAW = 90
        const val PLAYER_DZ = 480f
        const val HORSE_W = 300f
        const val TAP_BOOST = 48f
        const val DRAG = 1.15f
        const val VMAX = 295f
        const val METERS_PER_UNIT = 1000f / 6400f
    }

    private enum class State { GATE, RACE, FINISH, CEREMONY, DONE }

    // ---------------- Pista ----------------

    private class Spr(val bmps: Array<Bitmap>, val offset: Float, val worldW: Float)
    private class Seg(val curve: Float) {
        var striped = false
        val sprites = ArrayList<Spr>(3)
    }

    private val segs = ArrayList<Seg>()
    private var homeStart = 0
    private var finishSeg = 0
    private var finishZ = 0f

    private fun addRoad(enter: Int, hold: Int, leave: Int, curve: Float) {
        for (i in 0 until enter) segs += Seg(curve * (i / enter.toFloat()))
        for (i in 0 until hold) segs += Seg(curve)
        for (i in 0 until leave) segs += Seg(curve * (1f - i / leave.toFloat()))
    }

    private fun segAt(i: Int): Seg = segs[i.coerceIn(0, segs.size - 1)]

    private fun buildTrack() {
        addRoad(0, 12, 0, 0f)
        addRoad(8, 22, 8, -2.2f)
        addRoad(0, 14, 0, 0f)
        addRoad(8, 22, 8, -2.2f)
        homeStart = segs.size
        addRoad(0, 75, 0, 0f)
        finishSeg = homeStart + 26
        finishZ = finishSeg * SEG
        for (i in segs.indices) {
            val s = segs[i]
            if (i < homeStart - 3) {
                if (i % 3 == 0) s.sprites += Spr(arrayOf(a.tree), 2.3f + (i % 2) * 0.7f, 560f)
                if (i % 9 == 4) s.sprites += Spr(arrayOf(a.tree), -2.8f, 520f)
            } else {
                s.striped = true
                if (i % 2 == 0) s.sprites += Spr(arrayOf(a.flowers), 1.45f, 420f)
                when (i % 4) {
                    1 -> s.sprites += Spr(a.flagChile, 1.8f, 140f)
                    3 -> s.sprites += Spr(arrayOf(a.flagWhite), 1.8f, 140f)
                }
                if ((i - homeStart) % 7 == 0) s.sprites += Spr(arrayOf(a.stand), 3.3f, 1900f)
            }
        }
        segAt(finishSeg).sprites += Spr(arrayOf(a.arch), -1.6f, 760f)
        val unitsPerSeg200m = (200f / METERS_PER_UNIT / SEG).toInt()
        for (k in 1..3) segAt(finishSeg - unitsPerSeg200m * k).sprites += Spr(arrayOf(a.poles[k - 1]), -1.22f, 70f)
    }

    // ---------------- Caballos ----------------

    private class Runner(val idx: Int) {
        var z = 0f
        var x = 0f
        var targetX = 0f
        var v = 0f
        var phase = 0f
        var finished = false
        var finishTime = 0f
        var base = 200f
        var n1 = 0f
        var n2 = 0f
        var kick = 0f
    }

    private val runners = horses.indices.map { Runner(it) }
    private val player get() = runners[playerIdx]

    private fun setupRunners() {
        val rnd = Random(System.nanoTime())
        val (lo, hi) = when (difficulty) {
            0 -> Pair(150f, 182f)
            2 -> Pair(198f, 238f)
            else -> Pair(175f, 210f)
        }
        val n = runners.size
        runners.forEachIndexed { i, r ->
            r.z = 3 * SEG
            r.x = if (n == 1) 0f else -0.82f + i * (1.64f / (n - 1))
            r.targetX = r.x
            r.base = lo + rnd.nextFloat() * (hi - lo)
            r.n1 = rnd.nextFloat() * 6f
            r.n2 = rnd.nextFloat() * 6f
            r.kick = 0.03f + rnd.nextFloat() * 0.1f
            r.phase = rnd.nextFloat() * 4f
        }
    }

    // ---------------- Estado ----------------

    private var state = State.GATE
    private var stateTime = 0f
    private var raceTime = 0f
    private var timeScale = 1f
    private var lastNanos = 0L
    var paused = false
        set(value) {
            field = value
            lastNanos = 0L
            if (value) stopGallop()
            invalidate()
        }

    private var camZ = 0f
    private var bgOffset = 0f
    private var order: List<Int> = emptyList()
    private var lastLeader = -1
    private var lastVoice = 0f
    private var saidHome = false
    private var gallopStream = 0
    private var gallopRateT = 0f
    private var buttonPulse = 0f
    private var countShown = -1
    private var winnerFrames: Array<Bitmap>? = null
    private var winnerArmUp: Bitmap? = null
    private var ceremonyStarted = false

    // ---------------- Dibujo ----------------

    private val low: Bitmap = Bitmap.createBitmap(a.lw, a.lh, Bitmap.Config.RGB_565)
    private val lowCanvas = Canvas(low)
    private val lp = Paint().apply { isAntiAlias = false; style = Paint.Style.FILL }
    private val ls = Paint().apply { isAntiAlias = false; style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT }
    private val path = Path()
    private val src = Rect()
    private val dstRect = Rect()
    private val dstF = RectF()
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val hp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }

    private val px1 = FloatArray(DRAW); private val py1 = FloatArray(DRAW); private val pw1 = FloatArray(DRAW)
    private val px2 = FloatArray(DRAW); private val py2 = FloatArray(DRAW); private val pw2 = FloatArray(DRAW)
    private val vis = BooleanArray(DRAW)

    private val grass1 = Color.rgb(74, 150, 64); private val grass2 = Color.rgb(66, 138, 58)
    private val dirt1 = Color.rgb(156, 112, 80); private val dirt2 = Color.rgb(146, 104, 74)
    private val hedge = Color.rgb(40, 100, 45)
    private val railRed = Color.rgb(214, 40, 40)

    private class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val color: Int, val size: Float)
    private val particles = ArrayList<Particle>()
    private val rnd = Random(3)

    private val btnRect = RectF()
    private val pauseRect = RectF()

    private val dateText = SimpleDateFormat("d/MM/yyyy", Locale.getDefault()).format(Date())

    init {
        buildTrack()
        setupRunners()
        camZ = player.z - PLAYER_DZ
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val r = h * 0.17f
        btnRect.set(w - r * 2 - w * 0.04f, h - r * 2 - h * 0.05f, w - w * 0.04f, h - h * 0.05f)
        val pr = h * 0.055f
        pauseRect.set(w - pr * 2 - w * 0.02f, h * 0.03f, w - w * 0.02f, h * 0.03f + pr * 2)
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0f else min(0.05f, (now - lastNanos) / 1e9f)
        lastNanos = now
        if (!paused) update(dt)

        when (state) {
            State.GATE -> drawGate(canvas)
            State.RACE, State.FINISH -> drawRace(canvas)
            State.CEREMONY, State.DONE -> drawCeremony(canvas)
        }
        if (state != State.DONE && !paused) postInvalidateOnAnimation()
    }

    // ---------------- Lógica ----------------

    private fun update(realDt: Float) {
        stateTime += realDt
        buttonPulse = max(0f, buttonPulse - realDt * 4f)
        when (state) {
            State.GATE -> updateGate()
            State.RACE, State.FINISH -> updateRace(realDt)
            State.CEREMONY -> updateCeremony(realDt)
            State.DONE -> {}
        }
        updateParticles(realDt)
    }

    private fun updateGate() {
        val t = stateTime
        if (t > 0.3f && countShown < 0) {
            countShown = 0
            voice.say("Los caballos están en las gateras")
        }
        val marks = floatArrayOf(2.4f, 3.1f, 3.8f)
        for (k in 0..2) {
            if (t >= marks[k] && countShown == k) {
                countShown = k + 1
                sfx.play(sfx.beep, 0.8f)
            }
        }
        if (t >= 4.5f && countShown == 3) {
            countShown = 4
            sfx.play(sfx.go, 1f)
            voice.say("¡Y largaron!")
        }
        if (t >= 5.4f) {
            state = State.RACE
            stateTime = 0f
            raceTime = 0f
            runners.forEach { if (it.idx != playerIdx) it.v = 70f }
            gallopStream = sfx.play(sfx.gallop, 0.45f, loop = true, rate = 0.8f)
        }
    }

    private fun gateOpen() = state == State.GATE && stateTime >= 4.5f

    private fun updateRace(realDt: Float) {
        if (state == State.FINISH) {
            timeScale = if (stateTime < 1.3f) 0.35f else 2.5f
        } else timeScale = 1f
        val dt = realDt * timeScale
        raceTime += dt

        val homeZ = homeStart * SEG
        for (r in runners) {
            if (r.idx == playerIdx) {
                r.v -= r.v * DRAG * dt
                if (r.finished) r.v = max(r.v, 120f)
            } else {
                var target = r.base * (1f + 0.06f * sin(raceTime * 0.7f + r.n1) + 0.04f * sin(raceTime * 1.9f + r.n2))
                if (finishZ - r.z < 1600f) target *= 1f + r.kick
                val lead = r.z - player.z
                if (difficulty == 0 && lead > 350f) target *= 0.84f
                if (difficulty == 1 && lead > 700f) target *= 0.92f
                if (r.finished) target = max(target, 150f)
                r.v += (target - r.v) * 1.6f * dt
            }
            // bloqueos y cambio de carril
            var blocker: Runner? = null
            for (o in runners) {
                if (o === r) continue
                val dz = o.z - r.z
                if (dz in 0f..150f && abs(o.x - r.x) < 0.32f) {
                    if (blocker == null || o.z < blocker.z) blocker = o
                }
            }
            if (blocker != null) {
                if (r.z + 60f > blocker.z) r.v = min(r.v, blocker.v + 4f)
                val leftFree = isFree(r, blocker.x - 0.42f)
                val rightFree = isFree(r, blocker.x + 0.42f)
                r.targetX = when {
                    leftFree && blocker.x - 0.42f > -0.86f -> blocker.x - 0.42f
                    rightFree && blocker.x + 0.42f < 0.86f -> blocker.x + 0.42f
                    else -> r.targetX
                }
            } else if (r.idx != playerIdx && r.z > 6 * SEG) {
                // los caballos de la tablet buscan la baranda interior
                if (isFree(r, r.x - 0.3f)) r.targetX = max(-0.82f, r.targetX - 0.08f * dt)
            }
            r.targetX = r.targetX.coerceIn(-0.86f, 0.86f)
            val step = 0.9f * dt
            r.x += (r.targetX - r.x).coerceIn(-step, step)
            r.z += r.v * dt
            r.phase += r.v * dt * 0.045f
            if (!r.finished && r.z >= finishZ) {
                r.finished = true
                val over = (r.z - finishZ) / max(r.v, 1f)
                r.finishTime = raceTime - over
            }
        }

        // cámara
        camZ = player.z - PLAYER_DZ
        val pc = segAt((player.z / SEG).toInt()).curve
        bgOffset += pc * player.v * dt / SEG * 3f

        // sonido del galope
        gallopRateT -= realDt
        if (gallopRateT <= 0f && gallopStream != 0) {
            gallopRateT = 0.2f
            sfx.setRate(gallopStream, (0.6f + player.v / VMAX * 1.1f).coerceIn(0.5f, 2f))
            sfx.setVolume(gallopStream, (0.15f + player.v / VMAX * 0.6f).coerceIn(0f, 1f))
        }

        // polvo detrás del caballo propio
        if (player.v > 60f && rnd.nextFloat() < player.v / VMAX) {
            val w = width.toFloat()
            val h = height.toFloat()
            particles += Particle(w / 2 + (rnd.nextFloat() - 0.5f) * w * 0.2f, h * 0.86f, (rnd.nextFloat() - 0.5f) * w * 0.3f,
                h * 0.1f + rnd.nextFloat() * h * 0.2f, 0.5f, Color.argb(120, 170, 130, 95), h * 0.015f + rnd.nextFloat() * h * 0.02f)
        }

        // narrador
        val pos = positionOf(playerIdx)
        val leader = runners.maxByOrNull { it.z }!!.idx
        if (state == State.RACE && raceTime - lastVoice > 4f && leader != lastLeader && raceTime > 3f) {
            lastVoice = raceTime
            voice.say(if (leader == playerIdx) "¡${horses[playerIdx].name} toma la punta!" else "¡Pasa adelante ${horses[leader].name}!")
        }
        lastLeader = leader
        if (!saidHome && player.z > homeZ) {
            saidHome = true
            voice.say(if (pos == 1) "¡Entran a la recta final, ${horses[playerIdx].name} va primero!" else "¡Recta final! ¡Vamos ${horses[playerIdx].name}!")
            sfx.play(sfx.cheer, 0.5f)
        }

        if (state == State.RACE && player.finished) {
            state = State.FINISH
            stateTime = 0f
            sfx.play(sfx.cheer, 1f)
        }
        if (state == State.FINISH) {
            val allDone = runners.all { it.finished }
            if ((allDone && stateTime > 2f) || stateTime > 6f) startCeremony()
        }
    }

    private fun isFree(r: Runner, x: Float): Boolean = runners.none { o ->
        o !== r && abs(o.x - x) < 0.3f && abs(o.z - r.z) < 160f
    }

    private fun currentOrder(): List<Int> {
        val fin = runners.filter { it.finished }.sortedBy { it.finishTime }
        val rest = runners.filter { !it.finished }.sortedByDescending { it.z }
        return (fin + rest).map { it.idx }
    }

    private fun positionOf(idx: Int) = currentOrder().indexOf(idx) + 1

    private fun startCeremony() {
        order = currentOrder()
        stopGallop()
        state = State.CEREMONY
        stateTime = 0f
        val winner = horses[order[0]]
        val sw = (width * 0.42f).toInt().coerceAtLeast(120)
        winnerFrames = Array(4) { f -> HorseArt.side(winner, f, sw, false) }
        winnerArmUp = HorseArt.side(winner, 0, sw, true)
    }

    private fun stopGallop() {
        if (gallopStream != 0) {
            sfx.stop(gallopStream)
            gallopStream = 0
        }
    }

    private fun updateCeremony(dt: Float) {
        val t = stateTime
        if (!ceremonyStarted && t > 2.6f) {
            ceremonyStarted = true
            val w = horses[order[0]]
            sfx.play(sfx.win, 1f)
            sfx.play(sfx.cheer, 0.8f)
            voice.say(if (order[0] == playerIdx) "¡Ganó ${w.name}! ¡Felicitaciones, campeón!" else "¡Ganó ${w.name}! ¡Felicitaciones!")
        }
        if (ceremonyStarted && rnd.nextFloat() < 0.8f) {
            val wd = width.toFloat()
            particles += Particle(rnd.nextFloat() * wd, -10f, (rnd.nextFloat() - 0.5f) * 60f, height * (0.15f + rnd.nextFloat() * 0.2f),
                4f, Ui.KID_COLORS[rnd.nextInt(10)], height * 0.012f)
        }
        if (t > 8f) finishCeremony()
    }

    private fun finishCeremony() {
        if (state == State.DONE) return
        state = State.DONE
        listener.onRaceDone(order)
    }

    private fun updateParticles(dt: Float) {
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.x += p.vx * dt; p.y += p.vy * dt; p.life -= dt
            if (p.life <= 0f || p.y > height + 20) it.remove()
        }
        if (particles.size > 220) particles.subList(0, particles.size - 220).clear()
    }

    // ---------------- Toques ----------------

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val act = e.actionMasked
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            val i = e.actionIndex
            val x = e.getX(i)
            val y = e.getY(i)
            when (state) {
                State.GATE, State.RACE -> {
                    if (pauseRect.contains(x, y)) {
                        listener.onPauseRequested(); return true
                    }
                    if (state == State.RACE || gateOpen()) {
                        val cx = btnRect.centerX(); val cy = btnRect.centerY(); val r = btnRect.width() / 2 * 1.35f
                        if ((x - cx) * (x - cx) + (y - cy) * (y - cy) < r * r || x > width * 0.5f) tap()
                    }
                }
                State.FINISH -> tap()
                State.CEREMONY -> if (stateTime > 3.5f) finishCeremony()
                State.DONE -> {}
            }
        }
        return true
    }

    private fun tap() {
        val p = player
        p.v = min(VMAX, p.v + TAP_BOOST)
        buttonPulse = 1f
    }

    // ---------------- Escena: gateras ----------------

    private fun drawBackdrop(c: Canvas, groundTop: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        src.set(a.lw, 0, a.lw * 2, (a.horizon + 2).toInt())
        dstF.set(0f, 0f, w, groundTop)
        c.drawBitmap(a.bg, src, dstF, bmpPaint)
        hp.reset(); hp.color = dirt1
        c.drawRect(0f, groundTop, w, h, hp)
    }

    private fun drawGate(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = stateTime
        val zoom = 1.12f - 0.12f * min(1f, t / 2f)
        c.save()
        c.scale(zoom, zoom, w / 2, h * 0.55f)
        drawBackdrop(c, h * 0.52f)

        val n = horses.size
        val gx0 = w * 0.08f
        val gw = w * 0.84f
        val stall = gw / n
        val top = h * 0.28f
        val beamH = h * 0.1f
        val bottom = h * 0.9f
        val doorTop = h * 0.6f
        val open = if (t < 4.5f) 0f else min(1f, (t - 4.5f) / 0.35f)
        val surge = if (t < 4.5f) 0f else min(1f, (t - 4.5f) / 0.9f)

        // estructura trasera
        hp.reset(); hp.color = Color.rgb(120, 150, 180)
        c.drawRect(gx0 - w * 0.02f, top, gx0 + gw + w * 0.02f, top + beamH * 0.25f, hp)

        // caballos dentro de las gateras (de derecha a izquierda: 1 a la derecha como en la TV)
        for (slot in 0 until n) {
            val i = n - 1 - slot
            val cx = gx0 + stall * (slot + 0.5f)
            val bmp = a.front[i]
            val scale = 1f + surge * 1.4f
            val bw = bmp.width * scale
            val bh = bmp.height * scale
            val by = doorTop + h * 0.06f + surge * h * 0.35f
            val head = sin(t * 3f + i) * h * 0.004f
            dstF.set(cx - bw / 2, by - bh + head, cx + bw / 2, by + head)
            c.drawBitmap(bmp, null, dstF, bmpPaint)
        }
        // postes, viga y números
        for (slot in 0..n) {
            val x = gx0 + stall * slot
            hp.color = Color.rgb(160, 185, 205)
            c.drawRect(x - w * 0.006f, top, x + w * 0.006f, bottom, hp)
        }
        hp.color = Color.rgb(95, 125, 160)
        c.drawRect(gx0 - w * 0.02f, top + beamH * 0.2f, gx0 + gw + w * 0.02f, top + beamH, hp)
        tp.textSize = beamH * 0.55f
        for (slot in 0 until n) {
            val i = n - 1 - slot
            val num = horses[i].number
            val cx = gx0 + stall * (slot + 0.5f)
            val bw = min(stall * 0.7f, beamH * 0.9f)
            hp.color = HorseArt.numberBg(num)
            c.drawRect(cx - bw / 2, top + beamH * 0.28f, cx + bw / 2, top + beamH * 0.92f, hp)
            tp.color = HorseArt.numberFg(num)
            c.drawText(num.toString(), cx, top + beamH * 0.78f, tp)
            if (i == playerIdx) {
                tp.color = Ui.YELLOW
                tp.textSize = beamH * 0.38f
                c.drawText("▼ TÚ", cx, top - beamH * 0.15f, tp)
                tp.textSize = beamH * 0.55f
            }
        }
        // puertas
        for (slot in 0 until n) {
            val l = gx0 + stall * slot + w * 0.006f
            val r = gx0 + stall * (slot + 1) - w * 0.006f
            val half = (r - l) / 2 * (1f - open)
            hp.color = Color.rgb(170, 178, 186)
            c.drawRect(l, doorTop, l + half, bottom, hp)
            c.drawRect(r - half, doorTop, r, bottom, hp)
            hp.color = Color.rgb(130, 138, 146)
            var yy = doorTop + h * 0.03f
            while (yy < bottom) {
                c.drawRect(l, yy, l + half, yy + h * 0.008f, hp)
                c.drawRect(r - half, yy, r, yy + h * 0.008f, hp)
                yy += h * 0.045f
            }
        }
        c.restore()

        // letrero de transmisión
        val slide = min(1f, t / 0.6f)
        val bh = h * 0.085f
        val by = -bh + slide * (bh + h * 0.03f)
        hp.color = Scenery.NAVY
        c.drawRect(w * 0.03f, by, w * 0.97f, by + bh, hp)
        hp.color = Color.rgb(40, 80, 160)
        c.drawRect(w * 0.03f, by, w * 0.2f, by + bh, hp)
        tp.color = Color.WHITE
        tp.textSize = bh * 0.34f
        tp.textAlign = Paint.Align.CENTER
        c.drawText(trackName, w * 0.115f, by + bh * 0.62f, tp)
        tp.textAlign = Paint.Align.LEFT
        tp.textSize = bh * 0.4f
        c.drawText("Carr. 1   ${raceName.uppercase()}   1.000 Mts.", w * 0.22f, by + bh * 0.65f, tp)
        tp.textAlign = Paint.Align.RIGHT
        c.drawText(dateText, w * 0.95f, by + bh * 0.65f, tp)
        tp.textAlign = Paint.Align.CENTER

        // cuenta regresiva
        val label = when (countShown) {
            1 -> "3"; 2 -> "2"; 3 -> "1"; 4 -> "¡LARGARON!"; else -> null
        }
        if (label != null && !(countShown == 4 && t > 5.3f)) {
            tp.textSize = if (countShown == 4) h * 0.13f else h * 0.22f
            tp.color = Color.argb(160, 0, 0, 0)
            c.drawText(label, w / 2 + h * 0.008f, h * 0.5f + h * 0.008f, tp)
            tp.color = Ui.YELLOW
            c.drawText(label, w / 2, h * 0.5f, tp)
        }
        if (countShown == 4) drawButton(c)
        // destello blanco hacia la carrera
        if (t > 5.0f) {
            hp.color = Color.argb((min(1f, (t - 5.0f) / 0.4f) * 255).toInt(), 255, 255, 255)
            c.drawRect(0f, 0f, w, h, hp)
        }
        drawPause(c)
    }

    // ---------------- Escena: carrera ----------------

    private fun trap(c: Canvas, x1: Float, y1: Float, w1: Float, x2: Float, y2: Float, w2: Float, l: Float, r: Float, color: Int) {
        path.reset()
        path.moveTo(x1 + l * w1, y1)
        path.lineTo(x1 + r * w1, y1)
        path.lineTo(x2 + r * w2, y2)
        path.lineTo(x2 + l * w2, y2)
        path.close()
        lp.color = color
        c.drawPath(path, lp)
    }

    private fun renderRoad() {
        val c = lowCanvas
        val lw = a.lw.toFloat()
        val lh = a.lh.toFloat()
        val span = a.bg.width - a.lw
        val off = (((bgOffset % span) + span) % span).toInt()
        src.set(off, 0, off + a.lw, a.lh)
        dstRect.set(0, 0, a.lw, a.lh)
        c.drawBitmap(a.bg, src, dstRect, null)
        lp.color = grass2
        c.drawRect(0f, a.horizon, lw, lh, lp)

        val baseIdx = (camZ / SEG).toInt()
        val basePct = (camZ - baseIdx * SEG) / SEG
        var dx = -(segAt(baseIdx).curve * basePct)
        var x = 0f
        val camX = player.x * ROAD_W
        var maxy = lh
        for (n in 0 until DRAW) {
            val i = baseIdx + n
            val seg = segAt(i)
            val z1 = i * SEG - camZ
            val z2 = z1 + SEG
            vis[n] = false
            val s1 = DEPTH / max(z1, 0.1f)
            val s2 = DEPTH / z2
            px1[n] = lw / 2 + s1 * (x - camX) * lw / 2
            px2[n] = lw / 2 + s2 * (x + dx - camX) * lw / 2
            py1[n] = a.horizon + s1 * CAM_H * lh / 2
            py2[n] = a.horizon + s2 * CAM_H * lh / 2
            pw1[n] = s1 * ROAD_W * lw / 2
            pw2[n] = s2 * ROAD_W * lw / 2
            x += dx
            dx += seg.curve
            if (z1 <= 0f || py2[n] >= maxy) continue
            vis[n] = true
            maxy = py2[n]
        }
        for (n in DRAW - 1 downTo 0) {
            if (!vis[n]) continue
            val i = baseIdx + n
            val seg = segAt(i)
            val alt = (i / 3) % 2 == 0
            val x1 = px1[n]; val y1 = py1[n]; val w1 = pw1[n]
            val x2 = px2[n]; val y2 = py2[n]; val w2 = pw2[n]
            lp.color = if (alt) grass1 else grass2
            c.drawRect(0f, y2, lw, y1 + 1f, lp)
            trap(c, x1, y1, w1, x2, y2, w2, 1.32f, 2.0f, hedge)
            trap(c, x1, y1, w1, x2, y2, w2, -1.12f, 1.12f, if (alt) dirt1 else dirt2)
            if (i == finishSeg) {
                val cols = 12
                for (k in 0 until cols) {
                    val l = -1.12f + k * 2.24f / cols
                    trap(c, x1, y1, w1, x2, y2, w2, l, l + 2.24f / cols, if (k % 2 == 0) Color.WHITE else Color.BLACK)
                }
            }
            val h1 = w1 * 0.08f
            val h2 = w2 * 0.08f
            ls.strokeWidth = max(1f, w1 * 0.022f)
            // baranda interior
            ls.color = Color.WHITE
            c.drawLine(x1 - 1.16f * w1, y1 - h1, x2 - 1.16f * w2, y2 - h2, ls)
            // baranda exterior (a rayas rojas y blancas en la recta final)
            ls.color = if (seg.striped && i % 2 == 0) railRed else Color.WHITE
            c.drawLine(x1 + 1.16f * w1, y1 - h1, x2 + 1.16f * w2, y2 - h2, ls)
            if (i % 2 == 0) {
                ls.strokeWidth = max(1f, w1 * 0.014f)
                ls.color = Color.rgb(170, 170, 170)
                c.drawLine(x1 - 1.16f * w1, y1, x1 - 1.16f * w1, y1 - h1, ls)
                c.drawLine(x1 + 1.16f * w1, y1, x1 + 1.16f * w1, y1 - h1, ls)
            }
        }
    }

    private fun drawSprite(c: Canvas, bmp: Bitmap, sx: Float, sy: Float, dw: Float) {
        if (dw < 1.5f) return
        val dh = dw * bmp.height / bmp.width
        dstF.set(sx - dw / 2, sy - dh, sx + dw / 2, sy)
        if (dstF.right < 0 || dstF.left > width || dstF.bottom < 0) return
        c.drawBitmap(bmp, null, dstF, bmpPaint)
    }

    private fun drawRace(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        renderRoad()
        dstRect.set(0, 0, width, height)
        c.drawBitmap(low, null, dstRect, bmpPaint)
        val k = w / a.lw

        val baseIdx = (camZ / SEG).toInt()
        val anim = ((stateTime * 3).toInt()) % 2
        val sortedRunners = runners.filter { it.idx != playerIdx }.sortedByDescending { it.z }
        for (n in DRAW - 1 downTo 1) {
            if (!vis[n] && n > 1) continue
            val i = baseIdx + n
            val seg = segAt(i)
            if (vis[n]) {
                for (s in seg.sprites) {
                    val bmp = s.bmps[if (s.bmps.size > 1) anim else 0]
                    drawSprite(c, bmp, (px1[n] + s.offset * pw1[n]) * k, py1[n] * k, s.worldW / ROAD_W * pw1[n] * k)
                }
            }
            for (r in sortedRunners) {
                val ri = (r.z / SEG).toInt()
                if (ri != i) continue
                if (r.z - camZ < 40f) continue
                val f = (r.z - ri * SEG) / SEG
                val sx = px1[n] + (px2[n] - px1[n]) * f
                val sy = py1[n] + (py2[n] - py1[n]) * f
                val sw = pw1[n] + (pw2[n] - pw1[n]) * f
                val frame = (r.phase.toInt() and 3)
                val bob = sin(r.phase * 1.57f) * sw * 0.01f
                drawSprite(c, a.rear[r.idx][frame], (sx + r.x * sw) * k, (sy + bob) * k, HORSE_W / ROAD_W * sw * k)
            }
        }
        // caballo propio
        val ps = DEPTH / PLAYER_DZ
        val pw = ps * ROAD_W * a.lw / 2 * k
        val py = (a.horizon + ps * CAM_H * a.lh / 2) * k
        val frame = (player.phase.toInt() and 3)
        val bob = sin(player.phase * 1.57f) * h * 0.008f
        drawSprite(c, a.playerRear[frame], w / 2, py + bob, HORSE_W / ROAD_W * pw)

        for (p in particles) {
            hp.color = p.color
            c.drawCircle(p.x, p.y, p.size, hp)
        }
        drawHud(c)
        if (state == State.FINISH && stateTime < 1.6f) {
            tp.textSize = h * 0.16f
            tp.color = Color.argb(150, 0, 0, 0)
            c.drawText("¡META!", w / 2 + 4, h * 0.4f + 4, tp)
            tp.color = Ui.YELLOW
            c.drawText("¡META!", w / 2, h * 0.4f, tp)
        }
        if (state == State.RACE && stateTime < 0.4f) {
            hp.color = Color.argb(((1f - stateTime / 0.4f) * 255).toInt(), 255, 255, 255)
            c.drawRect(0f, 0f, w, h, hp)
        }
    }

    private fun drawHud(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val pos = positionOf(playerIdx)
        // cuadro de posición
        val bx = w * 0.02f
        val by = h * 0.03f
        val bw = w * 0.2f
        val bh = h * 0.16f
        hp.color = Color.argb(215, 20, 24, 60)
        c.drawRoundRect(RectF(bx, by, bx + bw, by + bh), h * 0.02f, h * 0.02f, hp)
        val sq = bh * 0.16f
        for (r in 0 until 3) for (q in 0 until 3) {
            hp.color = if ((r + q) % 2 == 0) Color.WHITE else Color.rgb(220, 38, 38)
            c.drawRect(bx + bh * 0.12f + q * sq, by + bh * 0.14f + r * sq, bx + bh * 0.12f + (q + 1) * sq, by + bh * 0.14f + (r + 1) * sq, hp)
        }
        tp.textAlign = Paint.Align.LEFT
        tp.color = Color.WHITE
        tp.textSize = bh * 0.48f
        c.drawText("${pos}º", bx + bh * 0.75f, by + bh * 0.56f, tp)
        tp.textSize = bh * 0.2f
        tp.color = Color.rgb(200, 205, 230)
        c.drawText("de ${horses.size}", bx + bh * 0.75f + tp.textSize * 3.2f, by + bh * 0.56f, tp)
        val left = max(0f, (finishZ - player.z) * METERS_PER_UNIT)
        tp.color = Ui.YELLOW
        tp.textSize = bh * 0.22f
        c.drawText(if (left > 0) "Faltan ${(left / 10).toInt() * 10} m" else "¡Llegaste!", bx + bh * 0.12f, by + bh * 0.88f, tp)
        tp.textAlign = Paint.Align.CENTER

        // barra de avance
        val l = w * 0.3f
        val r = w * 0.78f
        val y = h * 0.075f
        hp.color = Color.argb(160, 0, 0, 0)
        c.drawRoundRect(RectF(l, y - h * 0.012f, r, y + h * 0.012f), h * 0.012f, h * 0.012f, hp)
        hp.color = Color.rgb(52, 211, 153)
        val pf = (player.z / finishZ).coerceIn(0f, 1f)
        c.drawRoundRect(RectF(l, y - h * 0.012f, l + (r - l) * pf, y + h * 0.012f), h * 0.012f, h * 0.012f, hp)
        for (rn in runners) {
            val f = (rn.z / finishZ).coerceIn(0f, 1f)
            val cx = l + (r - l) * f
            val rad = if (rn.idx == playerIdx) h * 0.022f else h * 0.014f
            hp.color = HorseArt.numberBg(horses[rn.idx].number)
            c.drawCircle(cx, y, rad, hp)
            if (rn.idx == playerIdx) {
                ls.color = Color.WHITE; ls.strokeWidth = h * 0.005f; ls.isAntiAlias = true
                c.drawCircle(cx, y, rad, ls)
                ls.isAntiAlias = false
            }
        }
        if (state == State.RACE) drawButton(c)
        drawPause(c)
    }

    private fun drawButton(c: Canvas) {
        val h = height.toFloat()
        val cx = btnRect.centerX()
        val cy = btnRect.centerY()
        val r = btnRect.width() / 2 * (1f + buttonPulse * 0.08f)
        hp.color = Color.argb(90, 0, 0, 0)
        c.drawCircle(cx + h * 0.008f, cy + h * 0.01f, r, hp)
        hp.color = Color.rgb(34, 197, 94)
        c.drawCircle(cx, cy, r, hp)
        hp.color = Color.argb(70, 255, 255, 255)
        c.drawCircle(cx, cy - r * 0.15f, r * 0.8f, hp)
        // anillo de velocidad
        val speed = (player.v / VMAX).coerceIn(0f, 1f)
        ls.isAntiAlias = true
        ls.strokeWidth = r * 0.12f
        ls.color = Color.argb(80, 0, 0, 0)
        c.drawCircle(cx, cy, r * 1.08f, ls)
        ls.color = Ui.YELLOW
        c.drawArc(RectF(cx - r * 1.08f, cy - r * 1.08f, cx + r * 1.08f, cy + r * 1.08f), -90f, 360f * speed, false, ls)
        ls.isAntiAlias = false
        tp.color = Color.WHITE
        tp.textSize = r * 0.36f
        c.drawText("¡CORRE!", cx, cy + r * 0.13f, tp)
    }

    private fun drawPause(c: Canvas) {
        hp.color = Color.argb(120, 0, 0, 0)
        c.drawCircle(pauseRect.centerX(), pauseRect.centerY(), pauseRect.width() / 2, hp)
        hp.color = Color.WHITE
        val s = pauseRect.width() * 0.12f
        c.drawRect(pauseRect.centerX() - s * 2, pauseRect.centerY() - s * 2.2f, pauseRect.centerX() - s * 0.6f, pauseRect.centerY() + s * 2.2f, hp)
        c.drawRect(pauseRect.centerX() + s * 0.6f, pauseRect.centerY() - s * 2.2f, pauseRect.centerX() + s * 2f, pauseRect.centerY() + s * 2.2f, hp)
    }

    // ---------------- Escena: premiación ----------------

    private fun drawCeremony(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = stateTime
        // edificio
        hp.reset()
        hp.shader = LinearGradient(0f, 0f, 0f, h * 0.45f, Color.rgb(220, 222, 226), Color.rgb(190, 193, 200), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h * 0.45f, hp)
        hp.shader = null
        hp.isAntiAlias = true
        var x = w * 0.03f
        while (x < w) {
            hp.color = Color.rgb(60, 72, 92)
            c.drawRect(x, h * 0.05f, x + w * 0.12f, h * 0.2f, hp)
            c.drawRect(x, h * 0.25f, x + w * 0.12f, h * 0.4f, hp)
            hp.color = Color.argb(70, 255, 255, 255)
            c.drawRect(x + w * 0.01f, h * 0.06f, x + w * 0.03f, h * 0.19f, hp)
            x += w * 0.15f
        }
        // letrero azul
        hp.color = Scenery.NAVY
        c.drawRect(0f, h * 0.42f, w, h * 0.55f, hp)
        tp.color = Color.WHITE
        tp.textSize = h * 0.075f
        c.drawText("GANADOR  ·  ${trackName.uppercase()}", w / 2, h * 0.51f, tp)
        // reja blanca y jardín
        hp.color = Color.rgb(50, 120, 50)
        c.drawRect(0f, h * 0.55f, w, h * 0.66f, hp)
        hp.color = Color.rgb(220, 60, 70)
        val fr = Random(5)
        repeat(40) { c.drawCircle(fr.nextFloat() * w, h * (0.57f + fr.nextFloat() * 0.07f), h * 0.008f, hp) }
        hp.color = Color.WHITE
        var fx = 0f
        while (fx < w) {
            c.drawRect(fx, h * 0.56f, fx + w * 0.008f, h * 0.66f, hp)
            fx += w * 0.025f
        }
        c.drawRect(0f, h * 0.58f, w, h * 0.592f, hp)
        // piso de adoquines
        hp.color = Color.rgb(176, 150, 140)
        c.drawRect(0f, h * 0.66f, w, h, hp)
        hp.color = Color.rgb(160, 134, 124)
        var py = h * 0.68f
        while (py < h) {
            c.drawRect(0f, py, w, py + h * 0.004f, hp)
            py += h * 0.05f
        }

        // caballo ganador entrando
        val frames = winnerFrames
        val armUp = winnerArmUp
        if (frames != null && armUp != null) {
            val walk = min(1f, t / 2.5f)
            val cx = -w * 0.25f + (w * 0.42f) * (1f - (1f - walk) * (1f - walk))
            val bmp = if (t < 2.5f) frames[((t * 6).toInt()) and 3] else armUp
            val bw = bmp.width.toFloat()
            val bh = bmp.height.toFloat()
            dstF.set(cx - bw / 2 + w * 0.1f, h * 0.96f - bh, cx + bw / 2 + w * 0.1f, h * 0.96f)
            c.drawBitmap(bmp, null, dstF, bmpPaint)
        }
        // trofeo y textos
        if (t > 2.6f) {
            val s = min(1f, (t - 2.6f) / 0.5f)
            drawTrophy(c, w * 0.83f, h * 0.9f, h * 0.32f * s)
            val win = horses[order[0]]
            val boxW = w * 0.5f
            val boxH = h * 0.22f
            val bx = w * 0.5f - boxW / 2
            val by = h * 0.06f
            hp.color = Color.argb((235 * s).toInt(), 20, 24, 60)
            c.drawRoundRect(RectF(bx, by, bx + boxW, by + boxH), h * 0.03f, h * 0.03f, hp)
            tp.color = Ui.YELLOW
            tp.textSize = boxH * 0.3f
            c.drawText(if (order[0] == playerIdx) "¡GANASTE!" else "¡GANADOR!", w / 2, by + boxH * 0.4f, tp)
            tp.color = Color.WHITE
            tp.textSize = boxH * 0.26f
            c.drawText("${win.number}  ${win.name}", w / 2, by + boxH * 0.8f, tp)
        }
        for (p in particles) {
            hp.color = p.color
            c.drawRect(p.x, p.y, p.x + p.size, p.y + p.size * 1.6f, hp)
        }
        if (t > 3.5f && state == State.CEREMONY) {
            tp.color = Color.argb(200, 255, 255, 255)
            tp.textSize = h * 0.04f
            c.drawText("Toca la pantalla para continuar", w / 2, h * 0.98f, tp)
        }
    }

    private fun drawTrophy(c: Canvas, cx: Float, bottom: Float, size: Float) {
        if (size < 2f) return
        val gold = Color.rgb(250, 196, 40)
        val dark = Color.rgb(200, 140, 20)
        hp.color = dark
        c.drawRect(cx - size * 0.3f, bottom - size * 0.12f, cx + size * 0.3f, bottom, hp)
        hp.color = gold
        c.drawRect(cx - size * 0.08f, bottom - size * 0.4f, cx + size * 0.08f, bottom - size * 0.12f, hp)
        c.drawArc(RectF(cx - size * 0.35f, bottom - size, cx + size * 0.35f, bottom - size * 0.3f), 0f, 180f, true, hp)
        c.drawRect(cx - size * 0.35f, bottom - size, cx + size * 0.35f, bottom - size * 0.65f, hp)
        ls.isAntiAlias = true
        ls.color = gold
        ls.strokeWidth = size * 0.06f
        c.drawArc(RectF(cx - size * 0.52f, bottom - size * 0.95f, cx - size * 0.22f, bottom - size * 0.6f), 90f, 180f, false, ls)
        c.drawArc(RectF(cx + size * 0.22f, bottom - size * 0.95f, cx + size * 0.52f, bottom - size * 0.6f), -90f, 180f, false, ls)
        ls.isAntiAlias = false
        hp.color = Color.WHITE
        c.drawPath(HorseArt.star(cx, bottom - size * 0.72f, size * 0.12f), hp)
    }

    fun release() {
        stopGallop()
    }

    @Suppress("unused")
    private fun ease(x: Float) = 1f - exp(-x)
}
