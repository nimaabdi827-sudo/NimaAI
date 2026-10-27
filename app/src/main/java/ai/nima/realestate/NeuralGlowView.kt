package ai.nima.realestate

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.*

class NeuralGlowView(context: Context) : View(context) {
    var active = false
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        if (!active) return
        val phase = (System.currentTimeMillis() % 5000) / 5000f * 2f * Math.PI.toFloat()
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f
        paint.color = Color.argb(100, 80, 205, 245)
        val radius = width * (0.37f + 0.015f * sin(phase))
        canvas.drawCircle(width * 0.5f, height * 0.32f, radius, paint)
        paint.style = Paint.Style.FILL
        repeat(12) {
            val angle = phase + it * Math.PI.toFloat() / 6f
            canvas.drawCircle(width * 0.5f + radius * cos(angle), height * 0.32f + radius * sin(angle), 3f, paint)
        }
        postInvalidateDelayed(40)
    }
}
