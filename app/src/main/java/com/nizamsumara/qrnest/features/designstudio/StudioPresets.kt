package com.nizamsumara.qrnest.features.designstudio

import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.qr.customization.QrGradient

internal object StudioPresets {
    val foreground = listOf(0xFF141C2B, 0xFF23364D, 0xFF58431C, 0xFF4D6079, 0xFF1C1C17).map(Long::toInt)
    val background = listOf(0xFFFFFFFF, 0xFFFDF9F1, 0xFFF1EDE5).map(Long::toInt)

    val gradients = listOf(
        R.string.studio_linear_noir to QrGradient(true, 0xFF101827.toInt(), 0xFF4D6079.toInt()),
        R.string.studio_champagne to QrGradient(true, 0xFF3D2D18.toInt(), 0xFF856631.toInt()),
        R.string.studio_flat_navy to QrGradient(true, 0xFF141C2B.toInt(), 0xFF141C2B.toInt()),
        // Champagne Gold blended with Midnight Navy keeps the gold stop dark enough for modules.
        R.string.studio_branded_gradient to QrGradient(true, 0xFF101827.toInt(), 0xFF746854.toInt()),
    )

    val logos = listOf(
        R.string.studio_light_logo to R.drawable.qr_nest_light_symbol,
        R.string.studio_dark_logo to R.drawable.qr_nest_dark_symbol,
    )
}
