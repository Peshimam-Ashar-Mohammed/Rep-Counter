package com.ashar.repcounter

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat

data class ExerciseData(
    val exercise: Exercise,
    val data: List<Int>
)

class WeeklyStackedBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var exerciseDataList: List<ExerciseData> = emptyList()
    private var dayLabels: List<String> = List(7) { "" }
    
    private val barRects = MutableList(7) { RectF() }
    private var onBarClickListener: ((Int, Map<String, Int>, String) -> Unit)? = null
    
    private val paints = mutableMapOf<String, Paint>()
    
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = sp(12f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }

    private val barRadius = dp(6f)
    private val barGap = dp(10f)
    private val labelTopMargin = dp(8f)

    fun setData(exercises: List<ExerciseData>, labels: List<String> = emptyList()) {
        exerciseDataList = exercises.map { 
            ExerciseData(it.exercise, normalize(it.data))
        }
        dayLabels = if (labels.size == 7) labels else List(7) { "" }
        
        // Update paints for exercises
        exercises.forEach { exerciseData ->
            if (!paints.containsKey(exerciseData.exercise.id)) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = exerciseData.exercise.color
                    style = Paint.Style.FILL
                }
                paints[exerciseData.exercise.id] = paint
            }
        }
        
        invalidate()
    }
    
    fun setOnBarClickListener(listener: (dayIndex: Int, exerciseCounts: Map<String, Int>, dayLabel: String) -> Unit) {
        onBarClickListener = listener
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val barCount = 7
        val contentWidth = width - paddingLeft - paddingRight
        val contentHeight = height - paddingTop - paddingBottom
        if (contentWidth <= 0 || contentHeight <= 0) return

        // Reserve space for labels at the bottom
        val labelHeight = labelPaint.descent() - labelPaint.ascent() + labelTopMargin
        val graphHeight = contentHeight - labelHeight

        // Calculate totals for each day
        val totals = (0 until barCount).map { dayIndex ->
            exerciseDataList.sumOf { it.data[dayIndex] }
        }
        val maxTotal = totals.maxOrNull()?.coerceAtLeast(1) ?: 1

        val barWidth = (contentWidth - barGap * (barCount - 1)) / barCount.toFloat()
        var x = paddingLeft.toFloat()
        val bottom = paddingTop + graphHeight.toFloat()

        for (i in 0 until barCount) {
            val unitHeight = graphHeight / maxTotal.toFloat()
            val barCenterX = x + barWidth / 2f

            // Store bar rect for tap detection (includes label area)
            val labelY = bottom + labelTopMargin + (-labelPaint.ascent())
            val labelHeight = labelPaint.descent() - labelPaint.ascent()
            barRects[i] = RectF(
                x,
                paddingTop.toFloat(),
                x + barWidth,
                bottom + labelTopMargin + labelHeight
            )

            // Draw stacked bars for each exercise (bottom to top)
            var currentTop = bottom
            exerciseDataList.forEach { exerciseData ->
                val value = exerciseData.data[i]
                val height = value * unitHeight
                if (height > 0) {
                    val paint = paints[exerciseData.exercise.id] ?: return@forEach
                    drawBar(canvas, x, currentTop - height, x + barWidth, currentTop, paint)
                    currentTop -= height
                }
            }

            // Draw day label
            if (i < dayLabels.size && dayLabels[i].isNotEmpty()) {
                canvas.drawText(dayLabels[i], barCenterX, labelY, labelPaint)
            }

            x += barWidth + barGap
        }
    }

    private fun drawBar(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
        canvas.drawRoundRect(RectF(left, top, right, bottom), barRadius, barRadius, paint)
    }

    private fun normalize(values: List<Int>): List<Int> {
        val trimmed = if (values.size >= 7) values.takeLast(7) else values
        return if (trimmed.size < 7) List(7 - trimmed.size) { 0 } + trimmed else trimmed
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val x = event.x
            val y = event.y
            
            // Check which bar was tapped
            for (i in barRects.indices) {
                if (barRects[i].contains(x, y)) {
                    val exerciseCounts = exerciseDataList.associate { 
                        it.exercise.name to it.data[i] 
                    }
                    val label = if (i < dayLabels.size) dayLabels[i] else ""
                    onBarClickListener?.invoke(i, exerciseCounts, label)
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
    private fun sp(value: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics
    )
}

