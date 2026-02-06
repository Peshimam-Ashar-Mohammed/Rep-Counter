package com.ashar.repcounter

import android.graphics.Color
import kotlin.random.Random

data class Exercise(
    val id: String,
    val name: String,
    val color: Int,
    val isDefault: Boolean = false
) {
    companion object {
        private val defaultExercises = listOf(
            Exercise("pushups", "Pushups", 0xFF3B82F6.toInt(), true),
            Exercise("pullups", "Pullups", 0xFF10B981.toInt(), true),
            Exercise("squats", "Squats", 0xFFF97316.toInt(), true)
        )
        
        fun getDefaultExercises(): List<Exercise> = defaultExercises
        
        fun generateRandomColor(): Int {
            val colors = listOf(
                0xFF8B5CF6.toInt(), // Purple
                0xFFEC4899.toInt(), // Pink
                0xFF06B6D4.toInt(), // Cyan
                0xFFF59E0B.toInt(), // Amber
                0xFFEF4444.toInt(), // Red
                0xFF14B8A6.toInt(), // Teal
                0xFF6366F1.toInt(), // Indigo
                0xFF84CC16.toInt(), // Lime
                0xFFF97316.toInt(), // Orange
                0xFF22D3EE.toInt()  // Sky
            )
            return colors[Random.nextInt(colors.size)]
        }
        
        fun createCustom(name: String): Exercise {
            return Exercise(
                id = name.lowercase().replace(" ", "_"),
                name = name,
                color = generateRandomColor(),
                isDefault = false
            )
        }
    }
}

