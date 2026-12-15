package cl.aramiskk.juegos

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Busca versiones nuevas en las publicaciones (releases) de GitHub,
 * descarga el APK y abre el instalador de Android.
 */
object Updater {
    private const val API = "https://api.github.com/repos/aramiskk/reproductor-ni-os/releases/latest"
    private const val ASSET = "JuegosFamilia.apk"
    private var checking = false

    class Release(val code: Int, val name: String, val url: String, val size: Long)

    @Suppress("DEPRECATION")
    fun currentCode(c: Context): Int = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionCode
    } catch (e: Exception) {
        0
    }

    fun currentName(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "-"
    } catch (e: Exception) {
        "-"
    }

    private fun fetch(): Release? {
        val conn = URL(API).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "JuegosFamilia")
        try {
            if (conn.responseCode != 200) return null
            val j = JSONObject(conn.inputStream.bufferedReader().readText())
            val tag = j.optString("tag_name")
            val code = tag.substringAfterLast('.').toIntOrNull() ?: return null
            val assets = j.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name") == ASSET) {
                    return Release(code, tag.removePrefix("v"), a.optString("browser_download_url"), a.optLong("size"))
                }
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    /** Revisa si hay versión nueva. manual = true muestra un aviso aunque no haya. */
    fun check(a: Activity, manual: Boolean = false) {
        if (checking) return
        checking = true
        Thread {
            val r = try { fetch() } catch (t: Throwable) { null }
            checking = false
            a.runOnUiThread {
                if (a.isFinishing) return@runOnUiThread
                when {
                    r != null && r.code > currentCode(a) -> offer(a, r)
                    manual && r == null -> Toast.makeText(a, "No se pudo revisar. ¿Hay internet?", Toast.LENGTH_LONG).show()
                    manual -> Toast.makeText(a, "Ya tienes la última versión", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun offer(a: Activity, r: Release) {
        val mb = if (r.size > 0) String.format(java.util.Locale.US, "%.1f", r.size / 1048576f) else "1"
        AlertDialog.Builder(a)
            .setTitle("Nueva versión disponible")
            .setMessage("Versión ${r.name}.\n\nTus caballos, récords y dibujos se mantienen. La descarga pesa unos $mb MB.")
            .setPositiveButton("Actualizar") { _, _ -> download(a, r) }
            .setNegativeButton("Más tarde", null)
            .show()
    }

    private fun download(a: Activity, r: Release) {
        val text = TextView(a).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            val p = Ui.dp(a, 24)
            setPadding(p, p, p, p)
            text = "Descargando… 0 %"
        }
        val dlg = AlertDialog.Builder(a).setView(text).setCancelable(false).show()
        Thread {
            val file = try {
                val dir = if (Build.VERSION.SDK_INT >= 24) File(a.cacheDir, "updates") else (a.getExternalFilesDir(null) ?: a.cacheDir)
                dir.mkdirs()
                val out = File(dir, "JuegosFamilia.apk")
                var url = URL(r.url)
                var conn = url.openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "JuegosFamilia")
                var hops = 0
                while (conn.responseCode in 300..399 && hops < 5) {
                    url = URL(conn.getHeaderField("Location"))
                    conn.disconnect()
                    conn = url.openConnection() as HttpURLConnection
                    hops++
                }
                val total = if (conn.contentLength > 0) conn.contentLength.toLong() else r.size
                conn.inputStream.use { input ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(32 * 1024)
                        var done = 0L
                        var last = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            o.write(buf, 0, n)
                            done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else 0
                            if (pct != last) {
                                last = pct
                                a.runOnUiThread { text.text = "Descargando… $pct %" }
                            }
                        }
                    }
                }
                conn.disconnect()
                if (Build.VERSION.SDK_INT < 24) out.setReadable(true, false)
                out
            } catch (t: Throwable) {
                null
            }
            a.runOnUiThread {
                dlg.dismiss()
                if (file == null) {
                    Toast.makeText(a, "No se pudo descargar la actualización", Toast.LENGTH_LONG).show()
                } else install(a, file)
            }
        }.start()
    }

    private fun install(a: Activity, f: File) {
        try {
            val uri: Uri = if (Build.VERSION.SDK_INT >= 24) {
                FileProvider.getUriForFile(a, a.packageName + ".files", f)
            } else Uri.fromFile(f)
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            a.startActivity(i)
        } catch (t: Throwable) {
            Toast.makeText(a, "No se pudo abrir el instalador", Toast.LENGTH_LONG).show()
        }
    }
}
