package com.nizamsumara.qrnest.features.history

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.data.history.HistoryRecord
import com.nizamsumara.qrnest.data.history.HistoryRepository
import com.nizamsumara.qrnest.data.models.QrType
import com.nizamsumara.qrnest.features.generate.input.InputField
import com.nizamsumara.qrnest.features.generate.input.WifiSecurity
import com.nizamsumara.qrnest.features.generate.input.inputFields
import com.nizamsumara.qrnest.qr.customization.GradientDirection
import com.nizamsumara.qrnest.qr.customization.LogoBacking
import com.nizamsumara.qrnest.qr.customization.QrDesign
import com.nizamsumara.qrnest.qr.customization.QrDesignRenderer
import com.nizamsumara.qrnest.qr.customization.QrGradient
import com.nizamsumara.qrnest.qr.customization.QrPattern
import com.nizamsumara.qrnest.qr.customization.decodeBundledQrLogo
import com.nizamsumara.qrnest.qr.generator.QrGenerator
import org.json.JSONObject
import java.util.Locale

internal val HistoryRecord.historyType get() = QrType.entries.find { it.name == qrType }

internal val HistoryRecord.summaryLabel get() = when (historyType) {
    QrType.TEXT -> R.string.history_summary_text
    QrType.NUMBER -> R.string.history_summary_number
    QrType.WEBSITE -> R.string.history_summary_website
    QrType.PHONE -> R.string.history_summary_phone
    QrType.CONTACT -> R.string.history_summary_contact
    QrType.EMAIL -> R.string.history_summary_email
    QrType.SMS -> R.string.history_summary_sms
    QrType.WIFI -> R.string.history_summary_wifi
    QrType.LOCATION -> R.string.history_summary_location
    null -> R.string.history_local_record
}

internal fun HistoryRecord.originalDetails(context: Context): String {
    val type = historyType ?: return context.getString(R.string.history_input_unavailable)
    val original = runCatching { JSONObject(originalInput) }.getOrNull()
        ?: return context.getString(R.string.history_input_unavailable)
    fun value(label: Int, content: String) = context.getString(R.string.history_value, context.getString(label), content)
    return buildList {
        for (field in type.inputFields()) {
            val content = original.opt(field.name) as? String ?: continue
            if (content.isEmpty()) continue
            add(value(field.label, if (field == InputField.PASSWORD) context.getString(R.string.history_password_masked) else content))
        }
        if (type == QrType.WIFI) {
            val security = when (original.optString("security")) {
                WifiSecurity.OPEN.name -> R.string.form_wifi_open
                WifiSecurity.WPA_PERSONAL.name -> R.string.form_wifi_wpa
                else -> null
            }
            if (security != null) add(value(R.string.form_wifi_security, context.getString(security)))
            (original.opt("hiddenNetwork") as? Boolean)?.let {
                add(value(R.string.form_wifi_hidden, context.getString(if (it) R.string.history_yes else R.string.history_no)))
            }
        }
    }.joinToString("\n\n").ifEmpty { context.getString(R.string.history_input_unavailable) }
}

internal fun HistoryRecord.appearanceDetails(context: Context): String {
    fun label(key: String) = key.lowercase(Locale.ROOT).replace('_', ' ').replaceFirstChar(Char::titlecase)
    fun color(argb: Int) = String.format(Locale.ROOT, "#%06X", argb and 0xffffff)
    fun value(title: Int, content: String) = context.getString(R.string.history_value, context.getString(title), content)
    fun colorValue(argb: Int, opacity: Int) = context.getString(R.string.history_color_value, color(argb), opacity)
    return buildList {
        add(value(R.string.studio_patterns, label(pattern)))
        if (gradientEnabled) {
            add(value(R.string.studio_gradient, context.getString(R.string.history_gradient_value,
                color(gradientStart), color(gradientEnd), label(gradientDirection), gradientOpacity)))
        } else {
            add(value(R.string.studio_foreground, colorValue(foreground, foregroundOpacity)))
        }
        add(value(R.string.studio_background, colorValue(background, backgroundOpacity)))
        val logoLabel = when {
            importedLogo != null -> R.string.history_imported_logo
            bundledLogo == "LIGHT" -> R.string.studio_light_logo
            bundledLogo == "DARK" -> R.string.studio_dark_logo
            else -> R.string.history_no_logo
        }
        val logoName = context.getString(logoLabel)
        add(value(R.string.studio_logo, if (logoLabel == R.string.history_no_logo) logoName else
            context.getString(R.string.history_logo_value, logoName, context.getString(R.string.studio_logo_percent, logoPercent), label(logoBacking))))
    }.joinToString("\n")
}

internal fun HistoryRecord.renderHistoryPreview(
    context: Context,
    repository: HistoryRepository,
    thumbnail: Boolean,
): Bitmap? = runCatching {
    val matrix = QrGenerator.encode(payload)
    if (thumbnail) return@runCatching QrGenerator.render(matrix, 256)

    val restored = restoreHistoryDesign(context, repository)
    if (restored.logoUnavailable) return@runCatching null
    val design = restored.design
    try {
        if (design == QrDesign()) return@runCatching QrGenerator.render(matrix, 640)
        val rendered = QrDesignRenderer.render(matrix, payload, design)
        if (rendered.readable) rendered.bitmap else {
            rendered.bitmap.recycle()
            null
        }
    } finally {
        design.logo?.recycle()
    }
}.getOrNull()

internal data class RestoredHistoryDesign(val design: QrDesign, val logoUnavailable: Boolean)

internal fun HistoryRecord.restoreHistoryDesign(context: Context, repository: HistoryRepository): RestoredHistoryDesign {
    val patternValue = QrPattern.valueOf(pattern)
    val gradientValue = QrGradient(gradientEnabled, gradientStart, gradientEnd,
        GradientDirection.valueOf(gradientDirection), gradientOpacity)
    val backingValue = LogoBacking.valueOf(logoBacking)
    val logoResource = when (bundledLogo) {
        "LIGHT" -> R.drawable.qr_nest_light_symbol
        "DARK" -> R.drawable.qr_nest_dark_symbol
        null -> null
        else -> error("Unknown history logo")
    }
    val logo = when {
        importedLogo != null -> {
            runCatching { repository.logoBytes(id) }.getOrNull()?.let {
                BitmapFactory.decodeByteArray(it, 0, it.size)
            }
        }
        logoResource != null -> checkNotNull(decodeBundledQrLogo(context.resources, logoResource))
        else -> null
    }
    return RestoredHistoryDesign(
        design = QrDesign(
            pattern = patternValue,
            foreground = foreground,
            background = background,
            foregroundOpacity = foregroundOpacity,
            backgroundOpacity = backgroundOpacity,
            gradient = gradientValue,
            logo = logo,
            logoSample = logoResource,
            logoPercent = logoPercent,
            logoBacking = backingValue,
        ),
        logoUnavailable = importedLogo != null && logo == null,
    )
}
