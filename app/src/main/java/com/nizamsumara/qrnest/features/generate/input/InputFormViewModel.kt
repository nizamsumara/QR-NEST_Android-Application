package com.nizamsumara.qrnest.features.generate.input

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.nizamsumara.qrnest.data.models.QrType
import com.nizamsumara.qrnest.data.history.HistoryRepository
import com.nizamsumara.qrnest.data.history.historySnapshot
import com.nizamsumara.qrnest.features.history.HistoryEdit
import com.nizamsumara.qrnest.features.history.NewQrHistoryAutosave
import com.nizamsumara.qrnest.qr.customization.QrDesignSession
import com.nizamsumara.qrnest.qr.generator.QrGenerator
import com.nizamsumara.qrnest.qr.generator.QrPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal data class GeneratedQr(
    val type: QrType,
    val matrix: BitMatrix,
    val payload: String,
    val design: QrDesignSession,
    val historyId: Long?,
    val historyEdit: HistoryEdit? = null,
)

internal class InputFormViewModel : ViewModel() {
    private var selectedType: QrType? = null
    private val values = mutableMapOf<InputField, String>()
    private val revealedErrors = mutableSetOf<InputField>()

    var security: WifiSecurity? = null
    var hiddenNetwork = false
    var preview: GeneratedQr? = null
        set(value) {
            if (field?.historyId != value?.historyId) studioAutosave = null
            field = value
        }
    private var studioAutosave: NewQrHistoryAutosave? = null
    var historyEdit: HistoryEdit? = null
        private set

    fun restore(edit: HistoryEdit) {
        open(edit.type)
        values.putAll(edit.values)
        security = edit.security
        hiddenNetwork = edit.hiddenNetwork
        historyEdit = edit
    }

    fun open(type: QrType) {
        if (selectedType != type) {
            clear()
            selectedType = type
        }
    }

    fun clear() {
        selectedType = null
        values.clear()
        revealedErrors.clear()
        security = null
        hiddenNetwork = false
        preview = null
        historyEdit = null
    }

    fun value(field: InputField): String = values[field].orEmpty()

    fun update(field: InputField, value: String) {
        values[field] = value
    }

    fun revealError(field: InputField) {
        revealedErrors.add(field)
    }

    fun showsError(field: InputField): Boolean = field in revealedErrors

    fun autosaveFor(qr: GeneratedQr, repository: () -> HistoryRepository): NewQrHistoryAutosave? {
        if (qr.historyId == null || qr.historyEdit != null) return null
        return studioAutosave ?: NewQrHistoryAutosave(qr, viewModelScope, repository).also {
            studioAutosave = it
        }
    }

    fun payload(type: QrType): String = when (type) {
        QrType.TEXT -> value(InputField.TEXT_CONTENT)
        QrType.NUMBER -> value(InputField.NUMBER)
        QrType.WEBSITE -> value(InputField.URL)
        QrType.PHONE -> QrPayload.phone(value(InputField.PHONE))
        QrType.CONTACT -> QrPayload.contact(
            value(InputField.NAME), value(InputField.PHONE),
            value(InputField.OPTIONAL_EMAIL), value(InputField.ORGANIZATION),
        )
        QrType.EMAIL -> QrPayload.email(value(InputField.EMAIL), value(InputField.SUBJECT), value(InputField.MESSAGE))
        QrType.SMS -> QrPayload.sms(value(InputField.PHONE), value(InputField.MESSAGE))
        QrType.WIFI -> QrPayload.wifi(
            value(InputField.SSID),
            value(InputField.PASSWORD).takeIf { security == WifiSecurity.WPA_PERSONAL },
            hiddenNetwork,
        )
        QrType.LOCATION -> QrPayload.location(value(InputField.LATITUDE), value(InputField.LONGITUDE))
    }

    suspend fun generate(type: QrType, payload: String, repository: () -> HistoryRepository): GeneratedQr? {
        val originalValues = values.toMap()
        val wifiSecurity = security
        val wifiHidden = hiddenNetwork
        val edit = historyEdit?.copy(values = originalValues, security = wifiSecurity, hiddenNetwork = wifiHidden)
        val matrix = withContext(Dispatchers.Default) {
            try {
                QrGenerator.encode(payload)
            } catch (_: WriterException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        } ?: return null
        if (edit != null) {
            return GeneratedQr(type, matrix, payload, QrDesignSession(edit.design), edit.id, edit)
        }
        val session = QrDesignSession()
        val design = session.design
        val historyId = withContext(Dispatchers.IO + NonCancellable) {
            try {
                val record = historySnapshot(type, originalValues, payload, design, wifiSecurity, wifiHidden)
                repository().create(record)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Preview remains available when local storage fails.
                null
            }
        }
        return GeneratedQr(type, matrix, payload, session, historyId)
    }
}
