package com.nizamsumara.qrnest.features.history

import android.content.Context
import com.google.zxing.common.BitMatrix
import com.nizamsumara.qrnest.data.history.HistoryRecord
import com.nizamsumara.qrnest.data.history.HistoryRepository
import com.nizamsumara.qrnest.data.history.historySnapshot
import com.nizamsumara.qrnest.data.models.QrType
import com.nizamsumara.qrnest.features.generate.input.InputField
import com.nizamsumara.qrnest.features.generate.input.WifiSecurity
import com.nizamsumara.qrnest.features.generate.input.inputFields
import com.nizamsumara.qrnest.qr.customization.QrDesign
import com.nizamsumara.qrnest.qr.customization.QrDesignRenderer
import org.json.JSONObject

internal const val HISTORY_ID = "historyId"
internal const val HISTORY_EDIT = "historyEdit"

internal data class HistoryEdit(
    val id: Long,
    val type: QrType,
    val values: Map<InputField, String>,
    val security: WifiSecurity?,
    val hiddenNetwork: Boolean,
    val design: QrDesign,
    val logoUnavailable: Boolean,
)

internal fun HistoryRecord.restoreForEditing(context: Context, repository: HistoryRepository): HistoryEdit {
    val type = checkNotNull(historyType)
    val input = JSONObject(originalInput)
    val security = if (type == QrType.WIFI) WifiSecurity.valueOf(input.getString("security")) else null
    val fields = type.inputFields().filter { it != InputField.PASSWORD || security == WifiSecurity.WPA_PERSONAL }
    val values = fields.associateWith { field -> input.opt(field.name) as? String ?: "" }
    val restored = restoreHistoryDesign(context, repository)
    return HistoryEdit(id, type, values, security, input.optBoolean("hiddenNetwork"), restored.design, restored.logoUnavailable)
}

internal enum class HistorySaveResult { SAVED, UNREADABLE, FAILED }

internal fun HistoryEdit.save(
    repository: HistoryRepository,
    matrix: BitMatrix,
    payload: String,
    appearance: QrDesign,
    removeUnavailableLogo: Boolean = false,
): HistorySaveResult = try {
    check(!logoUnavailable || appearance.logo != null || removeUnavailableLogo)
    val rendered = QrDesignRenderer.render(matrix, payload, appearance)
    val readable = rendered.readable
    rendered.bitmap.recycle()
    if (!readable) {
        HistorySaveResult.UNREADABLE
    } else {
        val snapshot = historySnapshot(type, values, payload, appearance, security, hiddenNetwork)
        snapshot.id = id
        val importedLogo = if (appearance.logoSample == null) appearance.logo else null
        if (repository.update(snapshot, importedLogo)) HistorySaveResult.SAVED else HistorySaveResult.FAILED
    }
} catch (_: Exception) {
    HistorySaveResult.FAILED
}
