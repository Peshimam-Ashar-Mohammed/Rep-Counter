package com.ashar.repcounter

import android.app.AlertDialog
import android.widget.FrameLayout
import android.view.Gravity
import android.view.ViewGroup

import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds



import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.cardview.widget.CardView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val prefsName = "rep_counter_prefs"
    private val keyDate = "last_date"
    private val keyExercises = "exercises"
    private val keyExerciseCounts = "exercise_counts_"
    private val keyExerciseWeek = "exercise_week_"

    private lateinit var adContainer: FrameLayout

    private lateinit var tvDate: TextView
    private lateinit var tvTodayTotal: TextView
    private lateinit var tvWeekly: TextView
    private lateinit var tvDayDetails: TextView
    private lateinit var weeklyGraph: WeeklyStackedBarView
    private lateinit var exercisesContainer: LinearLayout
    private lateinit var btnAddExercise: Button
    private lateinit var btnInfo: ImageButton

    private val exercises = mutableListOf<Exercise>()
    private val exerciseCounts = mutableMapOf<String, Int>()
    private val exerciseViews = mutableMapOf<String, View>()

    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    private fun getTodayDateString(): String {
        return dateFormatter.format(Calendar.getInstance().time)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        MobileAds.initialize(this)

        tvDate = findViewById(R.id.tvDate)
        tvTodayTotal = findViewById(R.id.tvTodayTotal)
        tvWeekly = findViewById(R.id.tvWeekly)
        tvDayDetails = findViewById(R.id.tvDayDetails)
        weeklyGraph = findViewById(R.id.weeklyBarGraph)
        exercisesContainer = findViewById(R.id.exercisesContainer)
        btnAddExercise = findViewById(R.id.btnAddExercise)
        btnInfo = findViewById(R.id.btnInfo)

        btnInfo.setOnClickListener { showInfoDialog() }
        btnAddExercise.setOnClickListener { showAddExerciseDialog() }

        weeklyGraph.setOnBarClickListener { _, exerciseCounts, dayLabel ->
            val total = exerciseCounts.values.sum()
            tvDayDetails.text =
                if (total > 0)
                    "$dayLabel: ${exerciseCounts.entries.joinToString(", ") { "${it.key} ${it.value}" }} • Total: $total reps"
                else
                    "$dayLabel: No reps recorded"
        }

        loadExercises()
        loadStateAndMaybeReset()
        refreshExerciseUI()

        // Wrap existing layout
        val rootView = findViewById<View>(android.R.id.content) as ViewGroup
        val mainLayout = rootView.getChildAt(0)
        rootView.removeView(mainLayout)

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        mainLayout.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        )
        wrapper.addView(mainLayout)

        // Real ad footer container
        adContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dpToPx(60)
            )
            setBackgroundColor(Color.BLACK)
        }

        wrapper.addView(adContainer)
        rootView.addView(wrapper)

        // Load Google test ad
        loadTestAd()
    }

//test ad
    private fun loadTestAd() {
        val adView = AdView(this).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = "ca-app-pub-3903634896090234/3897987486" // Official Google test ID
        }

        val adRequest = AdRequest.Builder().build()
        adView.loadAd(adRequest)

        adContainer.addView(adView)
    }



    private fun loadExercises() {
        val prefs = prefs()
        val exercisesJson = prefs.getString(keyExercises, null)

        if (exercisesJson == null) {
            // First time - load defaults
            exercises.addAll(Exercise.getDefaultExercises())
            saveExercises()
        } else {
            try {
                val jsonArray = JSONArray(exercisesJson)
                for (i in 0 until jsonArray.length()) {
                    val json = jsonArray.getJSONObject(i)
                    exercises.add(Exercise(
                        id = json.getString("id"),
                        name = json.getString("name"),
                        color = json.getInt("color"),
                        isDefault = json.getBoolean("isDefault")
                    ))
                }
            } catch (e: Exception) {
                // Fallback to defaults
                exercises.clear()
                exercises.addAll(Exercise.getDefaultExercises())
                saveExercises()
            }
        }
    }

    private fun saveExercises() {
        val jsonArray = JSONArray()
        exercises.forEach { exercise ->
            val json = JSONObject().apply {
                put("id", exercise.id)
                put("name", exercise.name)
                put("color", exercise.color)
                put("isDefault", exercise.isDefault)
            }
            jsonArray.put(json)
        }
        prefs().edit().putString(keyExercises, jsonArray.toString()).apply()
    }

    private fun loadStateAndMaybeReset() {
        val prefs = prefs()
        val savedDateStr = prefs.getString(keyDate, null)
        val todayStr = getTodayDateString()

        if (savedDateStr != todayStr) {
            // Date changed: move yesterday's totals into history, reset today
            exercises.forEach { exercise ->
                val todayCount = prefs.getInt("${keyExerciseCounts}${exercise.id}", 0)
                val weekData = loadWeek(exercise.id)
                saveWeek(exercise.id, shiftAndAppend(weekData, todayCount))
                exerciseCounts[exercise.id] = 0
                prefs.edit().putInt("${keyExerciseCounts}${exercise.id}", 0).apply()
            }
            prefs.edit().putString(keyDate, todayStr).apply()
        } else {
            // Load today's counts
            exercises.forEach { exercise ->
                exerciseCounts[exercise.id] = prefs.getInt("${keyExerciseCounts}${exercise.id}", 0)
            }
        }

        tvDate.text = "Today: $todayStr"
        updateTodayViews()
    }

    private fun refreshExerciseUI() {
        exercisesContainer.removeAllViews()
        exerciseViews.clear()

        exercises.forEach { exercise ->
            val card = createExerciseCard(exercise)
            exercisesContainer.addView(card)
            exerciseViews[exercise.id] = card
        }
    }

    private fun createExerciseCard(exercise: Exercise): View {
        val inflater = LayoutInflater.from(this)
        val cardView = inflater.inflate(R.layout.exercise_card, exercisesContainer, false) as CardView

        val tvName = cardView.findViewById<TextView>(R.id.tvExerciseName)
        val tvCount = cardView.findViewById<TextView>(R.id.tvExerciseCount)
        val btnAdd = cardView.findViewById<Button>(R.id.btnExerciseAdd)
        val btnMinus = cardView.findViewById<Button>(R.id.btnExerciseMinus)
        val btnRemove = cardView.findViewById<Button>(R.id.btnExerciseRemove)

        tvName.text = exercise.name
        tvCount.text = exerciseCounts[exercise.id]?.toString() ?: "0"
        tvCount.setTextColor(exercise.color)
        btnAdd.text = "Add ${exercise.name}"

        // Style remove button - only show for custom exercises
        if (exercise.isDefault) {
            btnRemove.visibility = View.GONE
        } else {
            btnRemove.visibility = View.VISIBLE
            btnRemove.setOnClickListener {
                removeExercise(exercise)
            }
        }

        btnAdd.setOnClickListener {
            incrementExercise(exercise.id)
        }

        btnMinus.setOnClickListener {
            decrementExercise(exercise.id)
        }

        return cardView
    }

    private fun incrementExercise(exerciseId: String) {
        val current = exerciseCounts[exerciseId] ?: 0
        exerciseCounts[exerciseId] = current + 1
        updateExerciseView(exerciseId)
        persistToday()
        updateTodayViews()
    }

    private fun decrementExercise(exerciseId: String) {
        val current = exerciseCounts[exerciseId] ?: 0
        if (current > 0) {
            exerciseCounts[exerciseId] = current - 1
            updateExerciseView(exerciseId)
            persistToday()
            updateTodayViews()
        }
    }

    private fun updateExerciseView(exerciseId: String) {
        val view = exerciseViews[exerciseId] ?: return
        val tvCount = view.findViewById<TextView>(R.id.tvExerciseCount)
        tvCount.text = exerciseCounts[exerciseId]?.toString() ?: "0"
    }

    private fun removeExercise(exercise: Exercise) {
        AlertDialog.Builder(this)
            .setTitle("Remove Exercise")
            .setMessage("Remove ${exercise.name}? This will delete all its data.")
            .setPositiveButton("Remove") { _, _ ->
                exercises.remove(exercise)
                exerciseCounts.remove(exercise.id)
                exerciseViews.remove(exercise.id)
                saveExercises()
                refreshExerciseUI()
                updateTodayViews()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddExerciseDialog() {
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.hint = "Exercise name"

        AlertDialog.Builder(this)
            .setTitle("Add Exercise")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty() && exercises.none { it.name.equals(name, ignoreCase = true) }) {
                    val exercise = Exercise.createCustom(name)
                    exercises.add(exercise)
                    exerciseCounts[exercise.id] = 0
                    saveExercises()
                    refreshExerciseUI()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showInfoDialog() {
        val message = """
            Hey, I’m Ashar.
Rep Counter is my third app, and it represents my growth as a developer. Every project I build is better than the last one—cleaner code, sharper UI, and a stronger focus on real usability. This app is intentionally simple because discipline doesn’t need complexity.

Rep Counter is not the final version of what I can build.
It’s the foundation. More features, smarter analytics, and better performance are coming as I continue to level up.

About Ads:
The ads in this app are not for farming money. They exist only to help fund:

App publishing costs

Future development

My upcoming Steam release projects

Every ad directly supports improving this app and creating bigger projects.

Check out my portfolio and other work here:
Portfolio / GitHub:
https://peshimam-ashar-mohammed.github.io/Portfolio/

Thanks for supporting an indie developer who’s building everything from the ground up.
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("About Rep Counter")
            .setMessage(message)
            .setPositiveButton("Got it", null)
            .show()
    }

    private fun updateTodayViews() {
        val todayTotal = exerciseCounts.values.sum()
        tvTodayTotal.text = "Total today: $todayTotal reps"
        updateWeeklyTotals()
    }

    private fun updateWeeklyTotals() {
        val weeklyTotals = exercises.associate { exercise ->
            val weekData = loadWeek(exercise.id)
            val todayCount = exerciseCounts[exercise.id] ?: 0
            exercise.name to (weekData.sum() + todayCount)
        }

        val summary = weeklyTotals.entries.joinToString(" | ") { "${it.key}: ${it.value}" }
        tvWeekly.text = summary

        // Update graph
        val exerciseDataList = exercises.map { exercise ->
            val weekData = loadWeek(exercise.id)
            val todayCount = exerciseCounts[exercise.id] ?: 0
            val chartData = appendToday(weekData, todayCount)
            ExerciseData(exercise, chartData)
        }
        val dayLabels = getDayLabels()
        weeklyGraph.setData(exerciseDataList, dayLabels)
    }

    private fun getDayLabels(): List<String> {
        val dayFormat = SimpleDateFormat("EEE", Locale.getDefault())
        val labels = mutableListOf<String>()

        for (i in 6 downTo 0) {
            val day = Calendar.getInstance()
            day.add(Calendar.DAY_OF_YEAR, -i)
            labels.add(dayFormat.format(day.time))
        }

        return labels
    }

    private fun persistToday() {
        val todayStr = getTodayDateString()
        val editor = prefs().edit()
        editor.putString(keyDate, todayStr)
        exercises.forEach { exercise ->
            editor.putInt("${keyExerciseCounts}${exercise.id}", exerciseCounts[exercise.id] ?: 0)
        }
        editor.apply()
    }

    private fun loadWeek(exerciseId: String): List<Int> {
        val csv = prefs().getString("${keyExerciseWeek}${exerciseId}", null) ?: return List(7) { 0 }
        val parsed = csv.split(",").mapNotNull { it.toIntOrNull() }
        val trimmed = if (parsed.size >= 7) parsed.takeLast(7) else parsed
        return if (trimmed.size < 7) List(7 - trimmed.size) { 0 } + trimmed else trimmed
    }

    private fun saveWeek(exerciseId: String, values: List<Int>) {
        val normalized = values.takeLast(7).let { list ->
            if (list.size < 7) List(7 - list.size) { 0 } + list else list
        }
        prefs().edit().putString("${keyExerciseWeek}${exerciseId}", normalized.joinToString(",")).apply()
    }

    private fun shiftAndAppend(existing: List<Int>, newValue: Int): List<Int> {
        val normalized = if (existing.size >= 7) existing.takeLast(7) else {
            if (existing.size < 7) List(7 - existing.size) { 0 } + existing else existing
        }
        return (normalized.drop(1) + newValue).takeLast(7)
    }

    private fun appendToday(week: List<Int>, todayValue: Int): List<Int> {
        val trimmed = if (week.size >= 7) week.takeLast(7) else week
        val sixDays = if (trimmed.size >= 6) trimmed.takeLast(6) else List(6 - trimmed.size) { 0 } + trimmed
        return sixDays + todayValue
    }

    private fun prefs() = getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }


}


// app: ca-app-pub-3903634896090234~4027470680
//Ad: ca-app-pub-3903634896090234/3897987486