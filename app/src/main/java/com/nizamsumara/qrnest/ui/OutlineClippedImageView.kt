package com.nizamsumara.qrnest.ui

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView

/** Sets outline clipping through the View API on Android versions before its XML attribute. */
class OutlineClippedImageView(context: Context, attrs: AttributeSet) : AppCompatImageView(context, attrs) {
    init {
        clipToOutline = true
    }
}
