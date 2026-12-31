package dev.niza.macrorestore.overlay

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowInsets

/**
 * 「相机圈」叠层：围绕挖孔摄像头画的一圈环形装饰/进度环（MacroDroid 的 Camera Notification Circle，不是系统隐私指示灯）。
 * 自动模式下用 DisplayCutout 的位置和大小；否则按给定宽高放在顶部中间，可用 x/y 偏移。
 */
class CameraCircleView(context: Context, private val spec: Spec, private val progress: (() -> Double?)?) : View(context) {
    class Spec(
        val colors: IntArray,
        val alpha: Int,
        val thicknessPx: Float,
        val featherPx: Float,
        val outline: Boolean,
        val widthPx: Int,
        val heightPx: Int,
        val offsetX: Int,
        val offsetY: Int,
        val autoCutout: Boolean,
    )

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.argb(140, 255, 255, 255) }
    private var cutout: Rect? = null
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            invalidate()
            handler.postDelayed(this, 500)
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (spec.autoCutout && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cutout = insets.displayCutout?.boundingRects?.firstOrNull()
        return super.onApplyWindowInsets(insets)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (progress != null) handler.post(ticker)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val rect = cutout
        val w = (rect?.width() ?: spec.widthPx).toFloat()
        val h = (rect?.height() ?: spec.heightPx).toFloat()
        val cx = ((rect?.centerX() ?: width / 2) + spec.offsetX).toFloat()
        val cy = (rect?.centerY()?.toFloat() ?: h / 2f) + spec.offsetY
        val pad = spec.thicknessPx / 2 + spec.featherPx + 2f
        val oval = RectF(cx - w / 2 - pad, cy - h / 2 - pad, cx + w / 2 + pad, cy + h / 2 + pad)
        ringPaint.strokeWidth = spec.thicknessPx
        ringPaint.alpha = spec.alpha
        ringPaint.shader = if (spec.colors.size > 1) SweepGradient(cx, cy, spec.colors, null) else null
        ringPaint.color = spec.colors.first()
        ringPaint.maskFilter = if (spec.featherPx > 0) runCatching { BlurMaskFilter(spec.featherPx, BlurMaskFilter.Blur.NORMAL) }.getOrNull() else null
        val value = progress?.invoke()
        if (value != null) canvas.drawArc(oval, -90f, 360f * value.toFloat().coerceIn(0f, 1f), false, ringPaint) else canvas.drawOval(oval, ringPaint)
        if (spec.outline) canvas.drawOval(oval, outlinePaint)
    }
}
