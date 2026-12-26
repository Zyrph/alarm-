package com.quizwake.alarm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QuizWakeStore(context: Context) {
    private val prefs = context.getSharedPreferences("quizwake_prefs_v1", Context.MODE_PRIVATE)

    fun getAlarms(): MutableList<AlarmConfig> {
        val raw = prefs.getString(KEY_ALARMS, null)
        if (raw.isNullOrBlank()) {
            val starter = mutableListOf(
                AlarmConfig(
                    label = "Wake Up",
                    hour = 6,
                    minute = 30,
                    enabled = false,
                    daysOfWeek = setOf(1, 2, 3, 4, 5),
                    targetCount = 3,
                    difficulty = 2
                )
            )
            saveAlarms(starter)
            return starter
        }
        val arr = JSONArray(raw)
        return MutableList(arr.length()) { AlarmConfig.fromJson(arr.getJSONObject(it)) }
    }

    fun saveAlarms(alarms: List<AlarmConfig>) {
        val arr = JSONArray()
        alarms.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_ALARMS, arr.toString()).apply()
    }

    fun getAlarmById(id: String?): AlarmConfig? {
        if (id == null) return null
        return getAlarms().firstOrNull { it.id == id }
    }

    fun upsertAlarm(alarm: AlarmConfig) {
        val list = getAlarms()
        val idx = list.indexOfFirst { it.id == alarm.id }
        if (idx >= 0) list[idx] = alarm else list.add(alarm)
        saveAlarms(list)
    }

    fun deleteAlarm(id: String) {
        saveAlarms(getAlarms().filterNot { it.id == id })
    }

    fun getDecks(): MutableList<Deck> {
        val raw = prefs.getString(KEY_DECKS, null)
        if (raw.isNullOrBlank()) {
            val starter = createStarterDecks()
            saveDecks(starter)
            return starter
        }
        val arr = JSONArray(raw)
        return MutableList(arr.length()) { Deck.fromJson(arr.getJSONObject(it)) }
    }

    fun saveDecks(decks: List<Deck>) {
        val arr = JSONArray()
        decks.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_DECKS, arr.toString()).apply()
    }

    fun upsertDeck(deck: Deck) {
        val list = getDecks()
        val idx = list.indexOfFirst { it.id == deck.id }
        if (idx >= 0) list[idx] = deck else list.add(deck)
        saveDecks(list)
    }

    fun deleteDeck(id: String) {
        saveDecks(getDecks().filterNot { it.id == id })
    }

    fun markQuestionMissed(questionId: String) {
        val decks = getDecks()
        var changed = false
        for (d in decks) {
            for (i in d.questions.indices) {
                val q = d.questions[i]
                if (q.id == questionId) {
                    d.questions[i] = q.copy(missedCount = q.missedCount + 1)
                    changed = true
                }
            }
        }
        if (changed) saveDecks(decks)
    }

    fun getStats(): StatsRecord {
        val raw = prefs.getString(KEY_STATS, null) ?: return StatsRecord()
        return runCatching { StatsRecord.fromJson(JSONObject(raw)) }.getOrDefault(StatsRecord())
    }

    fun saveStats(stats: StatsRecord) {
        prefs.edit().putString(KEY_STATS, stats.toJson().toString()).apply()
    }

    fun recordAlarmSolved(label: String, answered: Int, correct: Int, solveSeconds: Int) {
        val stats = getStats()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (stats.lastWakeDate != today) {
            stats.streakDays += 1
            stats.lastWakeDate = today
        }
        stats.totalDismissed += 1
        stats.totalAnswered += answered
        stats.totalCorrect += correct
        if (stats.bestSolveSeconds == 0 || solveSeconds < stats.bestSolveSeconds) {
            stats.bestSolveSeconds = solveSeconds
        }
        val stamp = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())
        stats.recentLogs.add("$stamp - $label solved in ${solveSeconds}s ($correct/$answered right)")
        saveStats(stats)
    }

    fun getGlobalEmergencyPhrase(): String =
        prefs.getString(KEY_EMERGENCY_PHRASE, "I am fully awake and choosing to silence this alarm right now.")
            ?: "I am fully awake and choosing to silence this alarm right now."

    fun setGlobalEmergencyPhrase(phrase: String) {
        prefs.edit().putString(KEY_EMERGENCY_PHRASE, phrase).apply()
    }

    fun getWakeCheckDelayMinutes(): Int = prefs.getInt(KEY_WAKE_CHECK_MIN, 5)
    fun setWakeCheckDelayMinutes(min: Int) {
        prefs.edit().putInt(KEY_WAKE_CHECK_MIN, min.coerceIn(1, 30)).apply()
    }

    private fun createStarterDecks(): MutableList<Deck> {
        val general = Deck(
            name = "Science & World",
            description = "Quick general knowledge questions",
            questions = mutableListOf(
                Question(
                    category = "Science",
                    prompt = "What is the chemical symbol for Gold?",
                    answer = "Au",
                    format = QuestionFormat.MULTIPLE_CHOICE,
                    options = listOf("Ag", "Au", "Gd", "Go"),
                    difficulty = 1
                ),
                Question(
                    category = "Geography",
                    prompt = "Which planet is known as the Red Planet?",
                    answer = "Mars",
                    format = QuestionFormat.TYPED,
                    difficulty = 1
                ),
                Question(
                    category = "Science",
                    prompt = "Water boils at 100 degrees Celsius at sea level.",
                    answer = "True",
                    format = QuestionFormat.TRUE_FALSE,
                    options = listOf("True", "False"),
                    difficulty = 1
                ),
                Question(
                    category = "Coding",
                    prompt = "Which HTTP status code means Not Found?",
                    answer = "404",
                    format = QuestionFormat.MULTIPLE_CHOICE,
                    options = listOf("200", "301", "404", "500"),
                    difficulty = 1
                )
            )
        )
        return mutableListOf(general)
    }

    companion object {
        private const val KEY_ALARMS = "alarms_json"
        private const val KEY_DECKS = "decks_json"
        private const val KEY_STATS = "stats_json"
        private const val KEY_EMERGENCY_PHRASE = "emergency_phrase"
        private const val KEY_WAKE_CHECK_MIN = "wake_check_min"
    }
}
