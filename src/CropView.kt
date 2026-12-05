package com.example.ekranocr

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

@SuppressLint("ViewConstructor")
class CropView(
    context: Context,
    private val bitmap: Bitmap,
    private val onSelect: (Bitmap) -> Unit,
    private val onClose: () -> Unit
) : View(context) {
    private val dp = resources.displayMetrics.density
    private val image = RectF()
    private val selection = RectF()
    private var startX = 0f
    private var startY = 0f
    private var busy = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val closeX get() = width - 40 * dp
    private val closeY = 72 * dp

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        val s = min(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
        val w = bitmap.width * s
        val h = bitmap.height * s
        image.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        canvas.drawBitmap(bitmap, null, image, null)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * dp
        paint.color = Color.rgb(0, 255, 102)
        if (!selection.isEmpty) canvas.drawRect(selection, paint)

        paint.style = Paint.Style.FILL
        paint.color = 0xCC000000.toInt()
        canvas.drawRect(0f, height - 96 * dp, width.toFloat(), height.toFloat(), paint)
        canvas.drawCircle(closeX, closeY, 22 * dp, paint)

        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 18 * dp
        canvas.drawText("✕", closeX, closeY + 6 * dp, paint)
        paint.textSize = 15 * dp
        val hint = if (busy) "Okalýar…" else "Tekstiň daşyny barmak bilen belläň"
        canvas.drawText(hint, width / 2f, height - 56 * dp, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val onCross = e.x > closeX - 28 * dp && e.y in (closeY - 28 * dp)..(closeY + 28 * dp)
        if (e.action == MotionEvent.ACTION_DOWN && onCross) {
            onClose()
            return true
        }
        if (busy) return true
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.x
                startY = e.y
                selection.setEmpty()
            }
            MotionEvent.ACTION_MOVE ->
                selection.set(min(startX, e.x), min(startY, e.y), max(startX, e.x), max(startY, e.y))
            MotionEvent.ACTION_UP -> crop()
        }
        invalidate()
        return true
    }

    private fun crop() {
        if (selection.width() < 20 * dp || selection.height() < 10 * dp) return
        val r = RectF(selection)
        if (!r.intersect(image)) return
        val s = bitmap.width / image.width()
        val x = ((r.left - image.left) * s).toInt().coerceIn(0, bitmap.width - 1)
        val y = ((r.top - image.top) * s).toInt().coerceIn(0, bitmap.height - 1)
        val w = (r.width() * s).toInt().coerceIn(1, bitmap.width - x)
        val h = (r.height() * s).toInt().coerceIn(1, bitmap.height - y)
        busy = true
        onSelect(Bitmap.createBitmap(bitmap, x, y, w, h))
    }

    fun reset() {
        busy = false
        selection.setEmpty()
        invalidate()
    }
}
