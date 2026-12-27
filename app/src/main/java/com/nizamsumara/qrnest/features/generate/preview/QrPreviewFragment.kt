package com.nizamsumara.qrnest.features.generate.preview

import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.features.generate.input.InputFormViewModel
import com.nizamsumara.qrnest.features.history.HISTORY_EDIT
import com.nizamsumara.qrnest.qr.customization.QrDesign
import com.nizamsumara.qrnest.qr.customization.QrDesignRenderer
import com.nizamsumara.qrnest.qr.customization.RenderedQr
import com.nizamsumara.qrnest.qr.generator.QrGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class QrPreviewFragment : QrExportFragment(R.layout.fragment_qr_preview) {
    private val historyEdit get() = arguments?.getBoolean(HISTORY_EDIT) == true
    private val draft: InputFormViewModel
        get() = ViewModelProvider(findNavController().getBackStackEntry(
            if (historyEdit) R.id.history_edit_form else R.id.choose_qr_type_fragment,
        ))
            .get(InputFormViewModel::class.java)

    override fun exportImage(): (() -> Bitmap)? {
        val qr = draft.preview ?: return null
        val styled = qr.design.rendered
        if (styled != null) return if (styled.readable) ({ styled.bitmap }) else null
        if (qr.design.design != QrDesign()) return null
        return { QrGenerator.render(qr.matrix, QrImageFiles.IMAGE_SIZE) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val nav = findNavController()
        view.findViewById<View>(R.id.preview_back).setOnClickListener { nav.popBackStack() }
        val customize = view.findViewById<View>(R.id.preview_customize)
        customize.setOnClickListener {
            val previewDestination = if (historyEdit) R.id.history_edit_preview else R.id.qr_preview_fragment
            if (nav.currentDestination?.id == previewDestination) {
                nav.navigate(if (historyEdit) R.id.action_history_preview_to_studio else R.id.action_preview_to_design_studio)
            }
        }
        val qr = draft.preview
        val card = view.findViewById<View>(R.id.preview_card)
        val download = view.findViewById<View>(R.id.preview_download)
        val share = view.findViewById<View>(R.id.preview_share)
        if (qr == null) {
            view.findViewById<TextView>(R.id.preview_title).setText(R.string.preview_unavailable)
            view.findViewById<TextView>(R.id.preview_subtitle).setText(R.string.preview_regenerate)
            card.isVisible = false
            download.isVisible = false
            share.isVisible = false
            customize.isVisible = false
            return
        }

        val type = getString(R.string.form_type_badge, getString(qr.type.labelRes))
        if (qr.historyId == null && savedInstanceState == null) {
            Snackbar.make(
                view, R.string.history_auto_save_failed, Snackbar.LENGTH_LONG,
            ).setAnchorView(requireActivity().findViewById(R.id.bottom_navigation_container)).show()
        }
        view.findViewById<TextView>(R.id.preview_type).text = type
        val image = view.findViewById<ImageView>(R.id.preview_image)
        image.contentDescription = type
        val subtitle = view.findViewById<TextView>(R.id.preview_subtitle)
        val readyMessage = if (historyEdit) R.string.history_edit_preview_hint else R.string.preview_subtitle
        subtitle.setText(readyMessage)
        bindExportActions(download, share)

        fun displayStyled(rendered: RenderedQr) {
            image.scaleType = ImageView.ScaleType.FIT_CENTER
            image.setImageBitmap(rendered.bitmap)
            setExportAvailable(rendered.readable)
            subtitle.setText(if (rendered.readable) readyMessage else R.string.studio_unreadable)
        }

        val styled = qr.design.rendered
        val snapshot = qr.design.design
        if (styled != null) {
            displayStyled(styled)
        } else if (snapshot == QrDesign()) {
            image.doOnLayout {
                image.setImageBitmap(QrGenerator.render(qr.matrix, minOf(image.width, image.height)))
            }
            setExportAvailable(true)
        } else {
            subtitle.setText(R.string.studio_checking)
            viewLifecycleOwner.lifecycleScope.launch {
                val rendered = withContext(Dispatchers.Default) {
                    QrDesignRenderer.render(qr.matrix, qr.payload, snapshot)
                }
                if (qr.design.design == snapshot) {
                    qr.design.rendered = rendered
                    displayStyled(rendered)
                }
            }
        }
    }
}
