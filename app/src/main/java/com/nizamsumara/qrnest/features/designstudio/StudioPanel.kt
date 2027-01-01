package com.nizamsumara.qrnest.features.designstudio

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.toColorInt
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder

import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.qr.customization.GradientDirection
import com.nizamsumara.qrnest.qr.customization.LogoBacking
import com.nizamsumara.qrnest.qr.customization.MAX_LOGO_PERCENT
import com.nizamsumara.qrnest.qr.customization.MIN_LOGO_PERCENT
import com.nizamsumara.qrnest.qr.customization.QrDesign
import com.nizamsumara.qrnest.qr.customization.QrDesignRenderer
import com.nizamsumara.qrnest.qr.customization.QrPattern
import java.util.Locale

internal enum class StudioTool(val label: Int, val icon: Int) {
    PATTERNS(R.string.studio_patterns, R.drawable.ic_studio_patterns),
    COLORS(R.string.studio_colors, R.drawable.ic_studio_colors),
    GRADIENT(R.string.studio_gradient, R.drawable.ic_studio_gradient),
    LOGO(R.string.studio_logo, R.drawable.ic_studio_logo),
    RESET(R.string.studio_reset, R.drawable.ic_studio_reset),
}

internal class StudioPanel(
    private val root: LinearLayout,
    private val design: () -> QrDesign,
    private val change: (QrDesign, Boolean) -> Unit,
    private val sliderChange: (QrDesign) -> Unit,
    private val sliderEnd: (QrDesign) -> Unit,
    private val loadLogo: (Int) -> Unit,
    private val selectPattern: (QrPattern) -> Unit,
    private val uploadLogo: () -> Unit,
) {
    private val context = root.context
    private val navy = context.getColor(R.color.brand_midnight_navy)
    private val ivory = context.getColor(R.color.brand_warm_ivory)
    private val gold = context.getColor(R.color.brand_champagne_gold)
    private val border = context.getColor(R.color.brand_standard_border)
    private val labelFont = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.manrope_600)

    private var currentTool: StudioTool? = null

    fun show(tool: StudioTool) {
        val scrollPositions = if (currentTool == tool) {
            (0 until root.childCount).mapNotNull { root.getChildAt(it) as? HorizontalScrollView }.map { it.scrollX }
        } else {
            emptyList()
        }
        currentTool = tool
        root.removeAllViews()
        heading(context.getString(tool.label), 16f)
        when (tool) {
            StudioTool.PATTERNS -> patterns()
            StudioTool.COLORS -> colors()
            StudioTool.GRADIENT -> gradient()
            StudioTool.LOGO -> logo()
            StudioTool.RESET -> Unit
        }
        (0 until root.childCount).mapNotNull { root.getChildAt(it) as? HorizontalScrollView }
            .zip(scrollPositions).forEach { (row, x) -> row.post { row.scrollTo(x, 0) } }
    }

    private fun patterns() {
        val labels = listOf(
            R.string.studio_classic, R.string.studio_rounded, R.string.studio_dots, R.string.studio_diamond,
            R.string.studio_soft_square, R.string.studio_hexagon, R.string.studio_plus,
            R.string.studio_horizontal_pill, R.string.studio_vertical_pill,
        )
        for (patterns in QrPattern.entries.chunked(3)) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            root.addView(row, LinearLayout.LayoutParams(-1, -2))
            for (pattern in patterns) {
                option(row, context.getString(labels[pattern.ordinal]), pattern == design().pattern) {
                    selectPattern(pattern)
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }
                    minHeight = dp(78)
                    minimumWidth = 0
                    setPadding(dp(4), paddingTop, dp(4), paddingBottom)
                    maxLines = 2
                    icon = patternIcon(pattern).toDrawable(context.resources)
                    iconGravity = MaterialButton.ICON_GRAVITY_TEXT_TOP
                    iconSize = dp(28)
                    iconTint = null
                }
            }
        }
    }

    private fun colors() {
        palette(R.string.studio_foreground, StudioPresets.foreground, design().foreground) {
            change(design().copy(foreground = it), true)
        }
        hex(R.string.studio_foreground, design().foreground) { change(design().copy(foreground = it), false) }
        opacity(R.string.studio_foreground, design().foregroundOpacity) { design().copy(foregroundOpacity = it) }
        palette(R.string.studio_background, StudioPresets.background, design().background) {
            change(design().copy(background = it), true)
        }
        hex(R.string.studio_background, design().background) { change(design().copy(background = it), false) }
        opacity(R.string.studio_background, design().backgroundOpacity) { design().copy(backgroundOpacity = it) }
    }

    private fun gradient() {
        val initial = design().gradient
        root.addView(MaterialSwitch(context).apply {
            setText(R.string.studio_enable_gradient)
            typeface = labelFont
            minHeight = dp(48)
            isChecked = initial.enabled
            setOnCheckedChangeListener { _, enabled ->
                change(design().copy(gradient = design().gradient.copy(enabled = enabled)), false)
            }
        })
        val presets = scrollingRow()
        StudioPresets.gradients.forEach { (label, template) ->
            option(presets, context.getString(label), initial.enabled &&
                initial.start == template.start && initial.end == template.end) {
                change(design().copy(gradient = template), true)
            }.apply {
                icon = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(template.start, template.end))
                    .apply { cornerRadius = dp(4).toFloat() }
                iconGravity = MaterialButton.ICON_GRAVITY_TEXT_TOP
                iconSize = dp(28)
                iconTint = null
            }
        }
        hex(R.string.studio_start_color, initial.start) {
            change(design().copy(gradient = design().gradient.copy(start = it)), false)
        }
        hex(R.string.studio_end_color, initial.end) {
            change(design().copy(gradient = design().gradient.copy(end = it)), false)
        }
        heading(context.getString(R.string.studio_direction))
        val names = listOf(R.string.studio_horizontal, R.string.studio_vertical,
            R.string.studio_down_diagonal, R.string.studio_up_diagonal)
        val directions = scrollingRow()
        GradientDirection.entries.forEach { direction ->
            option(directions, context.getString(names[direction.ordinal]), initial.direction == direction) {
                change(design().copy(gradient = design().gradient.copy(direction = direction)), true)
            }
        }
        opacity(R.string.studio_gradient, initial.opacity) {
            design().copy(gradient = design().gradient.copy(opacity = it))
        }
    }

    private fun logo() {
        heading(context.getString(R.string.studio_official_logos))
        val samples = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(samples, LinearLayout.LayoutParams(-1, -2))
        StudioPresets.logos.forEach { (label, asset) ->
            option(samples, context.getString(label), design().logoSample == asset) { loadLogo(asset) }.apply {
                layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }
                maxLines = 2
                minimumWidth = 0
                minHeight = dp(80)
                setPadding(dp(4), paddingTop, dp(4), paddingBottom)
                setIconResource(asset)
                iconTint = null
                iconSize = dp(32)
                iconGravity = MaterialButton.ICON_GRAVITY_TEXT_TOP
            }
        }
        val actions = scrollingRow()
        option(actions, context.getString(R.string.studio_upload), action = uploadLogo)
        option(actions, context.getString(R.string.studio_remove_logo)) {
            change(design().copy(logo = null, logoSample = null), true)
        }.isEnabled = design().logo != null
        val zoomLabel = context.getString(R.string.studio_logo_zoom)
        fun zoomText(percent: Float) = "$zoomLabel · ${context.getString(R.string.studio_logo_percent, percent)}"
        val zoomValue = heading(zoomText(design().logoPercent))
        designSlider(zoomLabel, design().logoPercent, MIN_LOGO_PERCENT, MAX_LOGO_PERCENT, 0f) {
            zoomValue.text = zoomText(it)
            design().copy(logoPercent = it)
        }.apply {
            isEnabled = design().logo != null
            thumbTintList = ColorStateList.valueOf(navy)
            trackActiveTintList = ColorStateList.valueOf(gold)
            trackInactiveTintList = ColorStateList.valueOf(border)
            haloTintList = ColorStateList.valueOf(gold and 0x33FFFFFF)
            isTickVisible = false
            setLabelFormatter { context.getString(R.string.studio_logo_percent, it) }
        }
        heading(context.getString(R.string.studio_backing))
        val backings = scrollingRow()
        val backingLabels = listOf(R.string.studio_none, R.string.studio_circle, R.string.studio_rounded_square)
        LogoBacking.entries.forEach { backing ->
            option(backings, context.getString(backingLabels[backing.ordinal]), design().logoBacking == backing) {
                change(design().copy(logoBacking = backing), true)
            }
        }
    }

    private fun palette(title: Int, colors: List<Int>, current: Int, action: (Int) -> Unit) {
        heading(context.getString(title))
        val row = scrollingRow()
        colors.forEach { color ->
            val button = option(row, "", current == color) { action(color) }
            button.minimumWidth = dp(48)
            button.backgroundTintList = ColorStateList.valueOf(color)
            button.strokeColor = ColorStateList.valueOf(if (current == color) gold else border)
            button.strokeWidth = dp(if (current == color) 3 else 1)
            button.contentDescription = context.getString(R.string.studio_color_label, formatColor(color))
        }
    }

    private fun hex(label: Int, initial: Int, action: (Int) -> Unit) {
        val frame = TextInputLayout(context, null, com.google.android.material.R.attr.textInputOutlinedStyle)
        frame.hint = "${context.getString(label)} · ${context.getString(R.string.studio_hex)}"
        frame.boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
        val input = TextInputEditText(frame.context).apply {
            typeface = labelFont
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            keyListener = DigitsKeyListener.getInstance("#0123456789abcdefABCDEF")
            setText(formatColor(initial))
        }
        val hexPattern = Regex("#?[0-9a-fA-F]{6}")
        input.doAfterTextChanged {
            val value = it?.toString().orEmpty()
            if (hexPattern.matches(value)) {
                frame.error = null
                action(("#" + value.removePrefix("#")).toColorInt())
            } else if (frame.error != null) {
                frame.error = context.getString(R.string.studio_hex_error)
            }
        }
        input.setOnFocusChangeListener { _, focused ->
            if (!focused && !hexPattern.matches(input.text?.toString().orEmpty())) {
                frame.error = context.getString(R.string.studio_hex_error)
            }
        }
        frame.endIconMode = TextInputLayout.END_ICON_CUSTOM
        frame.setEndIconDrawable(R.drawable.ic_studio_colors)
        frame.setEndIconContentDescription(R.string.studio_custom_color)
        frame.setEndIconOnClickListener {
            val current = input.text?.toString()?.takeIf(hexPattern::matches)
                ?.let { ("#" + it.removePrefix("#")).toColorInt() } ?: initial
            showColorPicker(current) { color -> input.setText(formatColor(color)) }
        }
        frame.addView(input, LinearLayout.LayoutParams(-1, -2))
        root.addView(frame, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun showColorPicker(initial: Int, pick: (Int) -> Unit) {
        val hsv = FloatArray(3)
        Color.colorToHSV(initial, hsv)
        val knobs = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
        }
        val swatch = TextView(context).apply {
            gravity = android.view.Gravity.CENTER
            minHeight = dp(48)
            typeface = labelFont
        }
        knobs.addView(swatch, LinearLayout.LayoutParams(-1, -2))

        fun updateSwatch() {
            val color = Color.HSVToColor(hsv)
            swatch.setBackgroundColor(color)
            swatch.setTextColor(if (Color.luminance(color) > .35f) Color.BLACK else Color.WHITE)
            swatch.text = formatColor(color)
        }

        val labels = listOf(R.string.studio_hue, R.string.studio_saturation, R.string.studio_brightness)
        for ((index, label) in labels.withIndex()) {
            knobs.addView(TextView(context).apply {
                setText(label)
                typeface = labelFont
                setPadding(0, dp(4), 0, 0)
            })
            if (index == 0) {
                knobs.addView(View(context).apply {
                    background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED))
                }, LinearLayout.LayoutParams(-1, dp(6)))
            }
            knobs.addView(Slider(context).apply {
                valueFrom = 0f
                valueTo = if (index == 0) 360f else 100f
                value = if (index == 0) hsv[index] else hsv[index] * 100f
                contentDescription = context.getString(label)
                addOnChangeListener { _, value, _ ->
                    hsv[index] = if (index == 0) value % 360f else value / 100f
                    updateSwatch()
                }
            })
        }
        updateSwatch()
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.studio_custom_color)
            .setView(knobs)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.studio_use_color) { _, _ -> pick(Color.HSVToColor(hsv)) }
            .show()
    }

    private fun opacity(label: Int, initial: Int, update: (Int) -> QrDesign) {
        val name = context.getString(R.string.studio_opacity, context.getString(label))
        heading(name)
        designSlider(name, initial.toFloat(), 0f, 100f, 1f) { update(it.toInt()) }
    }

    private fun designSlider(
        label: String, initial: Float, minimum: Float, maximum: Float, step: Float, update: (Float) -> QrDesign,
    ): Slider {
        var baseline: QrDesign? = null
        val slider = Slider(context).apply {
            valueFrom = minimum
            valueTo = maximum
            stepSize = step
            value = initial
            contentDescription = label
            addOnChangeListener { _, value, fromUser ->
                if (fromUser) {
                    val next = update(value)
                    if (baseline == null) change(next, false) else sliderChange(next)
                }
            }
            addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) { baseline = design() }
                override fun onStopTrackingTouch(slider: Slider) {
                    baseline?.let(sliderEnd)
                    baseline = null
                }
            })
        }
        root.addView(slider)
        return slider
    }

    private fun heading(label: String, size: Float = 13f): TextView {
        val title = TextView(context).apply {
            text = label
            textSize = size
            typeface = labelFont
            setTextColor(navy)
            setPadding(0, dp(6), 0, dp(4))
        }
        root.addView(title)
        return title
    }

    private fun scrollingRow(): LinearLayout {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }, LinearLayout.LayoutParams(-1, -2))
        return row
    }

    private fun option(row: LinearLayout, label: String, selected: Boolean = false, action: () -> Unit): MaterialButton {
        val button = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = label
            typeface = labelFont
            textSize = 12f
            isAllCaps = false
            minHeight = dp(48)
            cornerRadius = dp(12)
            backgroundTintList = ColorStateList.valueOf(if (selected) navy else ivory)
            setTextColor(if (selected) Color.WHITE else navy)
            isSelected = selected
            strokeColor = ColorStateList.valueOf(if (selected) gold else border)
            strokeWidth = dp(1)
            setOnClickListener { action() }
        }
        row.addView(button, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        return button
    }

    private fun patternIcon(pattern: QrPattern): Bitmap {
        val size = dp(28)
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navy }
        val step = size / 4f
        val path = Path()
        for ((column, row) in listOf(0 to 0, 2 to 0, 0 to 1, 1 to 1, 2 to 2, 0 to 2)) {
            val x = step * (column + .58f)
            val y = step * (row + .58f)
            QrDesignRenderer.drawModule(canvas, pattern, x, y, step * .84f, paint, path)
        }
        return bitmap
    }

    private fun formatColor(color: Int): String = String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density + .5f).toInt()
}
