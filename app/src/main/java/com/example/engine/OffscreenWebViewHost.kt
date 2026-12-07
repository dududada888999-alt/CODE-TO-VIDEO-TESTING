package com.example.engine

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import java.lang.ref.WeakReference

/**
 * Holds an on-screen, transparent (alpha = 0.001f) FrameLayout attached to the active Activity's
 * root content container so offscreen WebViews stay live in Android's compositor without being
 * throttled or killed by Chromium's renderer terminator.
 */
object OffscreenWebViewHost {
    private var hostContainerRef: WeakReference<FrameLayout>? = null
    private var activityRef: WeakReference<Activity>? = null

    fun attachToActivity(activity: Activity) {
        activityRef = WeakReference(activity)
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val existing = contentRoot.findViewWithTag<FrameLayout>("c2v_offscreen_host")
        if (existing != null) {
            hostContainerRef = WeakReference(existing)
            return
        }
        val host = FrameLayout(activity).apply {
            tag = "c2v_offscreen_host"
            visibility = View.VISIBLE
            alpha = 0.001f
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
        }
        contentRoot.addView(
            host,
            0,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        hostContainerRef = WeakReference(host)
    }

    fun getContextOrFallback(fallback: Context): Context {
        return activityRef?.get() ?: fallback
    }

    fun getHostContainer(): FrameLayout? = hostContainerRef?.get()
}
