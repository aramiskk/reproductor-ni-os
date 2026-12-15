package cl.aramiskk.micine

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File

@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_PATHS = "paths"
        const val EXTRA_TITLES = "titles"
        const val EXTRA_INDEX = "index"
        const val EXTRA_SERIES = "series"
        private const val COUNTDOWN_SECONDS = 10
    }

    private lateinit var store: Store
    private lateinit var playerView: PlayerView
    private lateinit var txtTitle: TextView
    private lateinit var nextOverlay: View
    private lateinit var imgNext: ImageView
    private lateinit var txtNextTitle: TextView
    private lateinit var txtCount: TextView

    private var player: ExoPlayer? = null
    private var paths: List<String> = emptyList()
    private var titles: List<String> = emptyList()
    private var index = 0
    private var seriesId: String? = null
    private var countdown = 0
    private var ended = false

    private val handler = Handler(Looper.getMainLooper())
    private val saver = object : Runnable {
        override fun run() {
            saveProgress()
            handler.postDelayed(this, 5000)
        }
    }
    private val tick = object : Runnable {
        override fun run() {
            if (countdown <= 0) {
                playIndex(index + 1)
                return
            }
            txtCount.text = "Empieza en $countdown…"
            countdown--
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        store = Store(this)
        ImageLoader.init(this)

        paths = intent.getStringArrayListExtra(EXTRA_PATHS) ?: arrayListOf()
        titles = intent.getStringArrayListExtra(EXTRA_TITLES) ?: arrayListOf()
        index = savedInstanceState?.getInt(EXTRA_INDEX) ?: intent.getIntExtra(EXTRA_INDEX, 0)
        seriesId = intent.getStringExtra(EXTRA_SERIES)
        if (paths.isEmpty()) {
            finish()
            return
        }

        playerView = findViewById(R.id.playerView)
        txtTitle = findViewById(R.id.txtTitle)
        nextOverlay = findViewById(R.id.nextOverlay)
        imgNext = findViewById(R.id.imgNext)
        txtNextTitle = findViewById(R.id.txtNextTitle)
        txtCount = findViewById(R.id.txtCount)
        imgNext.clipToOutline = true

        findViewById<View>(R.id.btnNextNow).setOnClickListener { playIndex(index + 1) }
        findViewById<View>(R.id.btnBackMenu).setOnClickListener { finish() }

        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        playerView.controllerShowTimeoutMs = 3000
        playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
            txtTitle.visibility = visibility
        })

        val p = ExoPlayer.Builder(this).build()
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) onEnded(true)
            }

            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(
                    this@PlayerActivity,
                    "No se pudo reproducir este video",
                    Toast.LENGTH_LONG
                ).show()
                onEnded(false)
            }
        })
        playerView.player = p
        player = p
        playIndex(index)
    }

    private fun playIndex(i: Int) {
        val p = player ?: return
        if (i !in paths.indices) {
            finish()
            return
        }
        handler.removeCallbacks(tick)
        nextOverlay.visibility = View.GONE
        ended = false
        index = i
        val path = paths[i]
        txtTitle.text = titles.getOrNull(i) ?: File(path).nameWithoutExtension
        seriesId?.let { store.setLastEpisode(it, path) }

        val saved = store.progress(path)
        val start = if (saved != null && !saved.finished && saved.position > 5000) saved.position - 3000 else 0L
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))), start)
        p.prepare()
        p.playWhenReady = true
    }

    private fun onEnded(watched: Boolean) {
        if (ended) return
        ended = true
        val p = player
        if (watched && p != null) store.markFinished(paths[index], p.duration)
        if (index + 1 < paths.size) {
            showNext()
        } else {
            finish()
        }
    }

    private fun showNext() {
        playerView.hideController()
        txtTitle.visibility = View.GONE
        nextOverlay.visibility = View.VISIBLE
        val next = index + 1
        txtNextTitle.text = titles.getOrNull(next) ?: ""
        ImageLoader.load(imgNext, null, File(paths[next]), App.dp(this, 288))
        countdown = COUNTDOWN_SECONDS
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun saveProgress() {
        val p = player ?: return
        if (ended) return
        val dur = p.duration
        val pos = p.currentPosition
        if (dur > 0 && pos > 0 && (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING)) {
            store.saveProgress(paths[index], pos, dur)
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        handler.removeCallbacks(saver)
        handler.postDelayed(saver, 5000)
        if (!ended) {
            player?.play()
        } else if (nextOverlay.visibility == View.VISIBLE) {
            handler.removeCallbacks(tick)
            handler.post(tick)
        }
    }

    override fun onPause() {
        saveProgress()
        player?.pause()
        handler.removeCallbacks(saver)
        if (nextOverlay.visibility == View.VISIBLE) handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(EXTRA_INDEX, index)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN)
    }
}
