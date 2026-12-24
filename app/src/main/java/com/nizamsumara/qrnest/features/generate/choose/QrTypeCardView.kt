package com.nizamsumara.qrnest.features.generate.choose

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import com.google.android.material.card.MaterialCardView

class QrTypeCardView(context: Context, attrs: AttributeSet) : MaterialCardView(context, attrs) {
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val handled = super.dispatchTouchEvent(event)
        if (handled && isEnabled && event.actionMasked == MotionEvent.ACTION_DOWN) {
            // Observe the initial press. The platform still handles clicks and cancellation.
            drawableHotspotChanged(event.x, event.y)
            isPressed = true
        }
        return handled
    }
}
