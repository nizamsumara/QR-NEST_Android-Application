package com.nizamsumara.qrnest.qr

internal object WifiQrPolicy {
    fun validSsid(ssid: String): Boolean =
        ssid.isNotBlank() && ssid.toByteArray(Charsets.UTF_8).size <= 32 && ssid.none(Char::isISOControl)

    fun validPassphrase(passphrase: String): Boolean =
        passphrase.length in 8..63 && passphrase.all { it in ' '..'~' }

    fun supportedCredentials(security: String, password: String?): Boolean = when (security.uppercase()) {
        "NOPASS" -> password.isNullOrEmpty()
        "WPA", "WPA2" -> password != null && validPassphrase(password)
        else -> false
    }
}
