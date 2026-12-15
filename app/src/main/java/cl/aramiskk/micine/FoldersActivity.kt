package cl.aramiskk.micine

import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File

/** Elegir y quitar las carpetas donde están los videos. */
class FoldersActivity : AppCompatActivity() {
    private lateinit var store: Store
    private lateinit var txtTitle: TextView
    private lateinit var txtHelp: TextView
    private lateinit var btnUp: Button
    private lateinit var btnCancel: Button
    private lateinit var btnPrimary: Button
    private lateinit var adapter: RowAdapter
    private lateinit var list: RecyclerView

    /** null = mostrando carpetas guardadas; "" = mostrando memorias; otro = navegando. */
    private var browsing: File? = null
    private var browseMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_folders)
        store = Store(this)
        txtTitle = findViewById(R.id.txtTitle)
        txtHelp = findViewById(R.id.txtHelp)
        btnUp = findViewById(R.id.btnUp)
        btnCancel = findViewById(R.id.btnCancel)
        btnPrimary = findViewById(R.id.btnPrimary)
        list = findViewById(R.id.list)
        adapter = RowAdapter(emptyList())
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        findViewById<View>(R.id.btnBack).setOnClickListener { onBackPressed() }
        btnCancel.setOnClickListener { showSaved() }
        btnUp.setOnClickListener { goUp() }
        showSaved()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (browseMode) {
            if (browsing == null) showSaved() else goUp()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun showSaved() {
        browseMode = false
        browsing = null
        txtTitle.text = "Carpetas de videos"
        txtHelp.text = "Mi Cine busca series y películas en estas carpetas.\n" +
                "Serie: una carpeta con sus capítulos (o con carpetas de temporadas). " +
                "Película: un video suelto, una carpeta con un solo video, o dentro de una carpeta \"Películas\". " +
                "Pon una imagen poster.jpg en la carpeta para usarla como portada."
        btnUp.visibility = View.GONE
        btnCancel.visibility = View.GONE
        btnPrimary.visibility = View.VISIBLE
        btnPrimary.text = "+  Agregar carpeta"
        btnPrimary.setOnClickListener { browse(null) }

        val folders = store.folders
        adapter.items = if (folders.isEmpty()) {
            listOf(RowItem("Todavía no hay carpetas", "Toca \"Agregar carpeta\" para elegir una"))
        } else {
            folders.map { path ->
                RowItem(File(path).name.ifEmpty { path }, path, "Quitar", onAction = {
                    store.folders = store.folders - path
                    App.library = null
                    showSaved()
                })
            }
        }
        adapter.notifyDataSetChanged()
    }

    private fun storageRoots(): List<Pair<String, File>> {
        val roots = LinkedHashMap<String, Pair<String, File>>()
        val internal = Environment.getExternalStorageDirectory()
        roots[internal.absolutePath] = Pair("Memoria interna", internal)
        getExternalFilesDirs(null).filterNotNull().forEach { f ->
            val p = f.absolutePath
            val i = p.indexOf("/Android/data")
            if (i > 0) {
                val root = File(p.substring(0, i))
                if (!roots.containsKey(root.absolutePath)) {
                    roots[root.absolutePath] = Pair("Tarjeta SD (${root.name})", root)
                }
            }
        }
        File("/storage").listFiles()
            ?.filter { it.isDirectory && it.canRead() && it.name != "self" && it.name != "emulated" }
            ?.forEach { f ->
                if (!roots.containsKey(f.absolutePath)) roots[f.absolutePath] = Pair("Tarjeta SD (${f.name})", f)
            }
        return roots.values.toList()
    }

    private fun browse(dir: File?) {
        browseMode = true
        browsing = dir
        btnCancel.visibility = View.VISIBLE
        txtTitle.text = "Elige una carpeta"
        if (dir == null) {
            txtHelp.text = "¿Dónde están los videos?"
            btnUp.visibility = View.GONE
            btnPrimary.visibility = View.GONE
            adapter.items = storageRoots().map { (label, f) ->
                RowItem(label, f.absolutePath, onClick = { browse(f) })
            }
        } else {
            txtHelp.text = dir.absolutePath
            btnUp.visibility = View.VISIBLE
            btnPrimary.visibility = View.VISIBLE
            btnPrimary.text = "✓  Usar esta carpeta"
            btnPrimary.setOnClickListener {
                store.folders = store.folders + dir.absolutePath
                App.library = null
                btnPrimary.visibility = View.VISIBLE
                showSaved()
            }
            val children = dir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedWith(compareBy(NaturalOrder) { it.name })
                ?: emptyList()
            val videos = dir.listFiles()?.count { Scanner.isVideo(it) } ?: 0
            val rows = children.map { RowItem(it.name, onClick = { browse(it) }) }
            adapter.items = if (rows.isEmpty()) {
                listOf(RowItem("No hay más carpetas aquí", if (videos > 0) "$videos videos en esta carpeta" else null))
            } else rows
        }
        adapter.notifyDataSetChanged()
        list.scrollToPosition(0)
    }

    private fun goUp() {
        val cur = browsing ?: return showSaved()
        val isRoot = storageRoots().any { it.second.absolutePath == cur.absolutePath }
        browse(if (isRoot) null else cur.parentFile)
    }
}
