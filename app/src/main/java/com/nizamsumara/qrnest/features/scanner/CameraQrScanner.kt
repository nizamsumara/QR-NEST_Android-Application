package com.nizamsumara.qrnest.features.scanner

import android.content.Context
import android.os.SystemClock
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.nizamsumara.qrnest.qr.scanner.QrScanDecoder
import java.util.concurrent.Executors

internal class CameraQrScanner(
    context: Context,
    private val owner: LifecycleOwner,
    private val previewView: PreviewView,
    private val onFrame: (QrScanDecoder.CameraFrame, Long, CameraScene?) -> Unit,
    private val onControls: (flashAvailable: Boolean, flashOn: Boolean, canSwitch: Boolean) -> Unit,
    private val onCameraError: () -> Unit,
) {
    private val providerFuture = ProcessCameraProvider.getInstance(context.applicationContext)
    private val main = ContextCompat.getMainExecutor(context)
    private val worker = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var analysis: ImageAnalysis? = null
    private var generation = 0
    private var requested = false

    fun start(preferFront: Boolean) {
        if (requested) return
        requested = true
        val token = ++generation
        providerFuture.addListener({
            if (token == generation) {
                try {
                    bind(providerFuture.get(), preferFront, token)
                } catch (_: Exception) {
                    stop()
                    onCameraError()
                }
            }
        }, main)
    }

    private fun bind(cameraProvider: ProcessCameraProvider, preferFront: Boolean, token: Int) {
        provider = cameraProvider
        val rear = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
        val front = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
        check(rear || front)
        val selector = if ((preferFront && front) || !rear) CameraSelector.DEFAULT_FRONT_CAMERA
            else CameraSelector.DEFAULT_BACK_CAMERA
        val previewUse = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val analysisUse = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        var lastFrame = Long.MIN_VALUE
        analysisUse.setAnalyzer(worker) { image ->
            try {
                val now = SystemClock.elapsedRealtime()
                if (lastFrame == Long.MIN_VALUE || now - lastFrame >= 100L) {
                    lastFrame = now
                    val sample = decode(image)
                    main.execute {
                        if (token == generation) {
                            onFrame(sample?.first ?: QrScanDecoder.CameraFrame.Unreadable, now, sample?.second)
                        }
                    }
                }
            } finally {
                image.close()
            }
        }
        preview = previewUse
        analysis = analysisUse
        val active = cameraProvider.bindToLifecycle(owner, selector, previewUse, analysisUse)
        camera = active
        val hasFlash = active.cameraInfo.hasFlashUnit()
        onControls(hasFlash, false, rear && front)
        active.cameraInfo.torchState.observe(owner) { torch ->
            if (token == generation) onControls(hasFlash, torch == TorchState.ON, rear && front)
        }
    }

    fun toggleFlash() {
        val active = camera ?: return
        if (!active.cameraInfo.hasFlashUnit()) return
        val enabled = active.cameraInfo.torchState.value == TorchState.ON
        active.cameraControl.enableTorch(!enabled)
    }

    fun stop() {
        generation++
        requested = false
        camera?.let { active ->
            active.cameraInfo.torchState.removeObservers(owner)
            if (active.cameraInfo.hasFlashUnit() && active.cameraInfo.torchState.value == TorchState.ON) {
                active.cameraControl.enableTorch(false)
            }
        }
        analysis?.clearAnalyzer()
        val useCases = listOfNotNull(preview, analysis)
        if (useCases.isNotEmpty()) provider?.unbind(*useCases.toTypedArray())
        camera = null
        preview = null
        analysis = null
        onControls(false, false, false)
    }

    fun release() {
        stop()
        worker.shutdown()
    }

    private fun decode(image: ImageProxy): Pair<QrScanDecoder.CameraFrame, CameraScene>? {
        val plane = image.planes.firstOrNull() ?: return null
        val crop = image.cropRect
        val width = crop.width()
        val height = crop.height()
        if (width <= 0 || height <= 0) return null
        val bytes = plane.buffer.duplicate()
        val base = bytes.position()
        val step = plane.pixelStride
        val stride = plane.rowStride
        val last = base + (crop.bottom - 1) * stride + (crop.right - 1) * step
        if (step <= 0 || last >= bytes.limit()) return null
        val y = ByteArray(width * height)
        for (row in 0 until height) {
            val source = base + (crop.top + row) * stride + crop.left * step
            val offset = row * width
            if (step == 1) {
                bytes.position(source)
                bytes.get(y, offset, width)
            } else {
                for (column in 0 until width) y[offset + column] = bytes.get(source + column * step)
            }
        }
        return QrScanDecoder.decodeCamera(y, width, height) to CameraScene.fromLuminance(y, width, height)
    }
}
