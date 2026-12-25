package com.example.ui.components

import android.os.Build
import android.view.Window
import android.view.WindowManager

/** Blurs what is behind this window. Android 12+; phones with blur switched off stay see-through. */
fun blurBehind(window: Window, radius: Int = 60) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    window.attributes = window.attributes.apply { blurBehindRadius = radius }
}
