package com.minimal.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

/** How folders are drawn: the square with four small icons, and the lines around an open one. */
object FolderLook {
    val ring get() = if (Theme.light) Color.parseColor("#8A8A8A") else Color.parseColor("#777777")

    /** A square of [size] pixels with the first four of [apps] in it. */
    fun icon(apps: List<AppInfo>, open: Boolean, size: Int, density: Float): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(b)
        canvas.drawColor(Theme.bg)
        val line = density.coerceAtLeast(1f)
        canvas.drawRect(line / 2, line / 2, size - line / 2, size - line / 2, Paint().apply {
            style = Paint.Style.STROKE; strokeWidth = line; color = if (open) Theme.fg else ring
        })
        val small = (size * 0.36f).toInt(); val gap = (size - 2 * small) / 3f
        apps.take(4).forEachIndexed { i, app ->
            val x = (gap + (i % 2) * (small + gap)).toInt(); val y = (gap + (i / 2) * (small + gap)).toInt()
            // The same drawable may be on screen in its own row: give it its bounds back
            val was = Rect(app.icon.bounds)
            app.icon.setBounds(x, y, x + small, y + small)
            app.icon.draw(canvas)
            app.icon.bounds = was
        }
        return b
    }

    /** List: a trunk with a branch to each app. Grid: a box around the apps, joined to the folder. */
    class Lines(private val adapter: AppAdapter, private val density: Float) : RecyclerView.ItemDecoration() {
        private val paint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = density.coerceAtLeast(1f) }
        private fun inside(parent: RecyclerView, v: View) =
            parent.getChildAdapterPosition(v).let { adapter.rows.getOrNull(it)?.inside }

        override fun getItemOffsets(out: Rect, v: View, parent: RecyclerView, state: RecyclerView.State) {
            out.setEmpty()
            val at = inside(parent, v) ?: return
            if (parent.layoutManager !is GridLayoutManager) return
            if (at.line == 0) out.top = (STEM * density).toInt()
            if (at.last) out.bottom = (GAP * density).toInt()
        }

        override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            val grid = parent.layoutManager as? GridLayoutManager
            // Off screen unless the first or last line is there to say where it ends
            var top = -100f * density; var bottom = parent.height + 100f * density; var column = -1
            for (i in 0 until parent.childCount) {
                val v = parent.getChildAt(i)
                val at = inside(parent, v) ?: continue
                if (grid != null) {
                    column = at.column
                    if (at.line == 0) top = v.top.toFloat()
                    if (at.last) bottom = v.bottom.toFloat()
                    continue
                }
                paint.color = AppAdapter.lift(ring)
                val x = v.left + (if (adapter.showIcons) 21f else 8f) * density // under the folder's icon, or its name
                val y = (v.top + v.bottom) / 2f
                canvas.drawLine(x, v.top.toFloat(), x, if (at.last) y else v.bottom.toFloat(), paint)
                canvas.drawLine(x, y, x + 20 * density, y, paint)
            }
            if (grid == null || column < 0) return
            paint.color = Theme.fg
            val left = parent.paddingLeft.toFloat(); val right = (parent.width - parent.paddingRight).toFloat()
            canvas.drawRect(left, top, right, bottom, paint)
            val x = left + (column + 0.5f) * (right - left) / grid.spanCount
            canvas.drawLine(x, top - STEM * density, x, top, paint)
        }
    }

    private const val STEM = 12f
    private const val GAP = 8f
}
