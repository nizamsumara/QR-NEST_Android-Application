package com.nizamsumara.qrnest.features.designstudio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.addCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.data.history.HistoryRepository
import com.nizamsumara.qrnest.features.generate.input.GeneratedQr
import com.nizamsumara.qrnest.features.generate.input.InputFormViewModel
import com.nizamsumara.qrnest.features.generate.preview.QrExportFragment
import com.nizamsumara.qrnest.features.history.HISTORY_EDIT
import com.nizamsumara.qrnest.features.history.HistorySaveResult
import com.nizamsumara.qrnest.features.history.NewQrHistoryAutosave
import com.nizamsumara.qrnest.features.history.save
import com.nizamsumara.qrnest.qr.customization.QrDesign
import com.nizamsumara.qrnest.qr.customization.LOGO_PIXELS
import com.nizamsumara.qrnest.qr.customization.decodeBundledQrLogo
import com.nizamsumara.qrnest.qr.customization.logoSampleSize
import com.nizamsumara.qrnest.qr.customization.QrDesignRenderer
import com.nizamsumara.qrnest.qr.customization.QrDesignSession
import com.nizamsumara.qrnest.qr.customization.QrPattern
import com.nizamsumara.qrnest.qr.customization.RenderedQr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DesignStudioFragment : QrExportFragment(R.layout.fragment_design_studio) {
    private var qr: GeneratedQr? = null
    private var panel: StudioPanel? = null
    private var selected = StudioTool.PATTERNS
    private var renderJob: Job? = null
    private var logoJob: Job? = null
    private var autosave: NewQrHistoryAutosave? = null

    private val imagePicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && view != null) {
            val resolver = requireContext().contentResolver
            loadLogo(null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                        val width = info.size.width
                        val height = info.size.height
                        val scale = minOf(1f, LOGO_PIXELS.toFloat() / maxOf(width, height))
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.setTargetSize((width * scale).toInt().coerceAtLeast(1),
                            (height * scale).toInt().coerceAtLeast(1))
                    }
                } else {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = logoSampleSize(bounds.outWidth, bounds.outHeight)
                    }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                }
            }
        }
    }

    override fun exportImage(): (() -> Bitmap)? {
        val rendered = qr?.design?.rendered?.takeIf { it.readable } ?: return null
        return { rendered.bitmap }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val nav = findNavController()
        view.findViewById<View>(R.id.studio_back).setOnClickListener { nav.popBackStack() }
        bindExportActions(view.findViewById(R.id.studio_download), view.findViewById(R.id.studio_share))
        val editing = arguments?.getBoolean(HISTORY_EDIT) == true
        val entry = nav.getBackStackEntry(if (editing) R.id.history_edit_form else R.id.choose_qr_type_fragment)
        val draft = ViewModelProvider(entry).get(InputFormViewModel::class.java)
        val currentQr = draft.preview?.let {
            if (editing) it.copy(design = QrDesignSession(it.design.design)) else it
        }
        qr = currentQr

        if (currentQr == null) {
            status(R.string.studio_unavailable, R.color.form_validation_error)
            view.findViewById<View>(R.id.studio_undo).isEnabled = false
            view.findViewById<View>(R.id.studio_redo).isEnabled = false
            view.findViewById<View>(R.id.studio_randomize).isEnabled = false
            view.findViewById<View>(R.id.studio_recenter).isEnabled = false
            return
        }

        val session = currentQr.design
        if (editing) {
            bindHistorySave(view, currentQr)
        } else {
            val app = requireContext().applicationContext
            draft.autosaveFor(currentQr) { HistoryRepository.open(app) }?.let { saver ->
                autosave = saver
                bindAutosave(view, draft, currentQr, saver)
            }
        }
        panel = StudioPanel(
            view.findViewById(R.id.studio_panel),
            { session.design },
            { next, rebuild ->
                val changed = next != session.design
                session.apply(next)
                if (changed) {
                    if (rebuild) panel?.show(selected)
                    refresh()
                }
            },
            { next ->
                session.previewChange(next)
                refresh(debounce = true)
            },
            { before ->
                session.finishChange(before)
                refresh()
            },
            ::loadSample,
            ::selectPattern,
            {
                try {
                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (_: Exception) {
                    showMessage(R.string.studio_logo_load_failed)
                }
            },
        )

        view.findViewById<View>(R.id.studio_undo).setOnClickListener {
            session.undo()
            panel?.show(selected)
            refresh()
        }
        view.findViewById<View>(R.id.studio_redo).setOnClickListener {
            session.redo()
            panel?.show(selected)
            refresh()
        }
        view.findViewById<View>(R.id.studio_recenter).setOnClickListener {
            session.recenter()
            positionImage()
        }
        view.findViewById<View>(R.id.studio_randomize).setOnClickListener { randomize(currentQr) }
        bindPan(view.findViewById(R.id.studio_canvas))
        positionImage()
        showTools()
        refresh()
    }

    private fun bindAutosave(
        view: View,
        draft: InputFormViewModel,
        current: GeneratedQr,
        saver: NewQrHistoryAutosave,
    ) {
        val nav = findNavController()
        val scope = viewLifecycleOwner.lifecycleScope
        scope.launch {
            saver.hasFailure.collect { failed ->
                if (failed) showMessage(R.string.history_design_auto_save_failed)
            }
        }
        var leaving = false
        fun leave() {
            if (nav.currentDestination?.id != R.id.design_studio_fragment) return
            if (current.design.design != saver.savedDesign) {
                draft.preview = current.copy(design = QrDesignSession(saver.savedDesign))
            }
            nav.popBackStack()
        }
        fun requestBack() {
            if (leaving) return
            leaving = true
            scope.launch {
                logoJob?.join()
                renderJob?.join()
                saver.submit(current.design.design, current.design.rendered?.readable)
                saver.awaitPending()
                if (saver.hasFailure.value) {
                    MaterialAlertDialogBuilder(requireContext())
                        .setMessage(R.string.history_design_auto_save_failed)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.history_leave_without_saving) { _, _ -> leave() }
                        .setOnDismissListener { leaving = false }
                        .show()
                } else {
                    leave()
                    leaving = false
                }
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) { requestBack() }
        view.findViewById<View>(R.id.studio_back).setOnClickListener { requestBack() }
    }

    private fun bindHistorySave(view: View, current: GeneratedQr) {
        val edit = current.historyEdit ?: return
        val nav = findNavController()
        val app = requireContext().applicationContext
        val save = view.findViewById<View>(R.id.studio_save_history)
        val pendingBack = requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, false) {}
        save.isVisible = true
        save.isEnabled = true
        view.findViewById<View>(R.id.studio_back).setOnClickListener {
            if (!pendingBack.isEnabled) nav.popBackStack()
        }
        fun commit(appearance: QrDesign, removeUnavailableLogo: Boolean = false) {
            if (pendingBack.isEnabled) return
            save.isEnabled = false
            pendingBack.isEnabled = true
            viewLifecycleOwner.lifecycleScope.launch {
                val result = withContext(Dispatchers.IO + NonCancellable) {
                    try {
                        edit.save(HistoryRepository.open(app), current.matrix, current.payload, appearance, removeUnavailableLogo)
                    } catch (_: Exception) {
                        HistorySaveResult.FAILED
                    }
                }
                pendingBack.isEnabled = false
                save.isEnabled = true
                when (result) {
                    HistorySaveResult.SAVED -> nav.popBackStack(R.id.history_details_fragment, false)
                    HistorySaveResult.UNREADABLE -> showMessage(R.string.history_save_unreadable)
                    HistorySaveResult.FAILED -> showMessage(R.string.history_edit_failed)
                }
            }
        }
        if (edit.logoUnavailable) showMessage(R.string.history_logo_unavailable)
        save.setOnClickListener {
            val appearance = current.design.design
            if (edit.logoUnavailable && appearance.logo == null) {
                MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.history_logo_unavailable)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.history_save_without_logo) { _, _ -> commit(appearance, true) }
                    .show()
            } else {
                commit(appearance)
            }
        }
    }

    private fun refresh(debounce: Boolean = false) {
        val current = qr ?: return
        val session = current.design
        val snapshot = session.design
        renderJob?.cancel()
        updateHistoryButtons()
        val cached = session.rendered
        if (!debounce) autosave?.submit(snapshot, cached?.readable)
        if (cached != null) {
            display(cached)
            return
        }
        setExportAvailable(false)
        status(R.string.studio_checking, R.color.brand_secondary_text)
        renderJob = viewLifecycleOwner.lifecycleScope.launch {
            if (debounce) delay(80)
            val rendered = withContext(Dispatchers.Default) {
                QrDesignRenderer.render(current.matrix, current.payload, snapshot)
            }
            if (session.design == snapshot) {
                session.rendered = rendered
                display(rendered)
            }
        }
    }

    private fun selectPattern(pattern: QrPattern) {
        val current = qr ?: return
        val session = current.design
        val previous = session.design
        if (pattern == previous.pattern) return
        val candidate = previous.copy(pattern = pattern)
        renderJob?.cancel()
        setExportAvailable(false)
        status(R.string.studio_checking, R.color.brand_secondary_text)
        renderJob = viewLifecycleOwner.lifecycleScope.launch {
            val rendered = withContext(Dispatchers.Default) {
                QrDesignRenderer.render(current.matrix, current.payload, candidate)
            }
            if (session.design != previous) return@launch
            if (rendered.readable) {
                session.apply(candidate)
                session.rendered = rendered
                autosave?.submit(candidate, readable = true)
                panel?.show(selected)
                updateHistoryButtons()
                display(rendered)
            } else {
                rendered.bitmap.recycle()
                refresh()
                showMessage(R.string.studio_pattern_rejected)
            }
        }
    }

    private fun randomize(current: GeneratedQr) {
        renderJob?.cancel()
        setExportAvailable(false)
        status(R.string.studio_checking, R.color.brand_secondary_text)
        val session = current.design
        val start = session.design
        renderJob = viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.Default) {
                val choices = QrPattern.entries.flatMap { pattern ->
                    StudioPresets.foreground.map { color ->
                        start.copy(pattern = pattern, foreground = color, foregroundOpacity = 100,
                            gradient = start.gradient.copy(enabled = false))
                    }
                }.filterNot { it == start }.shuffled()
                choices.firstNotNullOfOrNull { choice ->
                    coroutineContext.ensureActive()
                    val rendered = QrDesignRenderer.render(current.matrix, current.payload, choice)
                    if (rendered.readable) {
                        choice to rendered
                    } else {
                        rendered.bitmap.recycle()
                        null
                    }
                }
            }
            if (result != null && session.design == start) {
                session.apply(result.first)
                session.rendered = result.second
                autosave?.submit(result.first, readable = true)
                panel?.show(selected)
                updateHistoryButtons()
                display(result.second)
            } else {
                refresh()
                showMessage(R.string.studio_randomize_failed)
            }
        }
    }

    private fun display(rendered: RenderedQr) {
        requireView().findViewById<ImageView>(R.id.studio_image).setImageBitmap(rendered.bitmap)
        setExportAvailable(rendered.readable)
        if (rendered.readable) {
            status(R.string.studio_readable, R.color.form_validation_success)
        } else {
            status(R.string.studio_unreadable, R.color.form_validation_error)
        }
    }

    private fun status(message: Int, color: Int) {
        requireView().findViewById<TextView>(R.id.studio_status).apply {
            setText(message)
            setTextColor(context.getColor(color))
        }
    }

    private fun updateHistoryButtons() {
        val session = qr?.design ?: return
        requireView().findViewById<View>(R.id.studio_undo).isEnabled = session.canUndo
        requireView().findViewById<View>(R.id.studio_redo).isEnabled = session.canRedo
    }

    private fun showTools() {
        val tools = requireView().findViewById<LinearLayout>(R.id.studio_tools)
        tools.removeAllViews()
        val context = requireContext()
        val font = ResourcesCompat.getFont(context, R.font.manrope_600)
        for (tool in StudioTool.entries) {
            val button = TextView(context).apply {
                setText(tool.label)
                textSize = 11f
                typeface = font
                gravity = android.view.Gravity.CENTER
                minHeight = (48 * resources.displayMetrics.density).toInt()
                maxLines = 2
                isSelected = tool == selected
                setTextColor(context.getColor(if (isSelected) R.color.brand_midnight_navy else R.color.brand_secondary_text))
                val icon = AppCompatResources.getDrawable(context, tool.icon)?.mutate()
                icon?.setTint(context.getColor(if (isSelected) R.color.brand_champagne_gold else R.color.brand_midnight_navy))
                setCompoundDrawablesRelativeWithIntrinsicBounds(null, icon, null, null)
                val background = android.util.TypedValue()
                context.theme.resolveAttribute(android.R.attr.selectableItemBackground, background, true)
                setBackgroundResource(background.resourceId)
                isFocusable = true
                setOnClickListener {
                    if (tool == StudioTool.RESET) {
                        confirmReset()
                    } else if (selected != tool) {
                        selected = tool
                        showTools()
                    }
                }
            }
            tools.addView(button, LinearLayout.LayoutParams(0, -2, 1f))
        }
        panel?.show(selected)
    }

    private fun confirmReset() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.studio_reset_title)
            .setMessage(R.string.studio_reset_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.studio_reset) { _, _ ->
                qr?.design?.reset()
                positionImage()
                panel?.show(selected)
                refresh()
            }.show()
    }

    private fun bindPan(canvas: View) {
        val session = qr?.design ?: return
        val slop = ViewConfiguration.get(canvas.context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var initialX = 0f
        var initialY = 0f
        var dragged = false
        canvas.setOnTouchListener { target, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    target.parent.requestDisallowInterceptTouchEvent(true)
                    downX = event.x
                    downY = event.y
                    initialX = session.panX
                    initialY = session.panY
                    dragged = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (dragged || maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) > slop) {
                        dragged = true
                        session.panX = (initialX + dx / target.width).coerceIn(-.12f, .12f)
                        session.panY = (initialY + dy / target.height).coerceIn(-.12f, .12f)
                        positionImage()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    target.parent.requestDisallowInterceptTouchEvent(false)
                    if (!dragged && event.actionMasked == MotionEvent.ACTION_UP) target.performClick()
                }
            }
            true
        }
        canvas.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionImage() }
    }

    private fun positionImage() {
        val session = qr?.design ?: return
        val root = view ?: return
        val canvas = root.findViewById<View>(R.id.studio_canvas)
        root.findViewById<ImageView>(R.id.studio_image).apply {
            translationX = canvas.width * session.panX
            translationY = canvas.height * session.panY
        }
    }

    private fun loadSample(asset: Int) {
        val resources = resources
        loadLogo(asset) { decodeBundledQrLogo(resources, asset) }
    }

    private fun loadLogo(asset: Int?, read: () -> Bitmap?) {
        val session = qr?.design ?: return
        logoJob?.cancel()
        logoJob = viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = try {
                withContext(Dispatchers.IO) { read() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (bitmap == null) {
                showMessage(R.string.studio_logo_load_failed)
            } else {
                session.apply(session.design.copy(logo = bitmap, logoSample = asset))
                panel?.show(selected)
                refresh()
            }
        }
    }

    override fun onDestroyView() {
        panel = null
        qr = null
        autosave = null
        super.onDestroyView()
    }

}
