package com.nizamsumara.qrnest.qr.generator

import java.net.URLEncoder

internal object QrPayload {
    fun phone(number: String): String = "tel:${phoneDigits(number)}"

    fun contact(name: String, number: String, email: String, organization: String): String = buildString {
        append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
        append("N:${vCardText(name)};;;;\r\nFN:${vCardText(name)}\r\n")
        append("TEL:${phoneDigits(number)}\r\n")
        if (email.isNotBlank()) append("EMAIL:${vCardText(email)}\r\n")
        if (organization.isNotBlank()) append("ORG:${vCardText(organization)}\r\n")
        append("END:VCARD\r\n")
    }

    fun email(address: String, subject: String, message: String): String {
        val recipient = encodeUriPart(address.substringBeforeLast('@')) + "@" +
            encodeUriPart(address.substringAfterLast('@'))
        val query = listOf("subject" to subject, "body" to message)
            .filter { (_, value) -> value.isNotEmpty() }
            .joinToString("&") { (key, value) -> "$key=${encodeUriPart(value)}" }
        return "mailto:$recipient" + if (query.isEmpty()) "" else "?$query"
    }

    fun sms(number: String, message: String): String =
        "SMSTO:${phoneDigits(number)}" + if (message.isEmpty()) "" else ":$message"

    fun wifi(ssid: String, password: String?, hidden: Boolean): String = buildString {
        append("WIFI:T:${if (password == null) "nopass" else "WPA"};S:${wifiText(ssid)};")
        if (password != null) append("P:${wifiText(password)};")
        if (hidden) append("H:true;")
        append(';')
    }

    fun location(latitude: String, longitude: String): String =
        "geo:${latitude.toBigDecimal().toPlainString()},${longitude.toBigDecimal().toPlainString()}"

    private fun phoneDigits(value: String): String = value.filter { it == '+' || it in '0'..'9' }

    private fun encodeUriPart(value: String): String = URLEncoder.encode(value, "UTF-8")
        .replace("+", "%20")
        .replace("*", "%2A")

    private fun vCardText(value: String): String = value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\r", "\\n")
        .replace("\n", "\\n")

    private fun wifiText(value: String): String = buildString {
        for (character in value) {
            if (character in "\\;,\":") append('\\')
            append(character)
        }
    }
}
