package com.minimal.launcher

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Every dialog in the app. All share one frame, font, divider and press-feedback style.
 */
object MinimalDialog {

    // Dark / light theme (Theme.light); MUTED is 4.5:1 or more on either background
    private val BORDER get() = if (Theme.light) Color.parseColor("#FFBBBBBB") else Color.parseColor("#FF444444")
    private val BG get() = Theme.bg
    private val TEXT get() = if (Theme.light) Color.parseColor("#FF333333") else Color.parseColor("#FFCCCCCC")
    private val TITLE get() = Theme.fg
    private val OPTION get() = if (Theme.light) Color.parseColor("#FF222222") else Color.parseColor("#FFDDDDDD")
    private val MUTED get() = if (Theme.light) Color.parseColor("#FF707070") else Color.parseColor("#FF808080")
    private val PRESS get() = if (Theme.light) Color.parseColor("#22000000") else Color.parseColor("#33FFFFFF")
    private val DIVIDER get() = if (Theme.light) Color.parseColor("#FFE2E2E2") else Color.parseColor("#FF222222")
    private val INPUT_BG get() = if (Theme.light) Color.parseColor("#FFF3F3F3") else Color.parseColor("#FF0D0D0D")
    private val ACCENT = Color.parseColor("#FF4488FF")

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun tf(ctx: Context): Typeface = FontManager.getTypeface(ctx)

    /** Sets the dialog font at [sp] scaled by the font size setting, and remembers [sp] for [refont]. */
    private fun TextView.font(ctx: Context, sp: Float) {
        setTag(R.id.tag_dialog_sp, sp)
        textSize = sp * FontManager.sizeMultiplier(ctx)
        typeface = tf(ctx)
    }

    /** Re-applies the current font and size to an open dialog after the font settings change. */
    private fun refont(ctx: Context, v: View) {
        if (v is TextView) (v.getTag(R.id.tag_dialog_sp) as? Float)?.let { v.font(ctx, it) }
        if (v is ViewGroup) for (i in 0 until v.childCount) refont(ctx, v.getChildAt(i))
    }

    /** Scrolls [child] once it's taller than [maxFraction] of the screen, so long text can't push the buttons off. */
    private fun scrollable(ctx: Context, child: View, maxFraction: Float = 0.5f) = object : android.widget.ScrollView(ctx) {
        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val max = (resources.displayMetrics.heightPixels * maxFraction).toInt()
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST))
        }
    }.apply {
        overScrollMode = View.OVER_SCROLL_NEVER
        isScrollbarFadingEnabled = false
        scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        addView(child)
    }

    /** Message with up to three buttons, left to right: [negativeText], [neutralText], [positiveText]. */
    fun confirm(ctx: Context, title: String? = null, message: String, positiveText: String,
                negativeText: String? = null, onPositive: () -> Unit, onNegative: (() -> Unit)? = null,
                onDismiss: (() -> Unit)? = null, neutralText: String? = null, onNeutral: (() -> Unit)? = null) {
        val dialog = newDialog(ctx)
        // Fires for any close: button, back, or tapping outside
        if (onDismiss != null) dialog.setOnDismissListener { onDismiss() }
        val root = frame(ctx)
        if (title != null) { root.addView(title(ctx, title)); root.addView(divider(ctx)) }
        root.addView(scrollable(ctx, TextView(ctx).apply {
            text = message; setTextColor(TEXT); font(ctx, 13f)
            setPadding(dp(ctx, 20), dp(ctx, 16), dp(ctx, 20), dp(ctx, 16)); setLineSpacing(dp(ctx, 4).toFloat(), 1f)
        }))
        root.addView(divider(ctx))
        val buttons = mutableListOf<Pair<String, () -> Unit>>()
        if (negativeText != null) buttons += negativeText to { dialog.dismiss(); onNegative?.invoke(); Unit }
        if (neutralText != null) buttons += neutralText to { dialog.dismiss(); onNeutral?.invoke(); Unit }
        buttons += positiveText to { dialog.dismiss(); onPositive() }
        root.addView(buttonRow(ctx, buttons))
        show(dialog, root, 300)
    }

    /**
     * Menu. [icons] (drawable ids, same length as [items]) are drawn in a fixed-width column so
     * labels line up; [trailing] shows a dim value on the right of a row (e.g. usage time).
     */
    fun options(ctx: Context, title: String? = null, items: Array<String>, icons: IntArray? = null,
                subtitle: String? = null, trailing: Array<String?>? = null,
                iconDrawables: List<android.graphics.drawable.Drawable?>? = null, button: TitleButton? = null,
                onSelect: (Int) -> Unit) {
        val dialog = newDialog(ctx)
        val root = frame(ctx)
        if (title != null) {
            root.addView(if (button == null) title(ctx, title, subtitle) else LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(title(ctx, title, subtitle).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(titleButton(ctx, button) { dialog.dismiss() })
            })
            root.addView(divider(ctx))
        }
        root.addView(list(ctx, items.mapIndexed { i, label ->
            row(ctx, icons?.getOrNull(i), OPTION, label, OPTION, trailing?.getOrNull(i),
                iconDrawables?.getOrNull(i)) { dialog.dismiss(); onSelect(i) }
        }))
        show(dialog, root, 300)
    }

    /**
     * A row in [toggleMenu]. With [isOn] it's a toggle: tapping it calls [onClick] and redraws its
     * [on] / [off] in place, the dialog stays open. Without, it's a link (→) that closes the dialog first.
     */
    class MenuRow(val label: String, val icon: Int? = null, val drawable: android.graphics.drawable.Drawable? = null,
                  val isOn: (() -> Boolean)? = null, val inMain: (() -> Boolean)? = null, val onMain: (() -> Unit)? = null,
                  val onClick: () -> Unit)

    /** A small button on the right of a dialog's title; a label ending in ↗ opens a website. */
    class TitleButton(val label: String, val onClick: () -> Unit)

    /**
     * A menu of toggles and links, like a settings page in a box (settings > extended menu).
     * [button] goes on the right of the title, e.g. "update now ↗" when the plugin is out of date.
     */
    fun toggleMenu(ctx: Context, title: String, subtitle: String? = null, rows: List<MenuRow>, button: TitleButton? = null) {
        val dialog = newDialog(ctx)
        val root = frame(ctx)
        root.addView(if (button == null) title(ctx, title, subtitle) else LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(title(ctx, title, subtitle).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(titleButton(ctx, button) { dialog.dismiss() })
        })
        root.addView(divider(ctx))
        root.addView(list(ctx, rows.map { r ->
            val isOn = r.isOn
            lateinit var view: LinearLayout
            fun paint() {
                if (isOn == null) return
                val on = isOn()
                (view.getChildAt(view.childCount - 1) as TextView).apply {
                    text = if (on) str(R.string.on) else str(R.string.off)
                    setTextColor(if (on) Theme.fg else MUTED)
                }
                view.contentDescription = "${r.label}, ${if (on) "on" else "off"}"
            }
            val inMain = r.inMain
            if (isOn != null && inMain != null) return@map twoToggleRow(ctx, r, isOn, inMain)
            view = row(ctx, r.icon, OPTION, r.label, OPTION, if (isOn == null) "→" else "", r.drawable) {
                if (isOn == null) { dialog.dismiss(); r.onClick() } else { r.onClick(); paint() }
            }
            paint()
            view
        }))
        show(dialog, root, 300)
    }

    /** An on/off switch shown on the right of a dialog's title (e.g. "bold" in the font picker). */
    class TitleToggle(val label: String, val isOn: () -> Boolean, val onToggle: () -> Unit)

    /** A row of small buttons under a dialog's title for a related setting, e.g. font size in the font picker. */
    class Segmented(val label: String, val options: Array<String>, val selected: () -> Int, val onSelect: (Int) -> Unit)

    /**
     * Options list that marks the current value - used for every multi-value setting. Rows in [actionIcons]
     * open something instead of being a value, so they get that icon and no radio button.
     */
    fun singleChoice(ctx: Context, title: String, items: Array<String>, checkedIndex: Int,
                     toggle: TitleToggle? = null, segmented: Segmented? = null,
                     actionIcons: Map<Int, Int> = emptyMap(), onSelect: (Int) -> Unit) {
        val dialog = newDialog(ctx)
        val root = frame(ctx)
        root.addView(if (toggle == null) title(ctx, title) else titleWithToggle(ctx, title, toggle)); root.addView(divider(ctx))
        if (segmented != null) { root.addView(segmentedRow(ctx, segmented)); root.addView(divider(ctx)) }
        root.addView(list(ctx, items.mapIndexed { i, label ->
            val checked = i == checkedIndex
            row(ctx, actionIcons[i] ?: if (checked) R.drawable.ic_radio_on else R.drawable.ic_radio_off,
                if (i in actionIcons) OPTION else if (checked) Theme.fg else MUTED, label, if (checked) Theme.fg else OPTION) { dialog.dismiss(); onSelect(i) }
        }))
        show(dialog, root, 300)
    }

    /**
     * Rows separated by dividers; scrolls when there are more than fit on screen. A long list has to
     * look scrollable: it ends halfway through a row, fades out at the bottom and keeps a scroll bar
     * showing. Without these, people took the rows on screen for the whole list.
     */
    private fun list(ctx: Context, rows: List<View>): View {
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        rows.forEachIndexed { i, r -> if (i > 0) col.addView(divider(ctx)); col.addView(r) }
        if (rows.size <= 7) return col
        val rowHeight = dp(ctx, 49)
        val maxHeight = (ctx.resources.displayMetrics.heightPixels * 0.55f).toInt()
        val wholeRows = ((maxHeight - rowHeight / 2) / rowHeight).coerceAtLeast(1)
        return android.widget.ScrollView(ctx).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                minOf(rows.size * rowHeight, wholeRows * rowHeight + rowHeight / 2))
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = false
            scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                verticalScrollbarThumbDrawable = GradientDrawable().apply { setColor(MUTED); setSize(dp(ctx, 3), dp(ctx, 24)) }
                verticalScrollbarTrackDrawable = GradientDrawable().apply { setColor(DIVIDER); setSize(dp(ctx, 3), dp(ctx, 24)) }
            }
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(ctx, 40))
            addView(col)
        }
    }

    /**
     * "name   [on]  [main]": the first bracket turns the entry on or off, the second puts it in the main
     * long press menu or under "extended…". The second is dimmed while the entry is off.
     */
    private fun twoToggleRow(ctx: Context, r: MenuRow, isOn: () -> Boolean, inMain: () -> Boolean): View {
        val v = row(ctx, r.icon, OPTION, r.label, OPTION, null, r.drawable) {}
        v.isClickable = false; v.background = null
        fun bracket() = TextView(ctx).apply {
            font(ctx, 12f); setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 6), dp(ctx, 8))
        }
        val onView = bracket(); val mainView = bracket()
        fun paint() {
            val on = isOn(); val main = inMain()
            onView.text = if (on) str(R.string.on) else str(R.string.off); onView.setTextColor(if (on) Theme.fg else MUTED)
            mainView.text = if (main) str(R.string.main) else str(R.string.ext_short)
            mainView.setTextColor(if (on && main) Theme.fg else MUTED); mainView.alpha = if (on) 1f else 0.5f
            onView.contentDescription = "${r.label}, ${if (on) "on" else "off"}"
            mainView.contentDescription = "${r.label}, ${if (main) "in the main menu" else "under extended"}"
        }
        // Same width for [main] and [ext], so [on] never moves
        mainView.minWidth = (mainView.paint.measureText(maxOf(str(R.string.main), str(R.string.ext_short), compareBy { it.length })) +
            mainView.paddingLeft + mainView.paddingRight).toInt() + 1
        mainView.gravity = Gravity.START
        pressable(onView) { r.onClick(); paint() }
        pressable(mainView) { if (isOn()) { r.onMain?.invoke(); paint() } }
        (v as LinearLayout).addView(onView); v.addView(mainView)
        paint()
        return v
    }

    private fun row(ctx: Context, icon: Int?, iconTint: Int, label: String, labelColor: Int,
                    trailing: String? = null, drawable: android.graphics.drawable.Drawable? = null,
                    onClick: () -> Unit) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(ctx, 48)
        setPadding(dp(ctx, 20), dp(ctx, 12), dp(ctx, 20), dp(ctx, 12))
        // An icon from another app (e.g. the MinimalSF Extended plugin) comes as a Drawable
        if (icon != null || drawable != null) addView(android.widget.ImageView(ctx).apply {
            if (drawable != null) setImageDrawable(drawable) else setImageResource(icon!!)
            imageTintList = ColorStateList.valueOf(iconTint)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 18), dp(ctx, 18)).apply { marginEnd = dp(ctx, 20) }
        })
        addView(TextView(ctx).apply {
            text = label; setTextColor(labelColor); font(ctx, 13f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (trailing != null) addView(TextView(ctx).apply {
            text = trailing; setTextColor(MUTED); font(ctx, 12f)
            setPadding(dp(ctx, 12), 0, 0, 0)
        })
        pressable(this, onClick)
    }

    /**
     * Step slider dialog for auto-launch delay.
     */
    fun stepSlider(ctx: Context, title: String, steps: LongArray, currentValue: Long, unit: String = "ms", onSelect: (Long) -> Unit) {
        val dialog = newDialog(ctx)
        val root = frame(ctx)
        root.addView(title(ctx, title)); root.addView(divider(ctx))

        // Nearest step, so a stored value that isn't a step doesn't snap to 0
        val currentIdx = steps.indices.minByOrNull { kotlin.math.abs(steps[it] - currentValue) } ?: 0

        val valueText = TextView(ctx).apply {
            font(ctx, 24f); gravity = Gravity.CENTER
            setPadding(dp(ctx, 20), dp(ctx, 20), dp(ctx, 20), dp(ctx, 8))
        }
        fun showValue(v: Long) {
            valueText.text = "$v$unit"
            valueText.setTextColor(if (v == 404L && unit == "ms") ACCENT else Theme.fg)
        }
        showValue(steps[currentIdx])
        root.addView(valueText)

        // Each label is centred over the thumb's stop for it: the track runs between the seek bar's paddings
        val labelsRow = android.widget.FrameLayout(ctx).apply {
            setPadding(0, 0, 0, dp(ctx, 4))
            addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
                val track = r - l - 2f * dp(ctx, 24)
                for (i in 0 until childCount) getChildAt(i).let {
                    it.translationX = dp(ctx, 24) + track * i / (steps.size - 1) - it.width / 2f - it.left
                }
            }
        }
        steps.forEach { v ->
            labelsRow.addView(TextView(ctx).apply {
                text = "$v"; setTextColor(MUTED); font(ctx, 10f)
                layoutParams = android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            })
        }
        root.addView(labelsRow)

        val seekBar = SeekBar(ctx).apply {
            max = steps.size - 1; progress = currentIdx
            setPadding(dp(ctx, 24), dp(ctx, 8), dp(ctx, 24), dp(ctx, 16))
            progressTintList = ColorStateList.valueOf(Theme.fg)
            progressBackgroundTintList = ColorStateList.valueOf(MUTED)
            thumbTintList = ColorStateList.valueOf(Theme.fg)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) = showValue(steps[progress])
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        root.addView(seekBar)
        root.addView(divider(ctx))
        root.addView(buttonRow(ctx, listOf(
            "cancel" to { dialog.dismiss() },
            "set" to { dialog.dismiss(); onSelect(steps[seekBar.progress]) }
        )))
        show(dialog, root, 300)
    }

    // --- Scrollable app list dialog (recycled rows, same look as the home list) ---
    fun appList(ctx: Context, title: String, apps: List<AppInfo>, onTap: (AppInfo) -> Unit) =
        appList(ctx, "$title (${apps.size})", apps, null, { dialog, app -> dialog.dismiss(); onTap(app) })

    /** The same list for choosing several: starts with [picked], and hands over the choice on save. */
    fun appPicker(ctx: Context, title: String, apps: List<AppInfo>, picked: Set<String>, onSave: (Set<String>) -> Unit) =
        appList(ctx, title, apps, picked, { _, _ -> }, onSave)

    private fun appList(ctx: Context, title: String, apps: List<AppInfo>, picked: Set<String>?, onTap: (Dialog, AppInfo) -> Unit,
                        onSave: (Set<String>) -> Unit = {}) {
        val dialog = newDialog(ctx)
        val root = frame(ctx)
        root.addView(title(ctx, title))
        root.addView(divider(ctx))

        lateinit var adapter: AppAdapter
        adapter = AppAdapter(onClick = { app, _ ->
            adapter.picked?.let { adapter.picked = if (app.key in it) it - app.key else it + app.key } ?: onTap(dialog, app)
        })
        adapter.picked = picked
        adapter.setTypeface(tf(ctx), 0.93f * FontManager.sizeMultiplier(ctx))
        val list = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            this.adapter = adapter
            itemAnimator = null
            setHasFixedSize(true)
            setPadding(dp(ctx, 16), dp(ctx, 4), dp(ctx, 16), dp(ctx, 4))
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                (ctx.resources.displayMetrics.heightPixels * 0.55f).toInt().coerceAtMost(dp(ctx, 420)))
        }
        adapter.update(apps, "")
        // Long app lists get a filter box: type part of a name
        if (apps.size > 10) {
            val search = EditText(ctx).apply {
                hint = str(R.string.search); setHintTextColor(MUTED)
                setTextColor(Theme.fg); font(ctx, 13f)
                background = GradientDrawable().apply { setColor(INPUT_BG); setStroke(dp(ctx, 1), DIVIDER) }
                setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                isSingleLine = true
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(ctx, 20), dp(ctx, 10), dp(ctx, 20), dp(ctx, 4))
                }
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) {
                        val q = SearchText.fold(s?.toString()?.trim().orEmpty())
                        adapter.update(if (q.isEmpty()) apps else apps.filter { SearchText.fold(it.label).contains(q) }, "")
                        list.scrollToPosition(0)
                    }
                })
            }
            root.addView(search)
            // Opening a picker shouldn't throw up the keyboard; it comes up when the box is tapped
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        root.addView(list)

        root.addView(divider(ctx))
        root.addView(buttonRow(ctx, if (picked == null) listOf("close" to { dialog.dismiss() })
            else listOf("cancel" to { dialog.dismiss() }, "save" to { dialog.dismiss(); onSave(adapter.picked ?: picked) })))
        show(dialog, root, 300)
    }

    /**
     * Text input dialog. With a [message] (shown under the text box) the text is optional to change, so
     * the keyboard waits for a tap on it. [onDismiss] fires for any close, after [onSubmit] on save.
     */
    fun textInput(ctx: Context, title: String, hint: String, prefill: String = "", message: String? = null,
                  onDismiss: (() -> Unit)? = null, onSubmit: (String) -> Unit) {
        val dialog = newDialog(ctx)
        if (onDismiss != null) dialog.setOnDismissListener { onDismiss() }
        val root = frame(ctx)
        root.addView(title(ctx, title)); root.addView(divider(ctx))

        val input = EditText(ctx).apply {
            setHint(hint); setHintTextColor(MUTED)
            setText(prefill); setSelection(prefill.length)
            setTextColor(Theme.fg); font(ctx, 14f)
            background = GradientDrawable().apply { setColor(INPUT_BG); setStroke(dp(ctx, 1), DIVIDER) }
            setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE
            // Single-line input (Enter means done), but long text wraps instead of scrolling sideways.
            // Turning single line off would add the multi-line flag and make Enter insert a new line.
            isSingleLine = true; setHorizontallyScrolling(false); maxLines = 6
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(ctx, 20), dp(ctx, 16), dp(ctx, 20), dp(ctx, 16))
            }
        }
        val submit = { dialog.dismiss(); onSubmit(input.text.toString().trim()) }
        input.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_DONE) { submit(); true } else false }
        root.addView(input)
        if (message != null) root.addView(TextView(ctx).apply {
            text = message; setTextColor(TEXT); font(ctx, 13f)
            setPadding(dp(ctx, 20), 0, dp(ctx, 20), dp(ctx, 16)); setLineSpacing(dp(ctx, 4).toFloat(), 1f)
        })
        root.addView(divider(ctx))
        root.addView(buttonRow(ctx, listOf("cancel" to { dialog.dismiss() }, "save" to submit)))

        dialog.window?.setSoftInputMode(if (message == null) WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
            else WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        show(dialog, root, 300)
        input.requestFocus()
    }

    // --- Internals ---

    private fun newDialog(ctx: Context) = Dialog(ctx).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCancelable(true)
        setCanceledOnTouchOutside(true)
        // Close with the activity: home destroys settings (the launcher clears its task), and a dialog
        // still showing then leaks its window.
        val owner = ctx as? androidx.lifecycle.LifecycleOwner ?: return@apply
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_DESTROY && isShowing) dismiss()
        }
        owner.lifecycle.addObserver(observer)
        window?.decorView?.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { owner.lifecycle.removeObserver(observer) }
        })
    }

    private fun show(dialog: Dialog, root: View, widthDp: Int) {
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val maxW = (context.resources.displayMetrics.widthPixels * 0.9f).toInt()
            setLayout(dp(context, widthDp).coerceAtMost(maxW), ViewGroup.LayoutParams.WRAP_CONTENT)
            setWindowAnimations(android.R.style.Animation_Dialog)
            setDimAmount(0.75f)
        }
        dialog.show()
    }

    private fun frame(ctx: Context) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(BG); setStroke(dp(ctx, 1), BORDER) }
        // Keeps ripples inside the 1dp border
        setPadding(dp(ctx, 1), dp(ctx, 1), dp(ctx, 1), dp(ctx, 1))
    }

    private fun title(ctx: Context, t: String, subtitle: String? = null): View {
        val titleView = TextView(ctx).apply {
            text = t; setTextColor(TITLE); font(ctx, 14f)
            setPadding(dp(ctx, 20), dp(ctx, 14), dp(ctx, 20), dp(ctx, if (subtitle == null) 14 else 4))
        }
        if (subtitle == null) return titleView
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(titleView)
            addView(TextView(ctx).apply {
                text = subtitle; setTextColor(MUTED); font(ctx, 11f)
                setPadding(dp(ctx, 20), 0, dp(ctx, 20), dp(ctx, 14))
            })
        }
    }

    private fun titleWithToggle(ctx: Context, t: String, toggle: TitleToggle) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(title(ctx, t).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
        val chip = TextView(ctx).apply {
            text = toggle.label; font(ctx, 12f); gravity = Gravity.CENTER
            setPadding(dp(ctx, 12), dp(ctx, 5), dp(ctx, 12), dp(ctx, 5))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { marginEnd = dp(ctx, 20) }
            isClickable = true; isFocusable = true
        }
        // Label is always bold (it previews what it does); on = white with a white outline, off = dim
        fun paint() {
            val on = toggle.isOn()
            chip.typeface = Typeface.create(tf(ctx), Typeface.BOLD)
            chip.setTextColor(if (on) Theme.fg else MUTED)
            chip.background = RippleDrawable(ColorStateList.valueOf(PRESS),
                GradientDrawable().apply { setColor(BG); setStroke(dp(ctx, 1), if (on) Theme.fg else DIVIDER) }, null)
            chip.contentDescription = "${toggle.label} ${if (on) "on" else "off"}"
        }
        paint()
        chip.setOnClickListener {
            toggle.onToggle()
            // Re-font the whole dialog so its own text reflects the change immediately (bold off too)
            refont(ctx, chip.rootView)
            paint()
        }
        addView(chip)
    }

    /** A [TitleButton], drawn like the title toggle when on: white text, white outline. */
    private fun titleButton(ctx: Context, b: TitleButton, dismiss: () -> Unit) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
        setPadding(dp(ctx, 12), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { marginEnd = dp(ctx, 20) }
        val external = b.label.endsWith("↗")
        val text = b.label.removeSuffix("↗").trimEnd()
        addView(TextView(ctx).apply {
            this.text = text; font(ctx, 12f); setTextColor(Theme.fg)
            typeface = Typeface.create(tf(ctx), Typeface.BOLD)
        })
        if (external) addView(android.widget.ImageView(ctx).apply {
            setImageResource(R.drawable.ic_external)
            imageTintList = ColorStateList.valueOf(Theme.fg)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 12), dp(ctx, 12)).apply { marginStart = dp(ctx, 5) }
        })
        contentDescription = if (external) str(R.string.opens_a_website, text) else text
        isClickable = true; isFocusable = true
        background = RippleDrawable(ColorStateList.valueOf(PRESS),
            GradientDrawable().apply { setColor(BG); setStroke(dp(ctx, 1), Theme.fg) }, null)
        setOnClickListener { dismiss(); b.onClick() }
    }

    /**
     * A label on the left and something on the right, or under the label when both don't fit on one line
     * (large text, a wide font, a longer translation).
     */
    private class LabelledRow(ctx: Context, val label: View, val content: View, val gap: Int) : ViewGroup(ctx) {
        init { addView(label); addView(content) }

        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val width = MeasureSpec.getSize(widthSpec)
            val inner = (width - paddingLeft - paddingRight).coerceAtLeast(0)
            val atMost = MeasureSpec.makeMeasureSpec(inner, MeasureSpec.AT_MOST)
            val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            content.measure(free, free)
            if (content.measuredWidth > inner) content.measure(atMost, free)
            label.measure(atMost, free)
            val h = if (stacked(inner)) label.measuredHeight + gap + content.measuredHeight
                else maxOf(label.measuredHeight, content.measuredHeight)
            setMeasuredDimension(width, h + paddingTop + paddingBottom)
        }

        private fun stacked(inner: Int) = label.measuredWidth + gap + content.measuredWidth > inner

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val inner = width - paddingLeft - paddingRight
            fun place(v: View, x: Int, y: Int) = v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
            if (stacked(inner)) {
                place(label, paddingLeft, paddingTop)
                place(content, paddingLeft, paddingTop + label.measuredHeight + gap)
            } else {
                val h = height - paddingTop - paddingBottom
                place(label, paddingLeft, paddingTop + (h - label.measuredHeight) / 2)
                place(content, width - paddingRight - content.measuredWidth, paddingTop + (h - content.measuredHeight) / 2)
            }
        }
    }

    /** Chips in the same style as the title toggle: the chosen one white with a white outline. */
    private fun segmentedRow(ctx: Context, seg: Segmented): View {
        val label = TextView(ctx).apply { text = seg.label; setTextColor(MUTED); font(ctx, 12f) }
        val chipRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val chips = seg.options.mapIndexed { i, option ->
            TextView(ctx).apply {
                text = option; font(ctx, 12f); gravity = Gravity.CENTER; maxLines = 1
                setPadding(dp(ctx, 8), dp(ctx, 5), dp(ctx, 8), dp(ctx, 5))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { if (i > 0) marginStart = dp(ctx, 8) }
                isClickable = true; isFocusable = true
            }
        }
        fun paint() {
            val selected = seg.selected()
            chips.forEachIndexed { i, chip ->
                val on = i == selected
                chip.typeface = tf(ctx)
                chip.setTextColor(if (on) Theme.fg else MUTED)
                chip.background = RippleDrawable(ColorStateList.valueOf(PRESS),
                    GradientDrawable().apply { setColor(BG); setStroke(dp(ctx, 1), if (on) Theme.fg else DIVIDER) }, null)
                chip.contentDescription = "${seg.label} ${seg.options[i]}${if (on) ", selected" else ""}"
            }
        }
        chips.forEachIndexed { i, chip ->
            chip.setOnClickListener { seg.onSelect(i); refont(ctx, chip.rootView); paint() }
            chipRow.addView(chip)
        }
        paint()
        return LabelledRow(ctx, label, chipRow, dp(ctx, 8)).apply { setPadding(dp(ctx, 20), dp(ctx, 12), dp(ctx, 20), dp(ctx, 12)) }
    }

    /**
     * List or grid, with a columns slider that appears once grid is picked. Picking list closes the
     * dialog; with grid it stays open so the size can be set. Every change is passed on straight away.
     */
    /** List, names-only list or grid; picking grid reveals a columns slider. */
    fun gridPicker(ctx: Context, title: String, isGrid: Boolean, icons: Boolean, columns: Int, min: Int, max: Int,
                   onChange: (grid: Boolean, icons: Boolean, columns: Int) -> Unit) {
        val dialog = newDialog(ctx)
        val root = frame(ctx)
        root.addView(title(ctx, title)); root.addView(divider(ctx))
        var grid = isGrid
        var withIcons = icons || isGrid
        var cols = columns.coerceIn(min, max)

        val sizeLabel = TextView(ctx).apply {
            setTextColor(MUTED); font(ctx, 12f)
            setPadding(dp(ctx, 20), dp(ctx, 14), dp(ctx, 20), dp(ctx, 4))
        }
        fun showSize() { sizeLabel.text = str(R.string.columns, cols) }
        val sizeSection = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(sizeLabel)
            addView(SeekBar(ctx).apply {
                this.max = max - min; progress = cols - min
                setPadding(dp(ctx, 24), dp(ctx, 8), dp(ctx, 24), dp(ctx, 16))
                progressTintList = ColorStateList.valueOf(Theme.fg)
                progressBackgroundTintList = ColorStateList.valueOf(MUTED)
                thumbTintList = ColorStateList.valueOf(Theme.fg)
                contentDescription = "columns"
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                        cols = value + min; showSize(); onChange(true, true, cols)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            })
        }

        lateinit var listRow: LinearLayout
        lateinit var namesRow: LinearLayout
        lateinit var gridRow: LinearLayout
        fun paint() {
            for ((r, on) in listOf(listRow to (!grid && withIcons), namesRow to (!grid && !withIcons), gridRow to grid)) {
                (r.getChildAt(0) as android.widget.ImageView).apply {
                    setImageResource(if (on) R.drawable.ic_radio_on else R.drawable.ic_radio_off)
                    imageTintList = ColorStateList.valueOf(if (on) Theme.fg else MUTED)
                }
                (r.getChildAt(1) as TextView).setTextColor(if (on) Theme.fg else OPTION)
            }
            sizeSection.visibility = if (grid) View.VISIBLE else View.GONE
            showSize()
        }
        listRow = row(ctx, R.drawable.ic_radio_off, MUTED, "list", OPTION) {
            grid = false; withIcons = true; onChange(false, true, cols); dialog.dismiss()
        }
        namesRow = row(ctx, R.drawable.ic_radio_off, MUTED, "list - without icons", OPTION) {
            grid = false; withIcons = false; onChange(false, false, cols); dialog.dismiss()
        }
        gridRow = row(ctx, R.drawable.ic_radio_off, MUTED, "grid", OPTION) {
            grid = true; withIcons = true; onChange(true, true, cols); paint()
        }
        root.addView(list(ctx, listOf(listRow, namesRow, gridRow)))
        root.addView(sizeSection)
        root.addView(divider(ctx))
        root.addView(buttonRow(ctx, listOf("done" to { dialog.dismiss() })))
        paint()
        show(dialog, root, 300)
    }

    private fun divider(ctx: Context) = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1))
        setBackgroundColor(DIVIDER)
    }

    private fun buttonRow(ctx: Context, buttons: List<Pair<String, () -> Unit>>) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        buttons.forEachIndexed { i, (label, action) ->
            if (i > 0) addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(ctx, 1), ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(DIVIDER)
            })
            // Three buttons share the width, so they get less side padding to keep labels on one line
            val side = dp(ctx, if (buttons.size > 2) 6 else 16)
            // A label ending in ↗ opens a website: the arrow is drawn as an icon, since fonts draw it tiny
            val external = label.endsWith("↗")
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                setPadding(side, dp(ctx, 14), side, dp(ctx, 14))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(ctx).apply {
                    text = label.removeSuffix("↗").trimEnd(); setTextColor(OPTION); font(ctx, 12f); gravity = Gravity.CENTER
                })
                if (external) addView(android.widget.ImageView(ctx).apply {
                    setImageResource(R.drawable.ic_external)
                    imageTintList = ColorStateList.valueOf(OPTION)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    layoutParams = LinearLayout.LayoutParams(dp(ctx, 14), dp(ctx, 14)).apply { marginStart = dp(ctx, 6) }
                })
                if (external) contentDescription = label.removeSuffix("↗").trimEnd() + ", opens a website"
                pressable(this, action)
            })
        }
    }

    private fun pressable(v: View, onClick: () -> Unit) {
        v.isClickable = true; v.isFocusable = true
        v.background = RippleDrawable(ColorStateList.valueOf(PRESS), null, ColorDrawable(Theme.fg))
        v.setOnClickListener { onClick() }
    }
}
