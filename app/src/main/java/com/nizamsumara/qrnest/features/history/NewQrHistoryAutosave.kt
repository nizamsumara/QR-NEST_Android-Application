package com.nizamsumara.qrnest.features.history

import com.nizamsumara.qrnest.data.history.HistoryRepository
import com.nizamsumara.qrnest.features.generate.input.GeneratedQr
import com.nizamsumara.qrnest.qr.customization.QrDesign
import com.nizamsumara.qrnest.qr.customization.QrDesignRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owned by the form back-stack entry. All requests and state are accessed on Main. */
internal class NewQrHistoryAutosave(
    private val qr: GeneratedQr,
    private val scope: CoroutineScope,
    private val repository: () -> HistoryRepository,
) {
    private val id = requireNotNull(qr.historyId)
    private var lastRequested = QrDesign()
    private var pending: Job? = null
    private val failed = MutableStateFlow(false)
    val hasFailure = failed.asStateFlow()
    var savedDesign = QrDesign()
        private set

    fun submit(design: QrDesign, readable: Boolean? = null) {
        if (lastRequested == design && (!failed.value || pending?.isActive == true)) return
        lastRequested = design
        val previous = pending
        pending = scope.launch {
            previous?.join()
            if (design == savedDesign) {
                failed.value = false
                return@launch
            }
            try {
                val valid = readable ?: withContext(Dispatchers.Default) {
                    val rendered = QrDesignRenderer.render(qr.matrix, qr.payload, design)
                    rendered.bitmap.recycle()
                    rendered.readable
                }
                if (!valid) return@launch
                val keepLogo = design.logo != null && design.logoSample == null && design.logo === savedDesign.logo
                val saved = withContext(Dispatchers.IO + NonCancellable) {
                    repository().updateAppearance(id, design, keepLogo)
                }
                if (saved) savedDesign = design
                failed.value = !saved
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed.value = true
            }
        }
    }

    suspend fun awaitPending() {
        do {
            val job = pending
            job?.join()
        } while (pending !== job)
    }
}
