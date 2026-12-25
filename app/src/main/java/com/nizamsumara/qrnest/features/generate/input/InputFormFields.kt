package com.nizamsumara.qrnest.features.generate.input

import android.text.InputType
import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.data.models.QrType

private const val TEXT = InputType.TYPE_CLASS_TEXT
private const val MULTILINE = TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
private const val DECIMAL = InputType.TYPE_CLASS_NUMBER or
    InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED

internal enum class InputField(
    val label: Int,
    val hint: Int,
    val keyboard: Int = TEXT,
    val required: Boolean = true,
    val multiline: Boolean = false,
) {
    TEXT_CONTENT(R.string.form_text, R.string.form_hint_text, MULTILINE, multiline = true),
    NUMBER(R.string.qr_type_number, R.string.form_hint_number, DECIMAL),
    URL(R.string.form_website_url, R.string.form_hint_url, TEXT or InputType.TYPE_TEXT_VARIATION_URI),
    PHONE(R.string.form_phone, R.string.form_hint_phone, InputType.TYPE_CLASS_PHONE),
    NAME(R.string.form_name, R.string.form_hint_name, TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS),
    EMAIL(R.string.form_email, R.string.form_hint_email, TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS),
    OPTIONAL_EMAIL(
        R.string.form_email, R.string.form_hint_email,
        TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, required = false,
    ),
    ORGANIZATION(R.string.form_organization, R.string.form_hint_organization, required = false),
    SUBJECT(R.string.form_subject, R.string.form_hint_subject, required = false),
    MESSAGE(R.string.form_message, R.string.form_hint_message, MULTILINE, required = false, multiline = true),
    SSID(R.string.form_ssid, R.string.form_hint_ssid),
    PASSWORD(R.string.form_password, R.string.form_hint_password, TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD),
    LATITUDE(R.string.form_latitude, R.string.form_hint_latitude, DECIMAL),
    LONGITUDE(R.string.form_longitude, R.string.form_hint_longitude, DECIMAL),
}

internal enum class WifiSecurity {
    OPEN,
    WPA_PERSONAL,
}

internal fun QrType.inputFields(): List<InputField> = when (this) {
    QrType.TEXT -> listOf(InputField.TEXT_CONTENT)
    QrType.NUMBER -> listOf(InputField.NUMBER)
    QrType.WEBSITE -> listOf(InputField.URL)
    QrType.PHONE -> listOf(InputField.PHONE)
    QrType.CONTACT -> listOf(InputField.NAME, InputField.PHONE, InputField.OPTIONAL_EMAIL, InputField.ORGANIZATION)
    QrType.EMAIL -> listOf(InputField.EMAIL, InputField.SUBJECT, InputField.MESSAGE)
    QrType.SMS -> listOf(InputField.PHONE, InputField.MESSAGE)
    QrType.WIFI -> listOf(InputField.SSID, InputField.PASSWORD)
    QrType.LOCATION -> listOf(InputField.LATITUDE, InputField.LONGITUDE)
}
