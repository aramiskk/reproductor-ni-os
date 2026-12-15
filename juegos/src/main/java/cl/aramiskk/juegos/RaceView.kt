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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Resultado de una partida. */
data class RaceResult(
    val mode: GameMode,
    val order: List<Int>,
    val seconds: Float,
    val meters: Int,
    val shoes: Int,
    val record: Boolean,
    val ghost: String = ""
)

/**
 * Juego con cámara detrás del caballo (pista en perspectiva).
 * Modos: clásico, contrarreloj, obstáculos y galope sin fin.
 */
@SuppressLint("ViewConstructor")
class RaceView(
    context: Context,
    private val mode: GameMode,
    private val horses: List<HorseCfg>,
    private val playerIdx: Int,
    private val difficulty: Int,
    private val a: RaceAssets,
    private val trackName: String,
    private val raceName: String,
    private val bestTime: Float,
    private val bestRun: Int,
    private val ghostData: String,
    private val sfx: Sfx,
    private val voice: Voice,
    private val listener: Listener
) : View(context) {

    interface Listener {
        fun onRaceDone(result: RaceResult)
        fun onPauseRequested()
    }

    companion object {
        const val SEG = 50f
        const val ROAD_W = 1000f
        const val CAM_H = 500f
        const val DEPTH = 0.84f
        const val DRAW = 90
        const val PLAYER_DZ = 480f
        const val HORSE_W = 260f
        const val MAX_WHIPS = 2
        const val VMAX = 295f
        const val VBOOST = 385f
        const val BOOST_TIME = 3f
        const val CHARGE_PER_TAP = 0.016f
        const val JUMP_TIME = 0.75f
        const val GATE_OPEN = 9.4f
        const val GHOST_STEP = 0.2f
        const val JUMP_H = 260f
        const val METERS_PER_UNIT = 1000f / 6400f
        val LANES = floatArrayOf(-0.62f, 0f, 0.62f)
    }

    private enum class State { STORY, GATE, COUNTDOWN, RACE, SIDE, PHOTO, CEREMONY, CAUGHT, DONE }

    private val classicLike = mode == GameMode.CLASSIC || mode == GameMode.OBSTACLES
    private val runnerMode = mode == GameMode.RUNNER
    private val useGate = classicLike || mode == GameMode.TIME_TRIAL
    private val camH = if (runnerMode) 1300f else CAM_H
    private val playerDz = if (runnerMode) 1150f else PLAYER_DZ
    private val horseW = if (runnerMode) 330f else HORSE_W
    private val tapMeter = TapMeter()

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
    private val hurdles = ArrayList<Float>()

    private fun addRoad(enter: Int, hold: Int, leave: Int, curve: Float) {
        for (i in 0 until enter) segs += Seg(curve * (i / enter.toFloat()))
        for (i in 0 until hold) segs += Seg(curve)
        for (i in 0 until leave) segs += Seg(curve * (1f - i / leave.toFloat()))
    }

    private fun segAt(i: Int): Seg {
        if (runnerMode) {
            while (segs.size <= max(i, 0)) genRunnerSeg(segs.size)
        }
        return segs[i.coerceIn(0, segs.size - 1)]
    }

    private fun genRunnerSeg(i: Int) {
        val curve = if (i < 20) 0f else (2.2f * sin(i / 37f) * sin(i / 91f))
        val s = Seg(curve)
        val r = Random(i * 7919)
        if (i % 3 == 0) s.sprites += Spr(arrayOf(a.tree), 2.2f + r.nextFloat() * 0.9f, 560f)
        if (i % 4 == 1) s.sprites += Spr(arrayOf(a.tree), -2.2f - r.nextFloat() * 0.9f, 520f)
        if (i % 6 == 2) s.sprites += Spr(a.flagChile, 1.5f, 140f)
        if (i % 6 == 5) s.sprites += Spr(a.flagChile, -1.5f, 140f)
        if (i % 40 == 20) s.sprites += Spr(arrayOf(a.stand), 3.3f, 1900f)
        s.striped = (i / 60) % 2 == 1
        segs += s
    }

    private fun buildTrack() {
        if (runnerMode) {
            finishZ = Float.MAX_VALUE
            return
        }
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
        val per200 = (200f / METERS_PER_UNIT / SEG).toInt()
        for (k in 1..3) segAt(finishSeg - per200 * k).sprites += Spr(arrayOf(a.poles[k - 1]), -1.22f, 70f)
        if (mode == GameMode.OBSTACLES) {
            var i = 18
            while (i < finishSeg - 8) {
                hurdles += i * SEG + SEG / 2; i += 13
            }
        }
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
        var charge = 0f
        var boostT = 0f
        var whips = 0
        var jumpT = -1f
        var stumbleT = 0f
        var nextHurdle = 0
        var jumpPlanned = false
        var jumpOk = true
        val jumpH: Float get() = if (jumpT < 0f) 0f else (sin(PI * (jumpT / JUMP_TIME)).toFloat() * JUMP_H)
    }

    private val runners = horses.indices.map { Runner(it) }
    private val player get() = runners[playerIdx]

    private fun setupRunners() {
        val rnd = Random(System.nanoTime())
        val (lo, hi) = when (difficulty) {
            0 -> Pair(0.66f * VMAX, 0.74f * VMAX)
            2 -> Pair(0.86f * VMAX, 0.95f * VMAX)
            else -> Pair(0.76f * VMAX, 0.85f * VMAX)
        }
        val n = runners.size
        runners.forEachIndexed { i, r ->
            r.z = 3 * SEG
            r.x = if (n == 1) 0f else -0.82f + i * (1.64f / (n - 1))
            r.targetX = r.x
            r.base = lo + rnd.nextFloat() * (hi - lo)
            r.n1 = rnd.nextFloat() * 6f
            r.n2 = rnd.nextFloat() * 6f
            r.kick = 0.03f + rnd.nextFloat() * 0.08f
            r.phase = rnd.nextFloat() * 4f
        }
        if (runnerMode) {
            player.x = 0f; player.targetX = 0f; player.v = 0f
        }
        if (mode == GameMode.TIME_TRIAL) {
            player.x = -0.3f; player.targetX = -0.3f
        }
    }

    // ---------------- Galope sin fin ----------------

    private class Obj(val z: Float, val lane: Int, val type: Int) {
        var taken = false
    }

    private val BALE = 0
    private val BARRIER = 1
    private val SHOE = 2
    private val objs = ArrayList<Obj>()
    private var nextSpawn = 1800f
    private var lane = 1
    private var lives = 3
    private var shoes = 0
    private var invulnT = 0f
    private val spawnRnd = Random(System.nanoTime())

    private fun spawnObjects() {
        while (nextSpawn < player.z + 4800f) {
            val z = nextSpawn
            val free = spawnRnd.nextInt(3)
            when (spawnRnd.nextInt(4)) {
                0 -> for (l in 0..2) if (l != free) objs += Obj(z, l, BARRIER)
                1 -> for (l in 0..2) objs += Obj(z, l, BALE)
                2 -> {
                    val other = (free + 1 + spawnRnd.nextInt(2)) % 3
                    objs += Obj(z, other, BARRIER)
                    objs += Obj(z, 3 - free - other, BALE)
                }
                else -> objs += Obj(z, spawnRnd.nextInt(3), if (spawnRnd.nextBoolean()) BALE else BARRIER)
            }
            for (k in 1..5) objs += Obj(z + 140f + k * 80f, free, SHOE)
            nextSpawn += 900f + spawnRnd.nextFloat() * 600f + player.v * 1.2f
        }
        objs.removeAll { it.z < camZ - 100f }
    }

    // ---------------- Estado ----------------

    private var state = if (runnerMode) State.STORY else if (useGate) State.GATE else State.COUNTDOWN

    // contrarreloj: caballo fantasma del récord y tiempos parciales
    private val ghost: FloatArray = ghostData.split(",").mapNotNull { it.toFloatOrNull() }.toFloatArray()
    private val samples = ArrayList<Float>()
    private var sampleT = 0f
    private var nextSplit = 1
    // galope sin fin: el Papá gui persigue
    private var chaseFlash = 0f
    private var storyVoice = false
    private var caughtVoice = false
    private var stateTime = 0f
    private var raceTime = 0f
    private var lastNanos = 0L
    var paused = false
        set(value) {
            field = value
            lastNanos = 0L
            if (value) stopGallop()
            else if (state == State.RACE || state == State.SIDE) startGallop()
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
    private var sideCam = 0f
    private var shakeT = 0f
    private var message: String? = null
    private var messageT = 0f
    private var resultSent = false
    private var newRecord = false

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
    private val side = if (a.side.isNotEmpty()) SideRenderer(a) else null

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
    private val whipRect = RectF()
    private val jumpRect = RectF()
    private val leftRect = RectF()
    private val rightRect = RectF()
    private val pauseRect = RectF()
    private var swipeX = 0f
    private var swipeY = 0f
    private var swipeId = -1

    private val dateText = SimpleDateFormat("d/MM/yyyy", Locale.getDefault()).format(Date())

    init {
        buildTrack()
        setupRunners()
        camZ = player.z - playerDz
        if (runnerMode) spawnObjects()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val r = h * 0.17f
        btnRect.set(w - r * 2 - w * 0.03f, h - r * 2 - h * 0.05f, w - w * 0.03f, h - h * 0.05f)
        val wr = h * 0.1f
        whipRect.set(btnRect.left - wr * 2.4f, h - wr * 2 - h * 0.06f, btnRect.left - wr * 0.4f, h - h * 0.06f)
        val jr = h * 0.14f
        jumpRect.set(w * 0.03f, h - jr * 2 - h * 0.05f, w * 0.03f + jr * 2, h - h * 0.05f)
        if (runnerMode) {
            val br = h * 0.13f
            leftRect.set(w * 0.03f, h - br * 2 - h * 0.05f, w * 0.03f + br * 2, h - h * 0.05f)
            rightRect.set(w - w * 0.03f - br * 2, h - br * 2 - h * 0.05f, w - w * 0.03f, h - h * 0.05f)
            jumpRect.set(w / 2f - br, h - br * 2 - h * 0.05f, w / 2f + br, h - h * 0.05f)
        }
        val pr = h * 0.055f
        pauseRect.set(w - pr * 2 - w * 0.02f, h * 0.03f, w - w * 0.02f, h * 0.03f + pr * 2)
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0f else min(0.05f, (now - lastNanos) / 1e9f)
        lastNanos = now
        if (!paused) update(dt)

        when (state) {
            State.STORY -> drawStory(canvas)
            State.CAUGHT -> drawCaught(canvas)
            State.GATE -> drawGate(canvas)
            State.COUNTDOWN, State.RACE -> drawRace(canvas)
            State.SIDE, State.PHOTO -> drawSide(canvas)
            State.CEREMONY, State.DONE -> if (classicLike) drawCeremony(canvas) else drawRace(canvas)
        }
        if (state != State.DONE && !paused) postInvalidateOnAnimation()
    }

    // ---------------- Lógica ----------------

    private fun update(realDt: Float) {
        stateTime += realDt
        buttonPulse = max(0f, buttonPulse - realDt * 4f)
        shakeT = max(0f, shakeT - realDt)
        messageT = max(0f, messageT - realDt)
        when (state) {
            State.STORY -> updateStory()
            State.CAUGHT -> if (stateTime > 4.2f) {
                state = State.DONE
                sendResult()
            }
            State.GATE -> updateGate()
            State.COUNTDOWN -> updateCountdown()
            State.RACE -> updateRace(realDt, 1f)
            State.SIDE -> {
                updateRace(realDt, 0.45f)
                val leader = runners.maxByOrNull { it.z }!!
                val target = min(leader.z - 60f, finishZ + 120f)
                sideCam += (target - sideCam) * min(1f, realDt * 3f)
                val top = min(3, runners.size)
                val done = runners.count { it.finished } >= top
                if ((done && stateTime > 1.2f) || stateTime > 6f) {
                    state = State.PHOTO; stateTime = 0f
                    order = currentOrder()
                    sfx.play(sfx.pop, 1f)
                }
            }
            State.PHOTO -> if (stateTime > 2.2f) startCeremony()
            State.CEREMONY -> updateCeremony(realDt)
            State.DONE -> {}
        }
        updateParticles(realDt)
    }

    private fun updateGate() {
        val t = stateTime
        if (t > 0.2f && countShown < 0) {
            countShown = 0
            sfx.play(sfx.bugle, 1f)
        }
        val marks = floatArrayOf(GATE_OPEN - 2.1f, GATE_OPEN - 1.4f, GATE_OPEN - 0.7f)
        for (k in 0..2) {
            if (t >= marks[k] && countShown == k) {
                countShown = k + 1
                sfx.play(sfx.beep, 0.8f)
            }
        }
        if (t >= GATE_OPEN && countShown == 3) {
            countShown = 4
            sfx.play(sfx.go, 1f)
            voice.say("¡Y largaron!")
        }
        if (t >= GATE_OPEN + 0.9f) startRace()
    }

    private fun updateCountdown() {
        val t = stateTime
        val marks = floatArrayOf(0.6f, 1.3f, 2.0f)
        if (countShown < 0) countShown = 0
        for (k in 0..2) {
            if (t >= marks[k] && countShown == k) {
                countShown = k + 1
                sfx.play(sfx.beep, 0.8f)
            }
        }
        if (t >= 2.7f && countShown == 3) {
            countShown = 4
            sfx.play(sfx.go, 1f)
            voice.say(if (runnerMode) "¡A galopar!" else "¡Ya!")
            startRace()
        }
    }

    private fun startRace() {
        state = State.RACE
        stateTime = 0f
        raceTime = 0f
        runners.forEach { if (it.idx != playerIdx) it.v = 70f }
        if (runnerMode) player.v = 230f
        startGallop()
    }

    private fun startGallop() {
        if (gallopStream == 0) gallopStream = sfx.play(sfx.gallop, 0.45f, loop = true, rate = 0.8f)
    }

    private fun gateOpen() = state == State.GATE && stateTime >= GATE_OPEN

    private fun updateRace(realDt: Float, scale: Float) {
        val dt = realDt * scale
        raceTime += dt

        for (r in runners) {
            val prevZ = r.z
            if (r.jumpT >= 0f) {
                r.jumpT += dt
                if (r.jumpT >= JUMP_TIME) r.jumpT = -1f
            }
            r.stumbleT = max(0f, r.stumbleT - dt)
            if (r.boostT > 0f) r.boostT = max(0f, r.boostT - dt)

            if (runnerMode) {
                r.v = min(430f, r.v + 5f * dt)
                if (r.stumbleT > 0f) r.v = max(150f, r.v - 200f * dt)
            } else if (r.idx == playerIdx) {
                r.v = TapMeter.approach(r.v, tapMeter.rate(), VMAX, r.boostT > 0f, VBOOST, dt)
                if (r.stumbleT > 0f) r.v = min(r.v, 0.35f * VMAX)
                if (r.finished) r.v = max(r.v, 120f)
            } else {
                var target = r.base * (1f + 0.06f * sin(raceTime * 0.7f + r.n1) + 0.04f * sin(raceTime * 1.9f + r.n2))
                if (finishZ - r.z < 1600f) target *= 1f + r.kick
                val lead = r.z - player.z
                if (difficulty == 0 && lead > 350f) target *= 0.84f
                if (difficulty == 1 && lead > 700f) target *= 0.92f
                // los caballos de la tablet usan la fusta hasta 2 veces, en la segunda mitad
                if (r.whips < MAX_WHIPS && r.boostT <= 0f && r.z > finishZ * (0.45f + 0.25f * r.whips) && rnd.nextFloat() < 0.008f) {
                    r.whips++; r.boostT = BOOST_TIME
                }
                if (r.boostT > 0f) target = max(target * 1.18f, target + 40f)
                if (r.finished) target = max(target, 150f)
                if (r.stumbleT > 0f) target *= 0.35f
                r.v += (target - r.v) * 1.6f * dt
            }

            if (!runnerMode) {
                // adelantar sin montarse: mirar hacia adelante y cambiar de carril
                var blocker: Runner? = null
                for (o in runners) {
                    if (o === r) continue
                    val dz = o.z - r.z
                    if (dz in 0f..260f && abs(o.x - r.x) < 0.42f) {
                        if (blocker == null || o.z < blocker.z) blocker = o
                    }
                }
                if (blocker != null) {
                    if (blocker.z - r.z < 110f) r.v = min(r.v, blocker.v + 3f)
                    val l = blocker.x - 0.5f
                    val rr = blocker.x + 0.5f
                    r.targetX = when {
                        l > -0.86f && isFree(r, l) -> l
                        rr < 0.86f && isFree(r, rr) -> rr
                        else -> r.targetX
                    }
                } else if (r.idx != playerIdx && r.z > 6 * SEG && isFree(r, r.x - 0.35f)) {
                    r.targetX = max(-0.82f, r.targetX - 0.08f * dt)
                }
                r.targetX = r.targetX.coerceIn(-0.86f, 0.86f)
            } else {
                r.targetX = LANES[lane]
            }
            val step = (if (runnerMode) 4.5f else 0.9f) * dt
            r.x += (r.targetX - r.x).coerceIn(-step, step)
            r.z += r.v * dt
            r.phase += r.v * dt * 0.045f

            // vallas
            if (mode == GameMode.OBSTACLES && r.nextHurdle < hurdles.size) {
                val hz = hurdles[r.nextHurdle]
                if (r.idx != playerIdx && !r.jumpPlanned && hz - r.z < r.v * 0.36f && hz > r.z) {
                    r.jumpPlanned = true
                    val p = when (difficulty) { 0 -> 0.75f; 2 -> 0.97f; else -> 0.88f }
                    r.jumpOk = rnd.nextFloat() < p
                    if (r.jumpOk && r.jumpT < 0f) r.jumpT = 0f
                }
                if (prevZ < hz && r.z >= hz) {
                    r.nextHurdle++
                    r.jumpPlanned = false
                    if (r.jumpH < 60f) {
                        r.stumbleT = 0.9f
                        r.v *= 0.35f
                        if (r.idx == playerIdx) {
                            shakeT = 0.5f; sfx.play(sfx.wrong, 0.8f); showMessage("¡Uy! ¡Salta la valla!")
                        }
                    } else if (r.idx == playerIdx) sfx.play(sfx.pop, 0.8f)
                }
            }

            if (!runnerMode && !r.finished && r.z >= finishZ) {
                r.finished = true
                r.finishTime = raceTime - (r.z - finishZ) / max(r.v, 1f)
            }
        }
        if (!runnerMode) separate()
        if (mode == GameMode.TIME_TRIAL && state == State.RACE) trialUpdate(dt)

        // galope sin fin: choques y herraduras
        if (runnerMode) {
            invulnT = max(0f, invulnT - dt)
            chaseFlash = max(0f, chaseFlash - dt)
            val p = player
            val pz0 = p.z - p.v * dt
            for (o in objs) {
                if (o.taken || o.z <= pz0 || o.z > p.z) continue
                if (abs(LANES[o.lane] - p.x) > 0.32f) continue
                when (o.type) {
                    SHOE -> if (p.jumpH < 140f) {
                        o.taken = true; shoes++; sfx.play(sfx.pop, 0.6f, rate = 1.3f)
                    }
                    BALE -> if (p.jumpH < 110f && invulnT <= 0f) crash("¡Salta los fardos!")
                    BARRIER -> if (invulnT <= 0f) crash("¡Esquiva las barreras!")
                }
            }
            spawnObjects()
            if (lives <= 0 && state == State.RACE) {
                state = State.CAUGHT
                stateTime = 0f
                stopGallop()
                val meters = (p.z * METERS_PER_UNIT).toInt()
                newRecord = meters > bestRun
            }
        }

        // cámara
        camZ = player.z - playerDz
        val pc = segAt((player.z / SEG).toInt()).curve
        bgOffset += pc * player.v * dt / SEG * 3f

        // sonido del galope
        gallopRateT -= realDt
        if (gallopRateT <= 0f && gallopStream != 0) {
            gallopRateT = 0.2f
            val top = if (runnerMode) 430f else VMAX
            sfx.setRate(gallopStream, (0.6f + player.v / top * 1.1f).coerceIn(0.5f, 2f))
            sfx.setVolume(gallopStream, (0.15f + player.v / top * 0.6f).coerceIn(0f, 1f))
        }

        // polvo
        if (state == State.RACE && player.v > 60f && player.jumpT < 0f && rnd.nextFloat() < player.v / VMAX) {
            val w = width.toFloat()
            val h = height.toFloat()
            particles += Particle(w / 2 + (rnd.nextFloat() - 0.5f) * w * (if (runnerMode) 0.08f else 0.16f), h * (if (runnerMode) 0.76f else 0.84f), (rnd.nextFloat() - 0.5f) * w * 0.3f,
                h * 0.1f + rnd.nextFloat() * h * 0.2f, 0.5f, Color.argb(120, 170, 130, 95), h * 0.012f + rnd.nextFloat() * h * 0.018f)
        }

        if (classicLike && state == State.RACE) narrate()

        if (state == State.RACE && !runnerMode) {
            if (classicLike) {
                val leader = runners.maxByOrNull { it.z }!!
                if (finishZ - leader.z < 260f) {
                    state = State.SIDE
                    stateTime = 0f
                    sideCam = leader.z - 60f
                    sfx.play(sfx.cheer, 1f)
                    voice.say("¡Se viene la llegada!")
                }
            } else if (player.finished) {
                state = State.DONE
                stopGallop()
                val t = player.finishTime
                newRecord = bestTime <= 0f || t < bestTime
                voice.say(if (newRecord) "¡Nuevo récord!" else "¡Llegaste!")
                sfx.play(if (newRecord) sfx.win else sfx.cheer, 1f)
                postDelayed({ sendResult() }, 1500)
            }
        }
    }

    private fun narrate() {
        val pos = positionOf(playerIdx)
        val leader = runners.maxByOrNull { it.z }!!.idx
        if (raceTime - lastVoice > 4f && leader != lastLeader && raceTime > 3f) {
            lastVoice = raceTime
            voice.say(if (leader == playerIdx) "¡${horses[playerIdx].name} toma la punta!" else "¡Pasa adelante ${horses[leader].name}!")
        }
        lastLeader = leader
        if (!saidHome && player.z > homeStart * SEG) {
            saidHome = true
            voice.say(if (pos == 1) "¡Recta final, ${horses[playerIdx].name} va primero!" else "¡Recta final! ¡Vamos ${horses[playerIdx].name}!")
            sfx.play(sfx.cheer, 0.5f)
        }
    }

    private fun ghostZ(t: Float): Float {
        if (ghost.isEmpty()) return -1f
        val fi = t / GHOST_STEP
        val i = fi.toInt()
        if (i + 1 < ghost.size) return ghost[i] + (ghost[i + 1] - ghost[i]) * (fi - i)
        return ghost.last() + (t - (ghost.size - 1) * GHOST_STEP) * 220f
    }

    private fun ghostTimeAt(z: Float): Float {
        for (i in 1 until ghost.size) {
            if (ghost[i] >= z) {
                val d = ghost[i] - ghost[i - 1]
                val f = if (d > 0f) (z - ghost[i - 1]) / d else 0f
                return (i - 1 + f) * GHOST_STEP
            }
        }
        return -1f
    }

    private fun trialUpdate(dt: Float) {
        if (!player.finished) {
            sampleT += dt
            while (sampleT >= GHOST_STEP) {
                samples += player.z
                sampleT -= GHOST_STEP
            }
        }
        if (nextSplit <= 3 && player.z >= finishZ * nextSplit / 4f) {
            val meters = nextSplit * 250
            val tg = ghostTimeAt(finishZ * nextSplit / 4f)
            if (tg > 0f) {
                val diff = raceTime - tg
                if (diff < 0f) {
                    showMessage("$meters m: ¡" + String.format(Locale.US, "%.1f", -diff) + " s más rápido que tu récord!")
                    voice.say("¡Le vas ganando a tu récord!")
                    sfx.play(sfx.pop, 0.9f, rate = 1.4f)
                } else {
                    showMessage("$meters m: " + String.format(Locale.US, "%.1f", diff) + " s detrás de tu récord")
                    voice.say("¡Más rápido! ¡Tú puedes!")
                }
            } else {
                showMessage("¡$meters metros!")
                voice.say("$meters metros")
            }
            nextSplit++
        }
    }

    /** Separa a los caballos para que nunca se monten uno sobre otro. */
    private fun separate() {
        for (i in runners.indices) for (j in i + 1 until runners.size) {
            val p = runners[i]
            val q = runners[j]
            if (abs(p.z - q.z) > 130f) continue
            val dx = q.x - p.x
            val gap = 0.36f - abs(dx)
            if (gap <= 0f) continue
            val dir = if (dx >= 0f) 1f else -1f
            p.x = (p.x - dir * gap / 2).coerceIn(-0.9f, 0.9f)
            q.x = (q.x + dir * gap / 2).coerceIn(-0.9f, 0.9f)
        }
    }

    private fun crash(msg: String) {
        lives--
        chaseFlash = 2f
        if (lives == 2) voice.say("¡Cuidado, viene el Papá gui!")
        if (lives == 1) voice.say("¡El Papá gui está muy cerca!")
        invulnT = 1.6f
        shakeT = 0.5f
        player.stumbleT = 0.8f
        sfx.play(sfx.wrong, 0.9f)
        showMessage(msg)
    }

    private fun showMessage(m: String) {
        message = m
        messageT = 1.6f
    }

    private fun isFree(r: Runner, x: Float): Boolean = runners.none { o ->
        o !== r && abs(o.x - x) < 0.34f && abs(o.z - r.z) < 200f
    }

    private fun currentOrder(): List<Int> {
        val fin = runners.filter { it.finished }.sortedBy { it.finishTime }
        val rest = runners.filter { !it.finished }.sortedByDescending { it.z }
        return (fin + rest).map { it.idx }
    }

    private fun positionOf(idx: Int) = currentOrder().indexOf(idx) + 1

    private fun startCeremony() {
        if (order.isEmpty()) order = currentOrder()
        stopGallop()
        state = State.CEREMONY
        stateTime = 0f
        particles.clear()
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

    private fun updateCeremony(@Suppress("UNUSED_PARAMETER") dt: Float) {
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
        sendResult()
    }

    private fun sendResult() {
        if (resultSent) return
        resultSent = true
        val o = if (order.isEmpty()) currentOrder() else order
        val g = if (mode == GameMode.TIME_TRIAL) samples.joinToString(",") { String.format(Locale.US, "%.0f", it) } else ""
        listener.onRaceDone(RaceResult(mode, o, player.finishTime, (player.z * METERS_PER_UNIT).toInt(), shoes, newRecord, g))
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

    private fun inCircle(r: RectF, x: Float, y: Float, extra: Float = 1.2f): Boolean {
        val cx = r.centerX(); val cy = r.centerY(); val rad = r.width() / 2 * extra
        return (x - cx) * (x - cx) + (y - cy) * (y - cy) < rad * rad
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val act = e.actionMasked
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            val i = e.actionIndex
            val x = e.getX(i)
            val y = e.getY(i)
            when (state) {
                State.GATE, State.COUNTDOWN, State.RACE, State.SIDE -> {
                    if (pauseRect.contains(x, y) && state != State.SIDE) {
                        listener.onPauseRequested(); return true
                    }
                    val active = state == State.RACE || state == State.SIDE || gateOpen()
                    if (!active) return true
                    if (runnerMode) {
                        when {
                            inCircle(leftRect, x, y) -> moveLane(-1)
                            inCircle(rightRect, x, y) -> moveLane(1)
                            inCircle(jumpRect, x, y) -> jump()
                            else -> { swipeX = x; swipeY = y; swipeId = e.getPointerId(i) }
                        }
                    } else if (inCircle(whipRect, x, y, 1.3f)) {
                        useWhip()
                    } else if (mode == GameMode.OBSTACLES && inCircle(jumpRect, x, y, 1.3f)) {
                        jump()
                    } else if (x > width * 0.45f || state == State.SIDE) {
                        tap()
                    }
                }
                State.CEREMONY -> if (stateTime > 3.5f) finishCeremony()
                State.STORY -> if (stateTime > 1.5f) { state = State.COUNTDOWN; stateTime = 0f }
                State.CAUGHT -> if (stateTime > 2.5f) { state = State.DONE; sendResult() }
                else -> {}
            }
        } else if ((act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP) && runnerMode && swipeId >= 0) {
            val i = e.actionIndex
            if (e.getPointerId(i) == swipeId) {
                val dx = e.getX(i) - swipeX
                val dy = e.getY(i) - swipeY
                val min = width * 0.05f
                if (abs(dx) > abs(dy) && abs(dx) > min) moveLane(if (dx > 0) 1 else -1)
                else if (-dy > min) jump()
                swipeId = -1
            }
        }
        return true
    }

    private fun tap() {
        val p = player
        tapMeter.tap()
        if (p.whips < MAX_WHIPS && p.charge < 1f) {
            p.charge = min(1f, p.charge + CHARGE_PER_TAP)
            if (p.charge >= 1f) sfx.play(sfx.pop, 0.9f, rate = 1.5f)
        }
        buttonPulse = 1f
    }

    private fun useWhip() {
        val p = player
        if (p.charge < 1f || p.boostT > 0f || p.whips >= MAX_WHIPS) return
        p.charge = 0f
        p.whips++
        p.boostT = BOOST_TIME
        p.v = min(VBOOST, p.v + 70f)
        sfx.play(sfx.go, 0.7f, rate = 1.3f)
        showMessage("¡FUSTA! ¡Vamos ${horses[playerIdx].name}!")
    }

    private fun jump() {
        val p = player
        if (p.jumpT < 0f && p.stumbleT <= 0f) {
            p.jumpT = 0f
            sfx.play(sfx.pop, 0.7f, rate = 0.8f)
        }
    }

    private fun moveLane(d: Int) {
        val n = (lane + d).coerceIn(0, 2)
        if (n != lane) {
            lane = n
            sfx.play(sfx.pop, 0.4f, rate = 1.6f)
        }
    }

    private fun drawGate(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = stateTime
        val zoom = 1.12f - 0.12f * min(1f, t / 2f)
        c.save()
        c.scale(zoom, zoom, w / 2, h * 0.55f)
        drawBackdrop(c, h * 0.52f)

        val n = max(horses.size, 6)
        val off = (n - horses.size) / 2
        fun horseAt(slot: Int): Int {
            val k = slot - off
            return if (k in horses.indices) horses.size - 1 - k else -1
        }
        val gx0 = w * 0.08f
        val gw = w * 0.84f
        val stall = gw / n
        val top = h * 0.28f
        val beamH = h * 0.1f
        val bottom = h * 0.9f
        val doorTop = h * 0.6f
        val open = if (t < GATE_OPEN) 0f else min(1f, (t - GATE_OPEN) / 0.35f)
        val surge = if (t < GATE_OPEN) 0f else min(1f, (t - GATE_OPEN) / 0.9f)

        // estructura trasera
        hp.reset(); hp.color = Color.rgb(120, 150, 180)
        c.drawRect(gx0 - w * 0.02f, top, gx0 + gw + w * 0.02f, top + beamH * 0.25f, hp)

        // caballos dentro de las gateras (de derecha a izquierda: 1 a la derecha como en la TV)
        for (slot in 0 until n) {
            val i = horseAt(slot)
            if (i < 0) continue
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
            val i = horseAt(slot)
            if (i < 0) continue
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
        if (label != null && !(countShown == 4 && t > GATE_OPEN + 0.8f)) {
            tp.textSize = if (countShown == 4) h * 0.13f else h * 0.22f
            tp.color = Color.argb(160, 0, 0, 0)
            c.drawText(label, w / 2 + h * 0.008f, h * 0.5f + h * 0.008f, tp)
            tp.color = Ui.YELLOW
            c.drawText(label, w / 2, h * 0.5f, tp)
        }
        if (countShown == 4) drawButton(c)
        // destello blanco hacia la carrera
        if (t > GATE_OPEN + 0.5f) {
            hp.color = Color.argb((min(1f, (t - GATE_OPEN - 0.5f) / 0.4f) * 255).toInt(), 255, 255, 255)
            c.drawRect(0f, 0f, w, h, hp)
        }
        drawPause(c)
    }


    // ---------------- Escena: carrera ----------------

    private fun drawBackdrop(c: Canvas, groundTop: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        src.set(a.lw, 0, a.lw * 2, (a.horizon + 2).toInt())
        dstF.set(0f, 0f, w, groundTop)
        c.drawBitmap(a.bg, src, dstF, bmpPaint)
        hp.reset(); hp.color = dirt1
        c.drawRect(0f, groundTop, w, h, hp)
    }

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
            py1[n] = a.horizon + s1 * camH * lh / 2
            py2[n] = a.horizon + s2 * camH * lh / 2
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
            if (runnerMode) {
                lp.color = Color.argb(60, 255, 255, 255)
                trap(c, x1, y1, w1, x2, y2, w2, -0.33f, -0.29f, lp.color)
                trap(c, x1, y1, w1, x2, y2, w2, 0.29f, 0.33f, lp.color)
            }
            if (!runnerMode && i == finishSeg) {
                val cols = 12
                for (k in 0 until cols) {
                    val l = -1.12f + k * 2.24f / cols
                    trap(c, x1, y1, w1, x2, y2, w2, l, l + 2.24f / cols, if (k % 2 == 0) Color.WHITE else Color.BLACK)
                }
            }
            val h1 = w1 * 0.08f
            val h2 = w2 * 0.08f
            ls.strokeWidth = max(1f, w1 * 0.022f)
            ls.color = Color.WHITE
            c.drawLine(x1 - 1.16f * w1, y1 - h1, x2 - 1.16f * w2, y2 - h2, ls)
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

    private fun drawSprite(c: Canvas, bmp: Bitmap, sx: Float, sy: Float, dw: Float, alpha: Int = 255) {
        if (dw < 1.5f) return
        val dh = dw * bmp.height / bmp.width
        dstF.set(sx - dw / 2, sy - dh, sx + dw / 2, sy)
        if (dstF.right < 0 || dstF.left > width || dstF.bottom < 0) return
        bmpPaint.alpha = alpha
        c.drawBitmap(bmp, null, dstF, bmpPaint)
        bmpPaint.alpha = 255
    }

    /** Elemento móvil que se dibuja en orden de profundidad. */
    private class Dyn(val z: Float, val kind: Int, val ref: Any)

    private fun drawRace(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.save()
        if (shakeT > 0f) c.translate((rnd.nextFloat() - 0.5f) * h * 0.03f, (rnd.nextFloat() - 0.5f) * h * 0.02f)
        renderRoad()
        dstRect.set(0, 0, width, height)
        c.drawBitmap(low, null, dstRect, bmpPaint)
        val k = w / a.lw

        val baseIdx = (camZ / SEG).toInt()
        val anim = ((stateTime * 3).toInt()) % 2
        val dyn = ArrayList<Dyn>(runners.size + objs.size + hurdles.size)
        for (r in runners) dyn += Dyn(r.z, 0, r)
        for (hz in hurdles) if (hz > camZ + 40f && hz < camZ + DRAW * SEG) dyn += Dyn(hz, 1, hz)
        for (o in objs) if (!o.taken && o.z > camZ + 40f) dyn += Dyn(o.z, 2, o)
        if (mode == GameMode.TIME_TRIAL && ghost.isNotEmpty() && (state == State.RACE || state == State.DONE)) {
            val gz = ghostZ(raceTime)
            if (gz > camZ + 40f) dyn += Dyn(gz, 3, gz)
        }
        dyn.sortByDescending { it.z }
        var di = 0
        for (n in DRAW - 1 downTo 1) {
            val i = baseIdx + n
            val segStart = i * SEG
            while (di < dyn.size && dyn[di].z >= segStart) {
                val d = dyn[di++]
                val dn = (d.z / SEG).toInt() - baseIdx
                if (dn !in 1 until DRAW || !vis[dn]) continue
                if (d.z - camZ < 40f) continue
                val f = (d.z - (baseIdx + dn) * SEG) / SEG
                val sx = px1[dn] + (px2[dn] - px1[dn]) * f
                val sy = py1[dn] + (py2[dn] - py1[dn]) * f
                val sw = pw1[dn] + (pw2[dn] - pw1[dn]) * f
                val scale = DEPTH / (d.z - camZ)
                when (d.kind) {
                    0 -> {
                        val r = d.ref as Runner
                        val frame = (r.phase.toInt() and 3)
                        val whip = r.boostT > 0f
                        val bmp = if (r.idx == playerIdx) (if (whip) a.playerWhip else a.playerRear)[frame]
                        else (if (whip) a.rearWhip else a.rear)[r.idx][frame]
                        val lift = r.jumpH * scale * a.lh / 2
                        val bob = sin(r.phase * 1.57f) * sw * 0.01f
                        val alpha = if (r.idx == playerIdx && invulnT > 0f && ((stateTime * 10).toInt() % 2 == 0)) 110 else 255
                        if (r.jumpH > 0f) {
                            hp.color = Color.argb(60, 0, 0, 0)
                            val sh = horseW / ROAD_W * sw * k
                            c.drawOval(RectF((sx + r.x * sw) * k - sh * 0.4f, sy * k - sh * 0.06f, (sx + r.x * sw) * k + sh * 0.4f, sy * k + sh * 0.04f), hp)
                        }
                        drawSprite(c, bmp, (sx + r.x * sw) * k, (sy + bob - lift) * k, horseW / ROAD_W * sw * k, alpha)
                    }
                    1 -> a.hurdle?.let { drawSprite(c, it, sx * k, sy * k, 2.3f * sw * k) }
                    3 -> {
                        val gz = d.ref as Float
                        val frame = ((gz * 0.045f).toInt() and 3)
                        drawSprite(c, a.rear[0][frame], (sx + 0.35f * sw) * k, sy * k, horseW / ROAD_W * sw * k, 110)
                    }
                    2 -> {
                        val o = d.ref as Obj
                        val ox = (sx + LANES[o.lane] * sw) * k
                        when (o.type) {
                            BALE -> a.bale?.let { drawSprite(c, it, ox, sy * k, 0.4f * sw * k) }
                            BARRIER -> a.barrier?.let { drawSprite(c, it, ox, sy * k, 0.42f * sw * k) }
                            else -> a.horseshoe?.let {
                                val up = (90f + sin(stateTime * 6f + o.z) * 20f) * scale * a.lh / 2
                                drawSprite(c, it, ox, (sy - up) * k, 0.14f * sw * k)
                            }
                        }
                    }
                }
            }
            if (vis[n]) {
                for (s in segAt(i).sprites) {
                    val bmp = s.bmps[if (s.bmps.size > 1) anim else 0]
                    drawSprite(c, bmp, (px1[n] + s.offset * pw1[n]) * k, py1[n] * k, s.worldW / ROAD_W * pw1[n] * k)
                }
            }
        }
        for (p in particles) {
            hp.color = p.color
            c.drawCircle(p.x, p.y, p.size, hp)
        }
        if (player.boostT > 0f) {
            hp.color = Color.argb(110, 255, 255, 255)
            for (s in 0 until 14) {
                val ang = (s * 0.45f + stateTime * 7f) % 6.28f
                val r1 = h * (0.45f + ((stateTime * 3 + s * 0.17f) % 1f) * 0.4f)
                c.drawRect(w / 2 + kotlin.math.cos(ang) * r1, h * 0.45f + sin(ang) * r1 * 0.6f,
                    w / 2 + kotlin.math.cos(ang) * r1 + h * 0.006f, h * 0.45f + sin(ang) * r1 * 0.6f + h * 0.05f, hp)
            }
        }
        if (runnerMode) drawChaser(c)
        c.restore()
        drawHud(c)
        if (messageT > 0f && message != null) {
            tp.textSize = h * 0.06f
            tp.color = Color.argb(160, 0, 0, 0)
            c.drawText(message!!, w / 2 + 3, h * 0.3f + 3, tp)
            tp.color = Color.WHITE
            c.drawText(message!!, w / 2, h * 0.3f, tp)
        }
        if (state == State.COUNTDOWN) {
            val label = when (countShown) { 1 -> "3"; 2 -> "2"; 3 -> "1"; else -> null }
            if (label != null) {
                tp.textSize = h * 0.22f
                tp.color = Color.argb(160, 0, 0, 0)
                c.drawText(label, w / 2 + 5, h * 0.5f + 5, tp)
                tp.color = Ui.YELLOW
                c.drawText(label, w / 2, h * 0.5f, tp)
            }
        }
        if (state == State.RACE && stateTime < 0.9f && countShown == 4 && !useGate) {
            tp.textSize = h * 0.15f
            tp.color = Ui.YELLOW
            c.drawText(if (runnerMode) "¡A GALOPAR!" else "¡YA!", w / 2, h * 0.5f, tp)
        }
        if (state == State.DONE && !classicLike) {
            hp.color = Color.argb(120, 0, 0, 0)
            c.drawRect(0f, 0f, w, h, hp)
            tp.textSize = h * 0.12f
            tp.color = Ui.YELLOW
            c.drawText(if (runnerMode) "¡FIN!" else "¡META!", w / 2, h * 0.45f, tp)
            if (newRecord) {
                tp.textSize = h * 0.07f
                tp.color = Color.WHITE
                c.drawText("🏆 ¡Nuevo récord!", w / 2, h * 0.58f, tp)
            }
        }
        if (state == State.RACE && stateTime < 0.4f && useGate) {
            hp.color = Color.argb(((1f - stateTime / 0.4f) * 255).toInt(), 255, 255, 255)
            c.drawRect(0f, 0f, w, h, hp)
        }
    }

    private fun hudBox(c: Canvas, l: Float, t: Float, r: Float, b: Float) {
        hp.color = Color.argb(215, 20, 24, 60)
        c.drawRoundRect(RectF(l, t, r, b), height * 0.02f, height * 0.02f, hp)
    }

    private fun drawHud(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val bx = w * 0.02f
        val by = h * 0.03f
        val bh = h * 0.16f
        tp.textAlign = Paint.Align.LEFT
        when (mode) {
            GameMode.CLASSIC, GameMode.OBSTACLES -> {
                val pos = positionOf(playerIdx)
                hudBox(c, bx, by, bx + w * 0.2f, by + bh)
                val sq = bh * 0.16f
                for (r in 0 until 3) for (q in 0 until 3) {
                    hp.color = if ((r + q) % 2 == 0) Color.WHITE else Color.rgb(220, 38, 38)
                    c.drawRect(bx + bh * 0.12f + q * sq, by + bh * 0.14f + r * sq, bx + bh * 0.12f + (q + 1) * sq, by + bh * 0.14f + (r + 1) * sq, hp)
                }
                tp.color = Color.WHITE
                tp.textSize = bh * 0.48f
                c.drawText("${pos}º", bx + bh * 0.75f, by + bh * 0.56f, tp)
                tp.textSize = bh * 0.2f
                tp.color = Color.rgb(200, 205, 230)
                c.drawText("de ${horses.size}", bx + bh * 0.75f + bh * 0.62f, by + bh * 0.56f, tp)
                drawLeft(c, bx + bh * 0.12f, by + bh * 0.88f, bh)
            }
            GameMode.TIME_TRIAL -> {
                hudBox(c, bx, by, bx + w * 0.24f, by + bh)
                tp.color = Color.WHITE
                tp.textSize = bh * 0.42f
                c.drawText("⏱ " + String.format(Locale.US, "%.1f s", raceTime), bx + bh * 0.12f, by + bh * 0.5f, tp)
                tp.textSize = bh * 0.2f
                tp.color = Color.rgb(200, 205, 230)
                c.drawText(if (bestTime > 0f) "Récord: " + String.format(Locale.US, "%.1f s", bestTime) else "Sin récord aún", bx + bh * 0.12f, by + bh * 0.7f, tp)
                drawLeft(c, bx + bh * 0.12f, by + bh * 0.92f, bh)
            }
            GameMode.RUNNER -> {
                hudBox(c, bx, by, bx + w * 0.26f, by + bh)
                tp.color = Color.WHITE
                tp.textSize = bh * 0.4f
                c.drawText("${(player.z * METERS_PER_UNIT).toInt()} m", bx + bh * 0.12f, by + bh * 0.48f, tp)
                tp.textSize = bh * 0.24f
                tp.color = Ui.YELLOW
                a.horseshoe?.let {
                    val s = bh * 0.3f
                    dstF.set(bx + bh * 0.12f, by + bh * 0.58f, bx + bh * 0.12f + s, by + bh * 0.58f + s)
                    c.drawBitmap(it, null, dstF, bmpPaint)
                }
                c.drawText("$shoes herraduras", bx + bh * 0.5f, by + bh * 0.82f, tp)
                tp.textAlign = Paint.Align.CENTER
                tp.textSize = h * 0.07f
                for (k in 0 until 3) {
                    tp.color = if (k < lives) Color.rgb(239, 68, 68) else Color.argb(120, 255, 255, 255)
                    c.drawText("♥", w / 2 + (k - 1) * h * 0.08f, h * 0.1f, tp)
                }
                tp.textSize = h * 0.035f
                tp.color = Color.WHITE
                c.drawText("Récord: $bestRun m", w / 2, h * 0.15f, tp)
            }
            GameMode.DUEL -> {}
        }
        tp.textAlign = Paint.Align.CENTER

        if (!runnerMode) {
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
        }
        if (state == State.RACE) {
            if (runnerMode) {
                roundButton(c, leftRect, Color.rgb(59, 130, 246), "◀", 0.5f)
                roundButton(c, jumpRect, Color.rgb(250, 204, 21), "▲ SALTA", 0.24f, Ui.TEXT_DARK)
                roundButton(c, rightRect, Color.rgb(59, 130, 246), "▶", 0.5f)
            } else {
                drawButton(c)
                drawWhip(c)
                if (mode == GameMode.OBSTACLES) roundButton(c, jumpRect, Color.rgb(59, 130, 246), "¡SALTA!", 0.3f)
            }
        }
        if (state != State.DONE) drawPause(c)
    }

    private fun drawLeft(c: Canvas, x: Float, y: Float, bh: Float) {
        val left = max(0f, (finishZ - player.z) * METERS_PER_UNIT)
        tp.color = Ui.YELLOW
        tp.textSize = bh * 0.22f
        c.drawText(if (left > 0) "Faltan ${(left / 10).toInt() * 10} m" else "¡Llegaste!", x, y, tp)
    }

    private fun roundButton(c: Canvas, r: RectF, color: Int, label: String, textK: Float, textColor: Int = Color.WHITE) {
        val h = height.toFloat()
        val rad = r.width() / 2
        hp.color = Color.argb(90, 0, 0, 0)
        c.drawCircle(r.centerX() + h * 0.006f, r.centerY() + h * 0.008f, rad, hp)
        hp.color = color
        c.drawCircle(r.centerX(), r.centerY(), rad, hp)
        hp.color = Color.argb(60, 255, 255, 255)
        c.drawCircle(r.centerX(), r.centerY() - rad * 0.15f, rad * 0.8f, hp)
        tp.color = textColor
        tp.textSize = rad * textK * 2
        c.drawText(label, r.centerX(), r.centerY() + tp.textSize * 0.35f, tp)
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
        val speed = (player.v / VBOOST).coerceIn(0f, 1f)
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

    private fun drawWhip(c: Canvas) {
        val p = player
        val cx = whipRect.centerX()
        val cy = whipRect.centerY()
        val r = whipRect.width() / 2
        val ready = p.charge >= 1f && p.boostT <= 0f && p.whips < MAX_WHIPS
        val glow = if (ready) (0.5f + 0.5f * sin(stateTime * 8f)) else 0f
        if (ready) {
            hp.color = Color.argb((120 * glow).toInt(), 255, 220, 80)
            c.drawCircle(cx, cy, r * 1.35f, hp)
        }
        hp.color = if (ready) Color.rgb(249, 115, 22) else if (p.boostT > 0f) Color.rgb(239, 68, 68) else Color.rgb(90, 90, 110)
        c.drawCircle(cx, cy, r, hp)
        ls.isAntiAlias = true
        ls.strokeWidth = r * 0.16f
        ls.color = Color.argb(90, 0, 0, 0)
        c.drawCircle(cx, cy, r * 1.1f, ls)
        ls.color = Ui.YELLOW
        val f = if (p.boostT > 0f) p.boostT / BOOST_TIME else p.charge
        c.drawArc(RectF(cx - r * 1.1f, cy - r * 1.1f, cx + r * 1.1f, cy + r * 1.1f), -90f, 360f * f, false, ls)
        ls.isAntiAlias = false
        tp.color = Color.WHITE
        tp.textSize = r * 0.34f
        c.drawText("FUSTA", cx, cy + r * 0.02f, tp)
        tp.textSize = r * 0.26f
        val left = MAX_WHIPS - p.whips
        c.drawText(if (left > 0) "quedan $left" else "sin fusta", cx, cy + r * 0.42f, tp)
    }

    private fun drawPause(c: Canvas) {
        hp.color = Color.argb(120, 0, 0, 0)
        c.drawCircle(pauseRect.centerX(), pauseRect.centerY(), pauseRect.width() / 2, hp)
        hp.color = Color.WHITE
        val s = pauseRect.width() * 0.12f
        c.drawRect(pauseRect.centerX() - s * 2, pauseRect.centerY() - s * 2.2f, pauseRect.centerX() - s * 0.6f, pauseRect.centerY() + s * 2.2f, hp)
        c.drawRect(pauseRect.centerX() + s * 0.6f, pauseRect.centerY() - s * 2.2f, pauseRect.centerX() + s * 2f, pauseRect.centerY() + s * 2.2f, hp)
    }

    // ---------------- Galope sin fin: historia ----------------

    private val STORY_TITLE = "El Papá gui quiere atrapar al vicho"

    private fun updateStory() {
        if (!storyVoice && stateTime > 0.4f) {
            storyVoice = true
            voice.say(STORY_TITLE)
        }
        if (stateTime > 7.2f) {
            state = State.COUNTDOWN
            stateTime = 0f
        }
    }

    /** Escenario de costado para las escenas de la historia. */
    private fun drawStoryStage(c: Canvas, w: Float, h: Float, scroll: Float) {
        src.set(a.lw, 0, a.lw * 2, (a.horizon + 2).toInt())
        dstF.set(0f, 0f, w, h * 0.5f)
        c.drawBitmap(a.bg, src, dstF, bmpPaint)
        hp.reset(); hp.isAntiAlias = true
        hp.color = grass1
        c.drawRect(0f, h * 0.5f, w, h * 0.62f, hp)
        hp.color = Color.WHITE
        c.drawRect(0f, h * 0.6f, w, h * 0.615f, hp)
        var x = -(scroll % (w * 0.1f))
        while (x < w) { c.drawRect(x, h * 0.6f, x + w * 0.008f, h * 0.66f, hp); x += w * 0.1f }
        hp.color = dirt1
        c.drawRect(0f, h * 0.66f, w, h, hp)
    }

    private fun drawTitle(c: Canvas, w: Float, h: Float, text: String) {
        hp.color = Color.argb(215, 20, 24, 60)
        c.drawRoundRect(RectF(w * 0.08f, h * 0.04f, w * 0.92f, h * 0.17f), h * 0.03f, h * 0.03f, hp)
        tp.color = Ui.YELLOW
        tp.textSize = h * 0.065f
        c.drawText(text, w / 2, h * 0.125f, tp)
    }

    private fun bubble(c: Canvas, x: Float, y: Float, text: String) {
        val h = height.toFloat()
        tp.textSize = h * 0.045f
        val tw = tp.measureText(text) + h * 0.05f
        hp.color = Color.WHITE
        c.drawRoundRect(RectF(x - tw / 2, y - h * 0.08f, x + tw / 2, y), h * 0.03f, h * 0.03f, hp)
        tp.color = Color.BLACK
        c.drawText(text, x, y - h * 0.025f, tp)
    }

    private fun drawStory(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = stateTime
        val ground = h * 0.9f
        drawStoryStage(c, w, h, t * w * 0.05f)
        val kidH = h * 0.26f
        val dadH = h * 0.42f
        val horseX = w * 0.68f
        val hw = a.sideW * (h / a.screenH) * 1.25f
        // el Vicho corre hacia el caballo y se sube
        val kidRunEnd = 3.0f
        val kidX = if (t < kidRunEnd) w * 0.12f + (horseX - w * 0.14f - w * 0.12f) * (t / kidRunEnd) else horseX - w * 0.14f
        val ride = t >= 3.4f
        val gallopT = max(0f, t - 3.6f)
        val hx = horseX + gallopT * gallopT * w * 0.12f
        val stand = a.storyStand
        val frames = a.storyGallop
        if (frames.isNotEmpty() && stand != null) {
            val bmp = if (gallopT > 0f) frames[((t * 9).toInt()) and 3] else stand
            val bh = hw * bmp.height / bmp.width
            if (ride) {
                // el Vicho montado (se dibuja antes para que el cuerpo del caballo tape sus piernas)
                val bob = if (gallopT > 0f) sin(t * 18f) * h * 0.008f else 0f
                val kh = kidH * 0.85f
                People.side(c, true, hx - hw * 0.02f, ground - bh * 0.6f + kh * 0.46f + bob, kh, 0f, false, armsUp = gallopT > 0.6f)
            }
            dstF.set(hx - hw * 0.5f, ground - bh, hx + hw * 0.5f, ground)
            c.drawBitmap(bmp, null, dstF, bmpPaint)
        }
        if (!ride) {
            if (t < 3.0f) People.side(c, true, kidX, ground, kidH, t * 14f, true)
            else {
                // salto al caballo
                val j = (t - 3.0f) / 0.4f
                val jy = ground - sin(j * PI.toFloat()) * h * 0.25f - j * h * 0.18f
                People.side(c, true, kidX + j * w * 0.1f, jy, kidH, 0f, false, armsUp = true)
            }
        }
        // el Papá gui lo persigue
        val dadRunEnd = 4.2f
        val dadX = if (t < dadRunEnd) w * -0.08f + (w * 0.42f) * (t / dadRunEnd) else w * 0.34f
        val dadRun = t < dadRunEnd
        People.side(c, false, dadX, ground, dadH, t * 12f, dadRun, reach = dadRun, armsUp = !dadRun)
        if (t in 0.8f..3.0f) bubble(c, dadX + w * 0.05f, ground - dadH - h * 0.02f, "¡Vicho, ven acá!")
        if (t > 4.4f) bubble(c, dadX + w * 0.05f, ground - dadH - h * 0.02f, "¡Ya te voy a atrapar!")
        if (t in 1.6f..3.2f) bubble(c, kidX + w * 0.04f, ground - kidH - h * 0.02f, "¡No me atrapas!")
        drawTitle(c, w, h, STORY_TITLE)
        if (t > 6.6f) {
            hp.color = Color.argb((min(1f, (t - 6.6f) / 0.6f) * 255).toInt(), 0, 0, 0)
            c.drawRect(0f, 0f, w, h, hp)
        }
    }

    /** El Papá gui corriendo detrás del caballo: se acerca a medida que se pierden vidas. */
    private fun drawChaser(c: Canvas) {
        if (lives >= 3 && chaseFlash <= 0f) return
        val w = width.toFloat()
        val h = height.toFloat()
        val base = when {
            lives <= 1 -> 0.62f
            lives == 2 -> 0.42f
            else -> 0.25f
        }
        val size = h * (base + chaseFlash * 0.08f)
        val bottom = h * 1.18f
        val phase = stateTime * 14f
        People.rearDad(c, w * 0.32f, bottom + sin(phase * 2f) * h * 0.01f, size, phase)
        if (chaseFlash > 0.6f) bubble(c, w * 0.32f, bottom - size * 1.02f, "¡Vicho!")
    }

    private fun drawCaught(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = stateTime
        val ground = h * 0.9f
        drawStoryStage(c, w, h, 0f)
        if (!caughtVoice) {
            caughtVoice = true
            voice.say("¡El Papá gui atrapó al vicho!")
            sfx.play(sfx.wrong, 0.8f)
        }
        val kidH = h * 0.26f
        val dadH = h * 0.42f
        val horseX = w * 0.62f
        val hw = a.sideW * (h / a.screenH) * 1.25f
        a.storyStand?.let {
            val bh = hw * it.height / it.width
            if (t <= 1.2f) {
                val kh = kidH * 0.85f
                People.side(c, true, horseX - hw * 0.02f, ground - bh * 0.6f + kh * 0.46f, kh, 0f, false)
            }
            dstF.set(horseX - hw * 0.5f, ground - bh, horseX + hw * 0.5f, ground)
            c.drawBitmap(it, null, dstF, bmpPaint)
        }
        val dadX = min(w * 0.38f, w * 0.05f + t * w * 0.35f)
        val arrived = t > 1.0f
        People.side(c, false, dadX, ground, dadH, t * 12f, !arrived, reach = !arrived)
        if (t > 1.2f) {
            // el Papá gui levanta al Vicho
            val lift = min(1f, (t - 1.2f) / 0.8f)
            val kx = horseX - hw * 0.03f + (dadX + w * 0.07f - (horseX - hw * 0.03f)) * lift
            val ky = ground - h * 0.25f - sin(lift * PI.toFloat()) * h * 0.08f - lift * h * 0.12f
            People.side(c, true, kx, ky, kidH, 0f, false, armsUp = true)
        }
        if (t > 2.0f) bubble(c, dadX, ground - dadH - h * 0.03f, "¡Te atrapé, Vicho!")
        drawTitle(c, w, h, "¡El Papá gui atrapó al vicho!")
        val meters = (player.z * METERS_PER_UNIT).toInt()
        tp.color = Color.WHITE
        tp.textSize = h * 0.05f
        c.drawText("Corriste $meters m  ·  $shoes herraduras", w / 2, h * 0.24f, tp)
        if (newRecord) {
            tp.color = Ui.YELLOW
            c.drawText("🏆 ¡Nuevo récord!", w / 2, h * 0.31f, tp)
        }
    }

    // ---------------- Escena: llegada de costado ----------------

    private fun drawSide(c: Canvas) {
        val sr = side ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        val photo = state == State.PHOTO
        val shown = if (photo) order else currentOrder()
        val items = runners.map { r ->
            val pos = shown.indexOf(r.idx) + 1
            val label = when {
                photo && r.idx == playerIdx -> "${pos}º TÚ"
                photo && pos <= 3 -> "${pos}º"
                r.idx == playerIdx -> "TÚ"
                else -> null
            }
            SideRenderer.Item(r.idx, r.z, ((0.9f - r.x) / 1.8f).coerceIn(0f, 1f), r.phase.toInt(), r.boostT > 0f,
                label, if (r.idx == playerIdx) Color.rgb(234, 88, 12) else Color.argb(200, 20, 24, 60))
        }
        sr.draw(c, w, h, items, sideCam, finishZ, 900f)
        if (photo) {
            val flash = max(0f, 1f - stateTime / 0.35f)
            if (flash > 0f) {
                hp.color = Color.argb((flash * 255).toInt(), 255, 255, 255)
                c.drawRect(0f, 0f, w, h, hp)
            }
            hp.color = Color.argb(200, 20, 24, 60)
            c.drawRoundRect(RectF(w * 0.3f, h * 0.03f, w * 0.7f, h * 0.14f), h * 0.02f, h * 0.02f, hp)
            tp.color = Ui.YELLOW
            tp.textSize = h * 0.07f
            c.drawText("📸 FOTO FINISH", w / 2, h * 0.11f, tp)
        } else {
            tp.color = Color.WHITE
            tp.textSize = h * 0.05f
            c.drawText("¡Toca para alentar a tu caballo!", w / 2, h * 0.08f, tp)
        }
    }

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
    private fun unusedShader() = LinearGradient(0f, 0f, 0f, 1f, 0, 0, Shader.TileMode.CLAMP)
}
