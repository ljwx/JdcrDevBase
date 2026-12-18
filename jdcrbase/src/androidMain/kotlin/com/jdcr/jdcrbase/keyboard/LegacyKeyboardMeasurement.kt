package com.jdcr.jdcrbase.keyboard

import android.app.Activity
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.view.View
import androidx.core.view.ViewCompat
import com.jdcr.jdcrbase.keyboard.SoftKeyboardMonitor.Source
import com.jdcr.jdcrbase.keyboard.SoftKeyboardMonitor.State
import com.jdcr.jdcrbase.keyboard.SoftKeyboardMonitor.Visibility
import com.jdcr.jdcrbase.log.JdcrDevBaseLog
import kotlin.math.roundToInt

/** 只读取当前窗口，不注册监听，也不决定何时通知宿主。 */
internal class LegacyKeyboardMeasurement(
    private val activity: Activity,
    private val options: SoftKeyboardMonitor.Options,
) {
    private var lastLegacyFrame: LegacyKeyboardFrame? = null

    fun reset() {
        lastLegacyFrame = null
    }

    @Suppress("DEPRECATION")
    fun measure(view: View): State {
        val decor = activity.window.decorView
        val hostInsets = ViewCompat.getRootWindowInsets(decor)
        if (hostInsets == null || hostInsets.isConsumed || view.height <= 0) {
            return State(Visibility.UNKNOWN, null, Source.UNAVAILABLE)
        }
        val location = IntArray(2)
        decor.getLocationOnScreen(location)
        val windowBounds = Rect(location[0], location[1], location[0] + decor.width, location[1] + decor.height)
        val isMultiWindow = Build.VERSION.SDK_INT >= 24 && activity.isInMultiWindowMode
        if (!activity.window.isFloating && !isMultiWindow) {
            // 普通 Activity 用显示区域作基准，不使用可能已被 IME 缩小的宿主高度。
            val displaySize = Point()
            activity.windowManager.defaultDisplay.getRealSize(displaySize)
            // 旋转布局尚未同步或窗口被系统限制时，不套用另一套坐标范围。
            if (decor.width != displaySize.x) return State(Visibility.UNKNOWN, null, Source.UNAVAILABLE)
            windowBounds.set(0, 0, displaySize.x, displaySize.y)
        }
        val rect = Rect()
        view.getWindowVisibleDisplayFrame(rect)
        if (rect.height() <= 0) return State(Visibility.UNKNOWN, null, Source.UNAVAILABLE)
        view.getLocationOnScreen(location)
        // resize 后 Popup 内部 Insets 可以仍为 0；实际窗口底边才保留了被缩掉的高度。
        val frame = LegacyKeyboardFrame(
            windowTopPx = windowBounds.top,
            windowBottomPx = windowBounds.bottom,
            visibleBottomPx = minOf(location[1] + view.height, rect.bottom),
            navigationBarBottomPx = hostInsets.stableInsetBottom,
        )
        if (options.debugLogging && frame != lastLegacyFrame) {
            JdcrDevBaseLog.iKeyboard("SoftKeyboardMonitor 旧版测量:$frame")
            lastLegacyFrame = frame
        }
        val minimumImeExtra = (options.minimumKeyboardExtraDp * activity.resources.displayMetrics.density)
            .roundToInt().coerceAtLeast(1)
        return classifyLegacyKeyboardFrame(frame, minimumImeExtra)
    }
}

/** 全部使用屏幕坐标；导航栏基准来自宿主，不能读取已经缩小的 Popup 内部 Insets。 */
internal data class LegacyKeyboardFrame(
    val windowTopPx: Int,
    val windowBottomPx: Int,
    val visibleBottomPx: Int,
    val navigationBarBottomPx: Int,
)

internal fun classifyLegacyKeyboardFrame(frame: LegacyKeyboardFrame, minimumExtraPx: Int): SoftKeyboardMonitor.State {
    if (frame.windowBottomPx <= frame.windowTopPx ||
        frame.visibleBottomPx <= frame.windowTopPx || frame.visibleBottomPx > frame.windowBottomPx ||
        frame.navigationBarBottomPx !in 0 until (frame.windowBottomPx - frame.windowTopPx)) {
        return SoftKeyboardMonitor.State(SoftKeyboardMonitor.Visibility.UNKNOWN, null, SoftKeyboardMonitor.Source.UNAVAILABLE)
    }
    val bottomPx = frame.windowBottomPx - frame.visibleBottomPx
    val keyboardExtraPx = bottomPx - frame.navigationBarBottomPx
    val visibility = when {
        keyboardExtraPx >= minimumExtraPx -> SoftKeyboardMonitor.Visibility.SHOWN
        keyboardExtraPx > 0 -> SoftKeyboardMonitor.Visibility.UNKNOWN
        else -> SoftKeyboardMonitor.Visibility.HIDDEN
    }
    return SoftKeyboardMonitor.State(
        visibility,
        when (visibility) {
            SoftKeyboardMonitor.Visibility.SHOWN -> bottomPx
            SoftKeyboardMonitor.Visibility.HIDDEN -> 0
            SoftKeyboardMonitor.Visibility.UNKNOWN -> null
        },
        SoftKeyboardMonitor.Source.LEGACY_WINDOW,
    )
}
