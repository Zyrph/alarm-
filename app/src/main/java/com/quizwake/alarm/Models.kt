package com.quizwake.alarm

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class WinCondition(val label: String) {
    TOTAL_CORRECT("Fixed Correct Count"),
    STREAK("Consecutive Streak"),
    BLITZ("Timed Blitz (60s)")
}

enum class PenaltyType(val label: String) {
    ADD_QUESTION("+1 Extra Question"),
    RESET_STREAK("Reset Streak"),
    VOLUME_BOOST("Boost Volume"),
    COOLDOWN("5s Guess Cooldown"),
    HARDER_QUESTION("Swap Harder Question")
}

enum class SnoozeMode(val label: String) {
    DISABLED("No Snooze"),
    LIMITED("Max 1 Snooze (5m)"),
    MINI_QUIZ("Cost: 1 Mini-Quiz")
}

enum class QuestionFormat(val label: String) {
    MULTIPLE_CHOICE("Multiple Choice"),
    TYPED("Short Typed"),
    TRUE_FALSE("True / False"),
    UNSCRAMBLE("Unscramble")
}

enum class AlarmTheme(val label: String, val bgHex: String, val cardHex: String, val accentHex: String) {
    OBSIDIAN("Obsidian Indigo", "#0B0F19", "#131A2A", "#6366F1"),
    CRIMSON("High-Alert Red", "#160B0E", "#261217", "#EF4444"),
    EMERALD("Focus Emerald", "#071713", "#0F2922", "#10B981"),
    CONTRAST("Ultra Contrast", "#000000", "#121212", "#F59E0B")
}

data class Question(
    val id: String = UUID.randomUUID().toString(),
    val category: String,
    val prompt: String,
    val answer: String,
    val format: QuestionFormat = QuestionFormat.MULTIPLE_CHOICE,
    val options: List<String> = emptyList(),
    val difficulty: Int = 1,
    val missedCount: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("category", category)
        put("prompt", prompt)
        put("answer", answer)
        put("format", format.name)
        put("options", JSONArray(options))
        put("difficulty", difficulty)
        put("missedCount", missedCount)
    }

    companion object {
        fun fromJson(o: JSONObject): Question {
            val opts = mutableListOf<String>()
            val arr = o.optJSONArray("options")
            if (arr != null) {
                for (i in 0 until arr.length()) opts.add(arr.getString(i))
            }
            return Question(
                id = o.optString("id", UUID.randomUUID().toString()),
                category = o.optString("category", "General"),
                prompt = o.optString("prompt", ""),
                answer = o.optString("answer", ""),
                format = runCatching { QuestionFormat.valueOf(o.optString("format", "MULTIPLE_CHOICE")) }
                    .getOrDefault(QuestionFormat.MULTIPLE_CHOICE),
                options = opts,
                difficulty = o.optInt("difficulty", 1),
                missedCount = o.optInt("missedCount", 0)
            )
        }
    }
}

data class Deck(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var description: String = "",
    val questions: MutableList<Question> = mutableListOf()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("description", description)
        val arr = JSONArray()
        questions.forEach { arr.put(it.toJson()) }
        put("questions", arr)
    }

    companion object {
        fun fromJson(o: JSONObject): Deck {
            val qs = mutableListOf<Question>()
            val arr = o.optJSONArray("questions")
            if (arr != null) {
                for (i in 0 until arr.length()) qs.add(Question.fromJson(arr.getJSONObject(i)))
            }
            return Deck(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "Custom Deck"),
                description = o.optString("description", ""),
                questions = qs
            )
        }
    }
}

data class AlarmConfig(
    val id: String = UUID.randomUUID().toString(),
    var label: String = "Morning Alarm",
    var hour: Int = 7,
    var minute: Int = 0,
    var enabled: Boolean = true,
    var daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5), // 1=Mon..7=Sun
    var selectedDeckIds: Set<String> = emptySet(),
    var includeOfflineMath: Boolean = true,
    var includeOfflineUnits: Boolean = true,
    var includeOfflineSequence: Boolean = false,
    var includeOfflineTrivia: Boolean = true,
    var includeOfflineTyping: Boolean = false,
    var winCondition: WinCondition = WinCondition.TOTAL_CORRECT,
    var targetCount: Int = 3,
    var penaltyType: PenaltyType = PenaltyType.ADD_QUESTION,
    var snoozeMode: SnoozeMode = SnoozeMode.DISABLED,
    var difficulty: Int = 2, // 1=Easy, 2=Medium, 3=Hard
    var volumeRamp: Boolean = true,
    var forceMaxBrightness: Boolean = true,
    var vibrate: Boolean = true,
    var lockVolumeButtons: Boolean = true,
    var appSwitchPenalty: Boolean = true,
    var wakeCheckEnabled: Boolean = true,
    var adaptiveDifficulty: Boolean = true,
    var customSoundUri: String = "",
    var theme: AlarmTheme = AlarmTheme.OBSIDIAN
) {
    fun formattedTime(): String = String.format("%02d:%02d", hour, minute)

    fun daysSummary(): String {
        if (daysOfWeek.isEmpty()) return "One-time"
        if (daysOfWeek.size == 7) return "Every day"
        if (daysOfWeek == setOf(1, 2, 3, 4, 5)) return "Weekdays"
        if (daysOfWeek == setOf(6, 7)) return "Weekends"
        val map = mapOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
        return daysOfWeek.sorted().mapNotNull { map[it] }.joinToString(", ")
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("hour", hour)
        put("minute", minute)
        put("enabled", enabled)
        put("daysOfWeek", JSONArray(daysOfWeek.toList()))
        put("selectedDeckIds", JSONArray(selectedDeckIds.toList()))
        put("includeOfflineMath", includeOfflineMath)
        put("includeOfflineUnits", includeOfflineUnits)
        put("includeOfflineSequence", includeOfflineSequence)
        put("includeOfflineTrivia", includeOfflineTrivia)
        put("includeOfflineTyping", includeOfflineTyping)
        put("winCondition", winCondition.name)
        put("targetCount", targetCount)
        put("penaltyType", penaltyType.name)
        put("snoozeMode", snoozeMode.name)
        put("difficulty", difficulty)
        put("volumeRamp", volumeRamp)
        put("forceMaxBrightness", forceMaxBrightness)
        put("vibrate", vibrate)
        put("lockVolumeButtons", lockVolumeButtons)
        put("appSwitchPenalty", appSwitchPenalty)
        put("wakeCheckEnabled", wakeCheckEnabled)
        put("adaptiveDifficulty", adaptiveDifficulty)
        put("customSoundUri", customSoundUri)
        put("theme", theme.name)
    }

    companion object {
        fun fromJson(o: JSONObject): AlarmConfig {
            val days = mutableSetOf<Int>()
            o.optJSONArray("daysOfWeek")?.let { arr ->
                for (i in 0 until arr.length()) days.add(arr.getInt(i))
            }
            val decks = mutableSetOf<String>()
            o.optJSONArray("selectedDeckIds")?.let { arr ->
                for (i in 0 until arr.length()) decks.add(arr.getString(i))
            }
            return AlarmConfig(
                id = o.optString("id", UUID.randomUUID().toString()),
                label = o.optString("label", "Morning Alarm"),
                hour = o.optInt("hour", 7),
                minute = o.optInt("minute", 0),
                enabled = o.optBoolean("enabled", true),
                daysOfWeek = days,
                selectedDeckIds = decks,
                includeOfflineMath = o.optBoolean("includeOfflineMath", true),
                includeOfflineUnits = o.optBoolean("includeOfflineUnits", true),
                includeOfflineSequence = o.optBoolean("includeOfflineSequence", false),
                includeOfflineTrivia = o.optBoolean("includeOfflineTrivia", true),
                includeOfflineTyping = o.optBoolean("includeOfflineTyping", false),
                winCondition = runCatching { WinCondition.valueOf(o.optString("winCondition", "TOTAL_CORRECT")) }
                    .getOrDefault(WinCondition.TOTAL_CORRECT),
                targetCount = o.optInt("targetCount", 3),
                penaltyType = runCatching { PenaltyType.valueOf(o.optString("penaltyType", "ADD_QUESTION")) }
                    .getOrDefault(PenaltyType.ADD_QUESTION),
                snoozeMode = runCatching { SnoozeMode.valueOf(o.optString("snoozeMode", "DISABLED")) }
                    .getOrDefault(SnoozeMode.DISABLED),
                difficulty = o.optInt("difficulty", 2),
                volumeRamp = o.optBoolean("volumeRamp", true),
                forceMaxBrightness = o.optBoolean("forceMaxBrightness", true),
                vibrate = o.optBoolean("vibrate", true),
                lockVolumeButtons = o.optBoolean("lockVolumeButtons", true),
                appSwitchPenalty = o.optBoolean("appSwitchPenalty", true),
                wakeCheckEnabled = o.optBoolean("wakeCheckEnabled", true),
                adaptiveDifficulty = o.optBoolean("adaptiveDifficulty", true),
                customSoundUri = o.optString("customSoundUri", ""),
                theme = runCatching { AlarmTheme.valueOf(o.optString("theme", "OBSIDIAN")) }
                    .getOrDefault(AlarmTheme.OBSIDIAN)
            )
        }
    }
}

data class StatsRecord(
    var streakDays: Int = 0,
    var totalDismissed: Int = 0,
    var totalAnswered: Int = 0,
    var totalCorrect: Int = 0,
    var bestSolveSeconds: Int = 0,
    var lastWakeDate: String = "",
    var recentLogs: MutableList<String> = mutableListOf()
) {
    fun accuracyPercent(): Int =
        if (totalAnswered == 0) 0 else ((totalCorrect * 100.0) / totalAnswered).toInt()

    fun toJson(): JSONObject = JSONObject().apply {
        put("streakDays", streakDays)
        put("totalDismissed", totalDismissed)
        put("totalAnswered", totalAnswered)
        put("totalCorrect", totalCorrect)
        put("bestSolveSeconds", bestSolveSeconds)
        put("lastWakeDate", lastWakeDate)
        put("recentLogs", JSONArray(recentLogs.takeLast(20)))
    }

    companion object {
        fun fromJson(o: JSONObject): StatsRecord {
            val logs = mutableListOf<String>()
            o.optJSONArray("recentLogs")?.let { arr ->
                for (i in 0 until arr.length()) logs.add(arr.getString(i))
            }
            return StatsRecord(
                streakDays = o.optInt("streakDays", 0),
                totalDismissed = o.optInt("totalDismissed", 0),
                totalAnswered = o.optInt("totalAnswered", 0),
                totalCorrect = o.optInt("totalCorrect", 0),
                bestSolveSeconds = o.optInt("bestSolveSeconds", 0),
                lastWakeDate = o.optString("lastWakeDate", ""),
                recentLogs = logs
            )
        }
    }
}
