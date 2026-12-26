package com.nizamsumara.qrnest.features.generate.input

import android.util.Patterns
import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.qr.WifiQrPolicy
import com.nizamsumara.qrnest.qr.scanner.ScanActionPolicy
import java.math.BigDecimal

internal object InputFormValidator {
    private val decimal = Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)")
    private val phone = Regex("\\+?[0-9(). -]+")

    fun errorFor(field: InputField, value: String): Int? {
        if (field == InputField.PASSWORD) {
            return R.string.form_error_wifi_password.takeUnless { WifiQrPolicy.validPassphrase(value) }
        }
        if (value.isBlank()) {
            return when {
                field == InputField.OPTIONAL_EMAIL && value.isNotEmpty() -> R.string.form_error_email
                field.required -> R.string.form_error_required
                else -> null
            }
        }
        return when (field) {
            InputField.TEXT_CONTENT -> R.string.form_error_text_requires_non_numeric.takeUnless {
                value.codePoints().anyMatch {
                    !Character.isDigit(it) && !Character.isWhitespace(it) && !Character.isSpaceChar(it)
                }
            }
            InputField.NUMBER -> R.string.form_error_number.takeUnless { decimal.matches(value) }
            InputField.URL -> R.string.form_error_url.takeUnless { ScanActionPolicy.webUri(value) != null }
            InputField.SSID -> R.string.form_error_wifi_ssid.takeUnless { WifiQrPolicy.validSsid(value) }
            InputField.PHONE -> R.string.form_error_phone.takeUnless {
                phone.matches(value) && value.count { it in '0'..'9' } in 3..15
            }
            InputField.EMAIL, InputField.OPTIONAL_EMAIL ->
                R.string.form_error_email.takeUnless { Patterns.EMAIL_ADDRESS.matcher(value).matches() }
            InputField.LATITUDE -> R.string.form_error_latitude.takeUnless { isCoordinate(value, 90) }
            InputField.LONGITUDE -> R.string.form_error_longitude.takeUnless { isCoordinate(value, 180) }
            else -> null
        }
    }

    private fun isCoordinate(value: String, limit: Int): Boolean {
        if (!decimal.matches(value)) return false
        val coordinate = value.toBigDecimalOrNull() ?: return false
        return coordinate.abs() <= BigDecimal.valueOf(limit.toLong())
    }
}
