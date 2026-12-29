package com.nizamsumara.qrnest.data.history

import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.data.models.QrType
import com.nizamsumara.qrnest.features.generate.input.InputField
import com.nizamsumara.qrnest.features.generate.input.WifiSecurity
import com.nizamsumara.qrnest.features.generate.input.inputFields
import com.nizamsumara.qrnest.qr.customization.QrDesign
import org.json.JSONObject

/** Takes the payload from the successful encoder and keeps original form spelling independently. */
internal fun historySnapshot(
    type: QrType, values: Map<InputField, String>, payload: String, design: QrDesign,
    security: WifiSecurity? = null, hiddenNetwork: Boolean = false,
): HistoryRecord {
    val input = JSONObject()
    for (field in type.inputFields()) {
        if (field == InputField.PASSWORD && security != WifiSecurity.WPA_PERSONAL) continue
        input.put(field.name, values[field].orEmpty())
    }
    if (type == QrType.WIFI) {
        input.put("security", requireNotNull(security).name)
        input.put("hiddenNetwork", hiddenNetwork)
    }
    return design.historyRecord().also {
        it.qrType = type.name
        it.originalInput = input.toString()
        it.payload = payload
    }
}

internal fun QrDesign.historyRecord(): HistoryRecord {
    val design = this
    return HistoryRecord().also {
        it.pattern = design.pattern.name
        it.foreground = design.foreground
        it.background = design.background
        it.foregroundOpacity = design.foregroundOpacity
        it.backgroundOpacity = design.backgroundOpacity
        it.gradientEnabled = design.gradient.enabled
        it.gradientStart = design.gradient.start
        it.gradientEnd = design.gradient.end
        it.gradientOpacity = design.gradient.opacity
        it.gradientDirection = design.gradient.direction.name
        it.logoPercent = design.logoPercent
        it.logoBacking = design.logoBacking.name
        it.bundledLogo = when (design.logoSample) {
            R.drawable.qr_nest_light_symbol -> "LIGHT"
            R.drawable.qr_nest_dark_symbol -> "DARK"
            null -> null
            else -> error("Unknown bundled QR logo")
        }
    }
}
