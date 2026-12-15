package cl.aramiskk.juegos

import android.graphics.Bitmap
import android.graphics.Color

enum class GameMode { CLASSIC, TIME_TRIAL, DUEL, OBSTACLES, RUNNER }

/** Imágenes del juego, generadas una vez antes de empezar (fuera del hilo principal). */
class RaceAssets(
    val screenW: Int,
    val screenH: Int,
    horses: List<HorseCfg>,
    playerIdx: Int,
    trackName: String,
    mode: GameMode
) {
    /** Resolución interna de la pista (se amplía a pantalla completa). */
    val lw = 480
    val lh = (480f * screenH / screenW).toInt().coerceAtLeast(200)
    val horizon = lh * (if (mode == GameMode.RUNNER) 0.27f else 0.40f)

    val bg: Bitmap = Scenery.background(lw, lh, horizon.toInt())
    val stand = Scenery.grandstand((screenW * 0.6f).toInt().coerceAtLeast(120))
    val flagChile = arrayOf(Scenery.flagChile((screenW * 0.06f).toInt().coerceAtLeast(24), 0), Scenery.flagChile((screenW * 0.06f).toInt().coerceAtLeast(24), 1))

    private val behind = mode != GameMode.DUEL
    private val ow = (screenW * 0.18f).toInt().coerceAtLeast(60)
    private val pw = (screenW * 0.28f).toInt().coerceAtLeast(90)
    val sideW = (screenW * 0.24f).toInt().coerceAtLeast(90)

    /** De espaldas: [caballo][cuadro], y con fusta. */
    val rear: Array<Array<Bitmap>> = if (behind) Array(horses.size) { i -> Array(4) { f -> HorseArt.rear(horses[i], f, ow) } } else emptyArray()
    val rearWhip: Array<Array<Bitmap>> = if (behind) Array(horses.size) { i -> Array(4) { f -> HorseArt.rear(horses[i], f, ow, 1 + f % 2) } } else emptyArray()
    private val kid = mode == GameMode.RUNNER
    val playerRear: Array<Bitmap> = if (behind) Array(4) { f -> HorseArt.rear(horses[playerIdx], f, pw, 0, kid) } else emptyArray()
    val playerWhip: Array<Bitmap> = if (behind) Array(4) { f -> HorseArt.rear(horses[playerIdx], f, pw, 1 + f % 2) } else emptyArray()

    /** De lado galopando (llegada y duelo). */
    private val needSide = mode == GameMode.CLASSIC || mode == GameMode.OBSTACLES || mode == GameMode.DUEL
    val side: Array<Array<Bitmap>> = if (needSide) Array(horses.size) { i -> Array(4) { f -> HorseArt.side(horses[i], f, sideW, false, gallop = true) } } else emptyArray()
    val sideWhip: Array<Array<Bitmap>> = if (mode == GameMode.DUEL) Array(horses.size) { i -> Array(4) { f -> HorseArt.side(horses[i], f, sideW, false, gallop = true, whip = f % 2 == 0) } } else emptyArray()

    /** De frente en las gateras. */
    val front: Array<Bitmap> = if (mode == GameMode.CLASSIC || mode == GameMode.OBSTACLES || mode == GameMode.TIME_TRIAL) {
        val fw = minOf(screenW * 0.8f / maxOf(horses.size, 6) * 0.8f, screenW * 0.16f).toInt().coerceAtLeast(40)
        Array(horses.size) { i -> HorseArt.front(horses[i], fw) }
    } else emptyArray()

    val tree = Scenery.tree((screenW * 0.12f).toInt().coerceAtLeast(40))
    val flagWhite = Scenery.flagWhite((screenW * 0.06f).toInt().coerceAtLeast(24))
    val flowers = Scenery.flowers((screenW * 0.2f).toInt().coerceAtLeast(60))
    val arch = Scenery.arch((screenW * 0.32f).toInt().coerceAtLeast(80), trackName)
    val poles = arrayOf(
        Scenery.distancePole((screenW * 0.025f).toInt().coerceAtLeast(10), Color.rgb(220, 38, 38)),
        Scenery.distancePole((screenW * 0.025f).toInt().coerceAtLeast(10), Color.rgb(37, 99, 235)),
        Scenery.distancePole((screenW * 0.025f).toInt().coerceAtLeast(10), Color.rgb(22, 163, 74))
    )

    /** Historia del Galope sin fin: caballo sin jinete (de lado). */
    val storyGallop: Array<Bitmap> = if (kid) Array(4) { f -> HorseArt.side(horses[playerIdx], f, sideW, false, gallop = true, rider = false) } else emptyArray()
    val storyStand: Bitmap? = if (kid) HorseArt.side(horses[playerIdx], 0, sideW, false, gallop = false, rider = false) else null

    val hurdle: Bitmap? = if (mode == GameMode.OBSTACLES) Scenery.hurdle((screenW * 0.9f).toInt()) else null
    val bale: Bitmap? = if (mode == GameMode.RUNNER) Scenery.bale((screenW * 0.2f).toInt()) else null
    val barrier: Bitmap? = if (mode == GameMode.RUNNER) Scenery.barrier((screenW * 0.2f).toInt()) else null
    val horseshoe: Bitmap? = if (mode == GameMode.RUNNER) Scenery.horseshoe((screenW * 0.06f).toInt().coerceAtLeast(24)) else null
}
