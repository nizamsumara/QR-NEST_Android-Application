package com.nizamsumara.qrnest.features.generate.preview

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.nizamsumara.qrnest.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

abstract class QrExportFragment(layout: Int) : Fragment(layout) {
    private var exportAvailable = false
    private var busy = false
    private var download: View? = null
    private var share: View? = null

    // The factory captures the approved image at click time and can run off the UI thread.
    protected abstract fun exportImage(): (() -> Bitmap)?

    private val createDocument = registerForActivityResult(
        ActivityResultContracts.CreateDocument(QrImageFiles.MIME_TYPE),
    ) { uri ->
        if (uri != null) {
            val image = exportImage()
            if (image == null) {
                showMessage(R.string.preview_download_failed)
            } else {
                val context = requireContext().applicationContext
                runImageAction(R.string.preview_download_failed) {
                    withContext(Dispatchers.IO) { QrImageFiles.writeToDocument(context, uri, image) }
                    showMessage(R.string.preview_download_success)
                }
            }
        }
    }

    protected fun bindExportActions(download: View, share: View) {
        this.download = download
        this.share = share
        setExportAvailable(false)
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) { QrImageFiles.deleteExpiredShares(context) }
        download.setOnClickListener {
            val image = exportImage() ?: return@setOnClickListener
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runImageAction(R.string.preview_download_failed) {
                    withContext(Dispatchers.IO) { QrImageFiles.saveToGallery(context, image) }
                    showMessage(R.string.preview_download_success)
                }
            } else {
                try {
                    createDocument.launch(QrImageFiles.fileName())
                } catch (_: ActivityNotFoundException) {
                    showMessage(R.string.preview_download_failed)
                }
            }
        }
        share.setOnClickListener {
            val image = exportImage() ?: return@setOnClickListener
            runImageAction(R.string.preview_share_failed) {
                val uri = withContext(Dispatchers.IO) { QrImageFiles.createShare(context, image) }
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = QrImageFiles.MIME_TYPE
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newUri(context.contentResolver, "QR code", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(send, getString(R.string.preview_share_title)))
            }
        }
    }

    protected fun setExportAvailable(available: Boolean) {
        exportAvailable = available
        download?.isEnabled = available && !busy
        share?.isEnabled = available && !busy
    }

    protected fun showMessage(message: Int) {
        val root = view ?: return
        val banner = Snackbar.make(root, message, Snackbar.LENGTH_LONG)
        val anchor = requireActivity().findViewById<View>(R.id.bottom_navigation_container)
        if (anchor.isShown) banner.anchorView = anchor
        banner.show()
    }

    private fun runImageAction(errorMessage: Int, action: suspend () -> Unit) {
        if (view == null || busy) return
        busy = true
        setExportAvailable(exportAvailable)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showMessage(errorMessage)
            } finally {
                busy = false
                setExportAvailable(exportAvailable)
            }
        }
    }

    override fun onDestroyView() {
        download = null
        share = null
        super.onDestroyView()
    }
}
