package cl.aramiskk.micine

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.io.File

/** Tarjeta de portada (serie, película o "seguir viendo"). */
data class Card(
    val title: String,
    val subtitle: String?,
    val poster: File?,
    val video: File?,
    val progress: Float,
    val onClick: () -> Unit
)

class PosterAdapter(private val items: List<Card>) : RecyclerView.Adapter<PosterAdapter.VH>() {
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val box: View = v.findViewById(R.id.posterBox)
        val poster: ImageView = v.findViewById(R.id.poster)
        val letter: TextView = v.findViewById(R.id.posterLetter)
        val progress: ProgressBar = v.findViewById(R.id.progress)
        val title: TextView = v.findViewById(R.id.title)
        val subtitle: TextView = v.findViewById(R.id.subtitle)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_poster, parent, false)
        return VH(v).also { it.box.clipToOutline = true }
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val c = items[position]
        h.title.text = c.title
        h.subtitle.visibility = if (c.subtitle.isNullOrEmpty()) View.GONE else View.VISIBLE
        h.subtitle.text = c.subtitle
        h.letter.text = c.title.take(1).uppercase()
        h.letter.visibility = View.VISIBLE
        if (c.progress > 0f) {
            h.progress.visibility = View.VISIBLE
            h.progress.progress = (c.progress * 1000).toInt()
        } else {
            h.progress.visibility = View.GONE
        }
        val w = App.dp(h.itemView.context, 136)
        ImageLoader.load(h.poster, c.poster, c.video, w) { ok ->
            if (ok) h.letter.visibility = View.GONE
        }
        h.itemView.setOnClickListener { c.onClick() }
    }
}

class ChipAdapter(
    private val labels: List<String>,
    var selected: Int,
    private val onSelect: (Int) -> Unit
) : RecyclerView.Adapter<ChipAdapter.VH>() {
    class VH(val text: TextView) : RecyclerView.ViewHolder(text)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_chip, parent, false) as TextView)

    override fun getItemCount() = labels.size

    override fun onBindViewHolder(h: VH, position: Int) {
        h.text.text = labels[position]
        val sel = position == selected
        h.text.setBackgroundResource(if (sel) R.drawable.bg_chip_selected else R.drawable.bg_chip)
        h.text.setTextColor(h.text.context.resources.getColor(if (sel) R.color.accent_text else R.color.white))
        h.text.setOnClickListener {
            val p = h.adapterPosition
            if (p != RecyclerView.NO_POSITION) onSelect(p)
        }
    }
}

class EpisodeAdapter(
    private val series: Series,
    private val store: Store,
    private val onPlay: (Episode) -> Unit
) : RecyclerView.Adapter<EpisodeAdapter.VH>() {
    var episodes: List<Episode> = emptyList()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val box: View = v.findViewById(R.id.thumbBox)
        val thumb: ImageView = v.findViewById(R.id.thumb)
        val progress: ProgressBar = v.findViewById(R.id.progress)
        val check: ImageView = v.findViewById(R.id.check)
        val number: TextView = v.findViewById(R.id.number)
        val name: TextView = v.findViewById(R.id.name)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_episode, parent, false)
        return VH(v).also { it.box.clipToOutline = true }
    }

    override fun getItemCount() = episodes.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val ep = episodes[position]
        h.number.text = App.episodeLabel(series, ep)
        h.name.text = ep.name
        val p = store.progress(ep.file.absolutePath)
        h.check.visibility = if (p?.finished == true) View.VISIBLE else View.GONE
        if (p != null && !p.finished && p.fraction > 0.01f) {
            h.progress.visibility = View.VISIBLE
            h.progress.progress = (p.fraction * 1000).toInt()
        } else {
            h.progress.visibility = View.GONE
        }
        ImageLoader.load(h.thumb, null, ep.file, App.dp(h.itemView.context, 176))
        h.itemView.setOnClickListener { onPlay(ep) }
    }
}

/** Fila simple de texto, usada para carpetas. */
data class RowItem(
    val text: String,
    val sub: String? = null,
    val action: String? = null,
    val onClick: (() -> Unit)? = null,
    val onAction: (() -> Unit)? = null
)

class RowAdapter(var items: List<RowItem>) : RecyclerView.Adapter<RowAdapter.VH>() {
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val text: TextView = v.findViewById(R.id.rowText)
        val sub: TextView = v.findViewById(R.id.rowSub)
        val action: Button = v.findViewById(R.id.rowAction)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_row, parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val r = items[position]
        h.text.text = r.text
        h.sub.visibility = if (r.sub.isNullOrEmpty()) View.GONE else View.VISIBLE
        h.sub.text = r.sub
        if (r.action != null) {
            h.action.visibility = View.VISIBLE
            h.action.text = r.action
            h.action.setOnClickListener { r.onAction?.invoke() }
        } else {
            h.action.visibility = View.GONE
        }
        h.itemView.setOnClickListener { r.onClick?.invoke() }
    }
}
