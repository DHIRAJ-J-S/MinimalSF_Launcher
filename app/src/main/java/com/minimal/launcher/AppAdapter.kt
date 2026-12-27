package com.minimal.launcher

import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private val onClick: (AppInfo, View) -> Unit,
    private val onLongClick: (AppInfo) -> Unit = {},
    private val onFolder: (name: String, long: Boolean) -> Unit = { _, _ -> }
) : RecyclerView.Adapter<AppAdapter.VH>() {

    var rows: List<AppRow> = emptyList()
        private set
    private var query: String = ""
    private var hidden: Set<String> = emptySet()
    private var typeface: Typeface = Typeface.MONOSPACE
    private var sizeMultiplier: Float = 1f
    private var grid = false
    var showIcons = true
        private set
    private var note: String? = null
    private var numbers = true
    /** Highlight letters that are apart, as the fuzzy search finds them. */
    var fuzzy = false
    /** With a set here every row says whether it's in it, to choose several apps. */
    var picked: Set<String>? = null
        set(v) { field = v; notifyItemRangeChanged(0, rows.size) }

    /** Search results or a plain list. [newNote] goes on the first row: what Enter does to it ("/i"). */
    fun update(newApps: List<AppInfo>, newQuery: String, newHidden: Set<String> = hidden, newNote: String? = null, newNumbers: Boolean = true) =
        updateRows(newApps.map { AppRow(it) }, newQuery, newHidden, newNote, newNumbers)

    fun updateRows(newRows: List<AppRow>, newQuery: String, newHidden: Set<String> = hidden, newNote: String? = null, newNumbers: Boolean = true) {
        val old = rows
        val oldHidden = hidden
        val q = SearchText.fold(newQuery)
        // Highlight depends on the query, so a changed query must rebind rows that stay put
        val queryChanged = q != query || newNote != note || newNumbers != numbers
        rows = newRows; query = q; hidden = newHidden; note = newNote; numbers = newNumbers
        if (old.isEmpty() && newRows.isEmpty()) return
        DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = newRows.size
            override fun areItemsTheSame(o: Int, n: Int) = old[o].key == newRows[n].key
            override fun areContentsTheSame(o: Int, n: Int): Boolean {
                val a = old[o]; val b = newRows[n]
                // A search result's number is its position, so a row that moved must rebind too
                return !queryChanged && (q.isEmpty() || o == n) && a.app?.label == b.app?.label && a.app?.icon === b.app?.icon &&
                    a.open == b.open && a.inside == b.inside && a.apps.map { it.key } == b.apps.map { it.key } &&
                    (a.key in oldHidden) == (b.key in newHidden)
            }
        }, false).dispatchUpdatesTo(this)
    }

    fun setTypeface(tf: Typeface, mult: Float) {
        if (tf == typeface && mult == sizeMultiplier) return
        typeface = tf; sizeMultiplier = mult
        notifyItemRangeChanged(0, rows.size)
    }

    /** Cells instead of rows. The caller swaps the list's layout manager to match. */
    fun setGrid(on: Boolean) {
        if (on == grid) return
        grid = on
        notifyDataSetChanged()
    }

    /** Names only, for the list. Grid cells always keep their icon. */
    fun setShowIcons(on: Boolean) {
        if (on == showIcons) return
        showIcons = on
        notifyItemRangeChanged(0, rows.size)
    }

    override fun getItemViewType(position: Int) = if (grid) VIEW_GRID else VIEW_ROW

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val layout = if (viewType == VIEW_GRID) R.layout.item_app_grid else R.layout.item_app
        return VH(LayoutInflater.from(parent.context).inflate(layout, parent, false))
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = rows[position]
        val app = row.app
        val v = holder.itemView
        // A gap in the grid keeps its place but shows nothing
        val gap = app == null && row.folder == null
        v.visibility = if (gap) View.INVISIBLE else View.VISIBLE
        if (row.folder != null) {
            val d = v.resources.displayMetrics.density
            holder.icon.setImageBitmap(FolderLook.icon(row.apps, row.open, ((if (grid) 44 else 34) * d).toInt(), d))
        } else holder.icon.setImageDrawable(app?.icon)
        val inset = if (row.inside == null || grid) 4 else if (showIcons) 50 else 36
        if (!grid) v.setPaddingRelative((inset * v.resources.displayMetrics.density).toInt(), v.paddingTop, v.paddingEnd, v.paddingBottom)
        v.contentDescription = row.folder?.let {
            "$it, ${str(R.string.folder)}, ${v.resources.getQuantityString(R.plurals.apps_in_folder, row.apps.size, row.apps.size)}"
        }
        holder.icon.colorFilter = if (colourIcons) null else GRAYSCALE
        holder.icon.visibility = if (grid || showIcons) View.VISIBLE else View.GONE

        holder.name.typeface = typeface
        wallpaperStyle(holder.name) // not the badge: black on a white chip
        holder.name.setTextSize(TypedValue.COMPLEX_UNIT_SP, (if (grid) 11f else 14f) * sizeMultiplier)

        val name = app?.label ?: row.folder?.let { "$it/" } ?: ""
        // Folding keeps every letter in its place, so the match is at the same position in the label. A label
        // with accents stored as separate characters gets shorter: its match isn't highlighted
        val folded = if (query.isEmpty()) "" else SearchText.fold(name)
        val at = when {
            row.open -> name.indices.toList().toIntArray()
            query.isEmpty() || folded.length != name.length -> null
            else -> SearchText.highlight(folded, query, fuzzy)
        }
        holder.name.text = if (at != null) {
            SpannableString(name).apply {
                for (i in at) {
                    setSpan(ForegroundColorSpan(Theme.fg), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(StyleSpan(Typeface.BOLD), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        } else name

        // On the right of a row: how many apps a folder has, what "/i" will do, or whether an app is chosen
        holder.side?.let { side ->
            val text = when {
                row.folder != null -> row.apps.size.toString()
                picked != null -> if (app != null && app.key in picked!!) "[x]" else "[ ]"
                position == 0 -> note
                else -> null
            }
            side.visibility = if (text == null) View.GONE else View.VISIBLE
            side.text = text
            side.typeface = typeface
            side.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * sizeMultiplier)
            wallpaperStyle(side)
        }

        // Only single digits: typing "1" of a "12" would already have opened the first app
        holder.badge?.let { badge ->
            if (numbers && query.isNotEmpty() && position < MAX_BADGES) {
                badge.visibility = View.VISIBLE
                badge.typeface = Typeface.create(typeface, Typeface.BOLD)
                badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * sizeMultiplier)
                badge.text = (position + 1).toString()
            } else {
                badge.visibility = View.GONE
            }
        }

        // Hidden apps still show in "all apps" (so they can be launched/unhidden) but dimmed
        holder.itemView.alpha = if (app != null && app.key in hidden) 0.35f else 1f
    }

    override fun getItemCount() = rows.size

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.appIcon)
        val name: TextView = v.findViewById(R.id.appName)
        val badge: TextView? = v.findViewById(R.id.appBadge)
        val side: TextView? = v.findViewById(R.id.appSide)

        init {
            v.setOnClickListener { row()?.let { r -> r.app?.let { onClick(it, icon) } ?: r.folder?.let { onFolder(it, false) } } }
            v.setOnLongClickListener { row()?.let { r -> r.app?.let(onLongClick) ?: r.folder?.let { onFolder(it, true) } }; true }
        }

        private fun row(): AppRow? = rows.getOrNull(bindingAdapterPosition)
    }

    companion object {
        const val MAX_BADGES = 9
        private const val VIEW_ROW = 0
        private const val VIEW_GRID = 1
        val GRAYSCALE = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        /** Icons in colour instead of black and white (MinimalSF Extended's "coloured app icons"). */
        var colourIcons = false
        /** Soft dark edge on text, while the wallpaper shows behind the list. */
        var textShadow = false
        fun shadow(t: TextView) {
            if (textShadow) t.setShadowLayer(t.resources.displayMetrics.density * (if (Theme.light) 2.5f else 3f) + 0.01f, 0f, 0f, if (Theme.light) Color.WHITE else Color.argb(230, 0, 0, 0))
            else t.setShadowLayer(0f, 0f, 0f, 0)
        }

        /** Greys move toward white over the wallpaper: grey on a dimmed photo has far less contrast than on black. */
        fun lift(c: Int): Int {
            if (!textShadow) return c
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            if (maxOf(r, g, b) - minOf(r, g, b) > 12) return c
            // Greys move toward the text colour: white in the dark theme, black in the light one
            if (Theme.light) { if (r < 5) return c; val v = (r * 0.4f).toInt(); return Color.argb(Color.alpha(c), v, v, v) }
            if (r > 250) return c
            val v = (r + (255 - r) * 0.6f).toInt()
            return Color.argb(Color.alpha(c), v, v, v)
        }

        /** Shadow plus lifted greys, for a view whose colours come from its XML. */
        fun wallpaperStyle(t: TextView) {
            shadow(t)
            val base = (t.getTag(R.id.tag_base_text_color) as? android.content.res.ColorStateList)
                ?: t.textColors.also { t.setTag(R.id.tag_base_text_color, it) }
            val hint = (t.getTag(R.id.tag_base_hint_color) as? android.content.res.ColorStateList)
                ?: t.hintTextColors.also { t.setTag(R.id.tag_base_hint_color, it) }
            if (textShadow) {
                t.setTextColor(lift(base.defaultColor)); t.setHintTextColor(lift(hint.defaultColor))
            } else {
                t.setTextColor(base); t.setHintTextColor(hint)
            }
        }
    }
}
