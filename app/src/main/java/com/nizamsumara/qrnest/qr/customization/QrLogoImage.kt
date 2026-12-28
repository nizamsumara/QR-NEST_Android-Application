package com.nizamsumara.qrnest.qr.customization

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory

internal const val LOGO_PIXELS = 512

internal fun logoSampleSize(width: Int, height: Int): Int {
    var sample = 1
    while (maxOf(width, height) / (sample * 2) >= LOGO_PIXELS) sample *= 2
    return sample
}

internal fun decodeBundledQrLogo(resources: Resources, asset: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(resources, asset, bounds)
    return BitmapFactory.decodeResource(resources, asset, BitmapFactory.Options().apply {
        inSampleSize = logoSampleSize(bounds.outWidth, bounds.outHeight)
    })
}
