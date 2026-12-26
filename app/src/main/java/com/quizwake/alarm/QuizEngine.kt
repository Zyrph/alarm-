package com.quizwake.alarm

import kotlin.math.abs
import kotlin.random.Random

object QuizEngine {

    private val triviaBank = listOf(
        Triple("How many bits are in a byte?", "8", listOf("4", "8", "16", "32")),
        Triple("Which ocean is the largest on Earth?", "Pacific", listOf("Atlantic", "Indian", "Pacific", "Arctic")),
        Triple("What is the square root of 144?", "12", listOf("10", "11", "12", "14")),
        Triple("Which gas makes up most of Earth's atmosphere?", "Nitrogen", listOf("Oxygen", "Nitrogen", "Carbon Dioxide", "Argon")),
        Triple("What is the capital of Japan?", "Tokyo", listOf("Osaka", "Kyoto", "Tokyo", "Nagoya"))
    )

    private val typingWords = listOf(
        "CONSISTENCY", "DISCIPLINE", "MOMENTUM", "EXECUTION", "ALGORITHM", "PRECISION", "WAKEFULNESS"
    )

    fun nextQuestion(
        store: QuizWakeStore,
        alarm: AlarmConfig,
        difficultyOverride: Int? = null
    ): Question {
        val diff = (difficultyOverride ?: alarm.difficulty).coerceIn(1, 3)

        // Adaptive pool: prioritize custom deck questions missed before
        val customPool = mutableListOf<Question>()
        val allDecks = store.getDecks()
        val chosenDecks = if (alarm.selectedDeckIds.isEmpty()) emptyList()
        else allDecks.filter { alarm.selectedDeckIds.contains(it.id) }

        for (d in chosenDecks) {
            for (q in d.questions) {
                val weight = if (alarm.adaptiveDifficulty) 1 + q.missedCount.coerceAtMost(3) else 1
                repeat(weight) { customPool.add(q) }
            }
        }

        val generators = mutableListOf<() -> Question>()
        if (customPool.isNotEmpty()) {
            generators.add { customPool.random() }
            generators.add { customPool.random() } // slight priority for user's own decks
        }
        if (alarm.includeOfflineMath) generators.add { generateMath(diff) }
        if (alarm.includeOfflineUnits) generators.add { generateUnitConversion(diff) }
        if (alarm.includeOfflineSequence) generators.add { generateSequence(diff) }
        if (alarm.includeOfflineTrivia) generators.add { generateTrivia() }
        if (alarm.includeOfflineTyping) generators.add { generateTypingOrUnscramble() }

        if (generators.isEmpty()) return generateMath(diff)
        return generators.random().invoke()
    }

    private fun generateMath(diff: Int): Question {
        return when (diff) {
            1 -> {
                val a = Random.nextInt(12, 48)
                val b = Random.nextInt(7, 29)
                val ans = a + b
                Question(
                    category = "Mental Math",
                    prompt = "$a + $b = ?",
                    answer = ans.toString(),
                    format = QuestionFormat.MULTIPLE_CHOICE,
                    options = makeNumberOptions(ans),
                    difficulty = 1
                )
            }
            2 -> {
                val a = Random.nextInt(11, 25)
                val b = Random.nextInt(6, 15)
                val c = Random.nextInt(10, 40)
                val ans = (a * b) - c
                Question(
                    category = "Mental Math",
                    prompt = "($a × $b) − $c = ?",
                    answer = ans.toString(),
                    format = QuestionFormat.TYPED,
                    difficulty = 2
                )
            }
            else -> {
                val a = Random.nextInt(15, 35)
                val b = Random.nextInt(12, 24)
                val c = Random.nextInt(15, 65)
                val ans = (a * b) + c
                Question(
                    category = "Hard Math",
                    prompt = "($a × $b) + $c = ?",
                    answer = ans.toString(),
                    format = QuestionFormat.TYPED,
                    difficulty = 3
                )
            }
        }
    }

    private fun generateUnitConversion(diff: Int): Question {
        return when (Random.nextInt(3)) {
            0 -> {
                val km = if (diff == 1) Random.nextInt(2, 9) else Random.nextInt(11, 35)
                val m = km * 1000
                Question(
                    category = "Unit Conversion",
                    prompt = "Convert $km km to meters:",
                    answer = m.toString(),
                    format = QuestionFormat.MULTIPLE_CHOICE,
                    options = listOf(m, m + 100, m - 1000, m * 10).map { it.toString() }.shuffled(),
                    difficulty = diff
                )
            }
            1 -> {
                val hrs = Random.nextInt(2, if (diff >= 2) 9 else 5)
                val mins = hrs * 60
                Question(
                    category = "Unit Conversion",
                    prompt = "How many minutes are in $hrs hours?",
                    answer = mins.toString(),
                    format = QuestionFormat.TYPED,
                    difficulty = diff
                )
            }
            else -> {
                val kg = Random.nextInt(2, 12)
                val g = kg * 1000
                Question(
                    category = "Unit Conversion",
                    prompt = "$kg kg equals ${g} g.",
                    answer = if (Random.nextBoolean()) "True" else "False",
                    format = QuestionFormat.TRUE_FALSE,
                    options = listOf("True", "False"),
                    difficulty = 1
                ).let {
                    if (it.answer == "False") it.copy(prompt = "$kg kg equals ${g / 10} g.")
                    else it
                }
            }
        }
    }

    private fun generateSequence(diff: Int): Question {
        val start = Random.nextInt(2, 12)
        val step = if (diff == 1) Random.nextInt(3, 8) else Random.nextInt(5, 14)
        val seq = List(4) { start + it * step }
        val next = start + 4 * step
        return Question(
            category = "Sequence Puzzle",
            prompt = "Next number: ${seq.joinToString(", ")}, ?",
            answer = next.toString(),
            format = QuestionFormat.MULTIPLE_CHOICE,
            options = makeNumberOptions(next),
            difficulty = diff
        )
    }

    private fun generateTrivia(): Question {
        val (q, a, opts) = triviaBank.random()
        return Question(
            category = "General Trivia",
            prompt = q,
            answer = a,
            format = QuestionFormat.MULTIPLE_CHOICE,
            options = opts.shuffled(),
            difficulty = 1
        )
    }

    private fun generateTypingOrUnscramble(): Question {
        val word = typingWords.random()
        return if (Random.nextBoolean()) {
            val scrambled = word.toList().shuffled().joinToString("")
            Question(
                category = "Unscramble",
                prompt = "Unscramble this word: $scrambled",
                answer = word,
                format = QuestionFormat.UNSCRAMBLE,
                difficulty = 2
            )
        } else {
            Question(
                category = "Typing Challenge",
                prompt = "Type this word accurately: $word",
                answer = word,
                format = QuestionFormat.TYPED,
                difficulty = 1
            )
        }
    }

    private fun makeNumberOptions(correct: Int): List<String> {
        val set = mutableSetOf(correct)
        while (set.size < 4) {
            val delta = listOf(-10, -5, -3, -2, -1, 1, 2, 3, 5, 10).random()
            set.add(correct + delta)
        }
        return set.map { it.toString() }.shuffled()
    }

    fun isCorrect(expected: String, userInput: String): Boolean {
        val a = expected.trim().lowercase()
        val b = userInput.trim().lowercase()
        if (a == b) return true
        // Mild fuzzy match for longer typed answers (<=1 character typo if length >= 6)
        if (a.length >= 6 && abs(a.length - b.length) <= 1) {
            return levenshtein(a, b) <= 1
        }
        return false
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
            }
        }
        return dp[a.length][b.length]
    }
}
