package com.kavel.motion

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

enum class Effect { NONE, SHAKE, POP, ZOOM, PULSE, GLITCH, FADE }

data class Layer(
    val name: String,
    val image: Drawable? = null,
    var text: String? = null,
    var x: Float = 0.5f,          // vị trí theo tỉ lệ khung (0..1)
    var y: Float = 0.5f,
    var opacity: Int = 100,
    var effect: Effect = Effect.NONE,
    val src: String = ""          // tên mẫu hoặc file ảnh, để lưu lại
)

class PreviewView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    val layers = mutableListOf<Layer>()
    var selected: Layer? = null
    var onSelect: () -> Unit = {}
    var playing = false
        set(v) { field = v; last = SystemClock.uptimeMillis(); invalidate() }
    private var time = 0L
    private var last = 0L
    private var dragging: Layer? = null
    private var lastX = 0f
    private var lastY = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    fun seek(delta: Long) { time = max(0L, time + delta); invalidate() }

    private fun base() = fh * 0.5f

    private var fw = 1f
    private var fh = 1f

    private fun frame(w: Int, h: Int) {   // khung video 16:9 nằm giữa
        fw = min(w.toFloat(), h * 16f / 9); fh = fw * 9 / 16
    }

    override fun onDraw(canvas: Canvas) {
        if (playing) {
            val now = SystemClock.uptimeMillis()
            time += now - last
            last = now
        }
        frame(width, height)
        canvas.drawColor(Color.BLACK)
        canvas.save()
        canvas.translate((width - fw) / 2, (height - fh) / 2)
        canvas.clipRect(0f, 0f, fw, fh)
        if (layers.isEmpty()) {
            paint.color = 0xFFFF4444.toInt()
            paint.textSize = fh * 0.17f
            canvas.drawText("Video frame*", fw / 2, fh / 2, paint)
        }
        layers.forEach { drawLayer(canvas, it) }
        canvas.restore()
        if (playing) postInvalidateOnAnimation()
    }

    // Dùng cho xuất video/ảnh: vẽ đầy khung w x h tại thời điểm t
    fun render(c: Canvas, w: Int, h: Int, t: Long) {
        fw = w.toFloat(); fh = h.toFloat(); time = t
        c.drawColor(Color.BLACK)
        layers.forEach { drawLayer(c, it) }
    }

    val now get() = time

    private fun drawLayer(c: Canvas, l: Layer) {
        val p = (time % 2000) / 2000f
        var scale = 1f
        var alpha = l.opacity * 255 / 100
        var dx = 0f
        var dy = 0f
        when (l.effect) {
            Effect.SHAKE -> { dx = sin(time * 0.05f) * 18; dy = cos(time * 0.067f) * 12 }
            Effect.POP -> { val k = min(p * 3.3f, 1f) - 1; scale = 1 + 2.7f * k * k * k + 1.7f * k * k }
            Effect.ZOOM -> scale = 0.6f + p
            Effect.PULSE -> scale = 1 + 0.15f * sin(time / 1000f * 4 * PI.toFloat())
            Effect.FADE -> alpha = (alpha * (1 - p)).toInt()
            else -> {}
        }
        c.save()
        c.translate(l.x * fw + dx * fh / 600, l.y * fh + dy * fh / 600)
        c.scale(scale, scale)
        if (l.effect == Effect.GLITCH) {
            val k = fh / 600
            val j = k * if ((time / 100) % 3 == 0L) 30 else 10
            paintItem(c, l, -j, alpha / 2, Color.CYAN)
            paintItem(c, l, j, alpha / 2, Color.RED)
            paintItem(c, l, if (j > 10 * k) 8 * k else 0f, alpha * 3 / 4, null)
        } else paintItem(c, l, 0f, alpha, null)
        if (l === selected) {
            val h = base() / 2
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = Color.WHITE
            c.drawRect(-h, -h, h, h, paint)
            paint.style = Paint.Style.FILL
        }
        c.restore()
    }

    private fun paintItem(c: Canvas, l: Layer, offset: Float, alpha: Int, tint: Int?) {
        val h = (base() / 2).toInt()
        val d = l.image
        if (d != null) {
            val ratio = d.intrinsicWidth.toFloat() / d.intrinsicHeight
            val w = (h * min(ratio, 1f)).toInt()
            val t = (h / max(ratio, 1f)).toInt()
            d.setBounds(-w + offset.toInt(), -t, w + offset.toInt(), t)
            d.alpha = alpha
            d.colorFilter = tint?.let { BlendModeColorFilter(it, BlendMode.MODULATE) }
            d.draw(c)
        } else {
            paint.color = tint ?: Color.WHITE
            paint.alpha = alpha
            paint.textSize = base() * 0.22f
            c.drawText(l.text ?: "", offset, paint.textSize / 3, paint)
            paint.alpha = 255
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val h = base() / 2
                dragging = layers.lastOrNull { abs(e.x - (width - fw) / 2 - it.x * fw) < h && abs(e.y - (height - fh) / 2 - it.y * fh) < h }
                dragging?.let { selected = it; onSelect() }
            }
            MotionEvent.ACTION_MOVE -> dragging?.let {
                it.x = (it.x + (e.x - lastX) / fw).coerceIn(0f, 1f)
                it.y = (it.y + (e.y - lastY) / fh).coerceIn(0f, 1f)
            }
            else -> dragging = null
        }
        lastX = e.x
        lastY = e.y
        invalidate()
        return true
    }
}
