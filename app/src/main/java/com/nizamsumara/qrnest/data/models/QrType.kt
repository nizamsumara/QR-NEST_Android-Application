package com.nizamsumara.qrnest.data.models

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.annotation.StringRes
import com.nizamsumara.qrnest.R

@Keep
enum class QrType(@get:StringRes val labelRes: Int, @get:DrawableRes val iconRes: Int) {
    TEXT(R.string.qr_type_text, R.drawable.ic_qr_type_text),
    NUMBER(R.string.qr_type_number, R.drawable.ic_qr_type_number),
    WEBSITE(R.string.qr_type_website, R.drawable.ic_qr_type_website),
    PHONE(R.string.qr_type_phone, R.drawable.ic_qr_type_phone),
    CONTACT(R.string.qr_type_contact, R.drawable.ic_qr_type_contact),
    EMAIL(R.string.qr_type_email, R.drawable.ic_qr_type_email),
    SMS(R.string.qr_type_sms, R.drawable.ic_qr_type_sms),
    WIFI(R.string.qr_type_wifi, R.drawable.ic_qr_type_wifi),
    LOCATION(R.string.qr_type_location, R.drawable.ic_qr_type_location);

    companion object {
        const val NAV_ARGUMENT = "qrType"
    }
}
