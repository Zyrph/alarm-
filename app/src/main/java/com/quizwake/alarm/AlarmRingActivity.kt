package com.quizwake.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmRingActivity : AppCompatActivity() {

    private lateinit var store: QuizWakeStore
    private lateinit var alarm: AlarmConfig
    private var isTest = false
    private var isSolved = false
    private var leftAppWhileRinging = false

    private var currentQuestion: Question? = null
    private var solvedCount = 0
    private var requiredCount = 3
    private var totalAnswered = 0
    private var totalCorrect = 0
    private var snoozeUsed = 0
    private var inCooldown = false
    private var startTimeMs = 0L

    private var blitzTimer: CountDownTimer? = null
    private val clockHandler = Handler(Looper.getMainLooper())

    private lateinit var rootScroll: ScrollView
    private lateinit var tvClock: TextView
    private lateinit var tvLabel: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvCategory: TextView
    private lateinit var tvQuestion: TextView
    private lateinit var tvFeedback: TextView
    private lateinit var answerContainer: LinearLayout
    private lateinit var btnSnooze: Button
    private lateinit var btnEmergency: Button

    private val clockRunnable = object : Runnable {
        override fun run() {
            tvClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            clockHandler.postDelayed(this, 10_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupLockScreenFlags()
        setContentView(R.layout.activity_alarm_ring)

        store = QuizWakeStore(this)
        val alarmId = intent.getStringExtra("alarm_id")
        isTest = intent.getBooleanExtra("is_test", false)
        alarm = store.getAlarmById(alarmId) ?: AlarmConfig(label = if (isTest) "Test Alarm" else "Alarm")

        requiredCount = alarm.targetCount.coerceAtLeast(1)
        startTimeMs = System.currentTimeMillis()

        bindViews()
        applyTheme()
        disableBackButton()

        if (alarm.forceMaxBrightness) {
            val lp = window.attributes
            lp.screenBrightness = 1.0f
            window.attributes = lp
        }

        if (alarm.winCondition == WinCondition.BLITZ) {
            startBlitzTimer()
        }

        clockHandler.post(clockRunnable)
        updateStatusText()
        loadNextQuestion()
    }

    private fun setupLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun disableBackButton() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!isSolved) {
                    tvFeedback.setTextColor(Color.parseColor("#F59E0B"))
                    tvFeedback.text = "Back button locked — solve the quiz to stop the alarm!"
                }
            }
        })
    }

    private fun bindViews() {
        rootScroll = findViewById(R.id.ringRootScroll)
        tvClock = findViewById(R.id.tvRingClock)
        tvLabel = findViewById(R.id.tvRingLabel)
        tvStatus = findViewById(R.id.tvRingStatus)
        tvCategory = findViewById(R.id.tvCategoryBadge)
        tvQuestion = findViewById(R.id.tvQuestionText)
        tvFeedback = findViewById(R.id.tvFeedback)
        answerContainer = findViewById(R.id.answerContainer)
        btnSnooze = findViewById(R.id.btnSnooze)
        btnEmergency = findViewById(R.id.btnEmergency)

        tvLabel.text = if (isTest) "${alarm.label} (TEST MODE)" else alarm.label

        when (alarm.snoozeMode) {
            SnoozeMode.DISABLED -> {
                btnSnooze.text = "Snooze Disabled"
                btnSnooze.isEnabled = false
                btnSnooze.alpha = 0.5f
            }
            SnoozeMode.LIMITED -> {
                btnSnooze.text = "Snooze 5 min (Max 1)"
                btnSnooze.setOnClickListener {
                    if (snoozeUsed < 1) {
                        snoozeUsed++
                        AlarmScheduler.scheduleSnooze(this, alarm.id, 5)
                        finishAlarmFlow(recordStats = false)
                    } else {
                        btnSnooze.isEnabled = false
                        Toast.makeText(this, "No snoozes remaining!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            SnoozeMode.MINI_QUIZ -> {
                btnSnooze.text = "Snooze 5 min (Solve 1 Mini-Quiz)"
                btnSnooze.setOnClickListener {
                    requiredCount = (solvedCount + 1).coerceAtMost(requiredCount)
                    tvFeedback.setTextColor(Color.parseColor("#22D3EE"))
                    tvFeedback.text = "Answer this question correctly to snooze for 5 min."
                    snoozeUsed = 99
                    btnSnooze.isEnabled = false
                }
            }
        }

        // Emergency escape hatch: press-and-hold or type confirmation phrase
        btnEmergency.setOnClickListener { showEmergencyDialog() }
    }

    private fun applyTheme() {
        val bg = Color.parseColor(alarm.theme.bgHex)
        rootScroll.setBackgroundColor(bg)
    }

    private fun startBlitzTimer() {
        blitzTimer?.cancel()
        blitzTimer = object : CountDownTimer(60_000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val sec = millisUntilFinished / 1000
                tvStatus.text = "BLITZ: $solvedCount / $requiredCount  •  ${sec}s left"
            }

            override fun onFinish() {
                if (!isSolved) {
                    solvedCount = 0
                    tvFeedback.setTextColor(Color.parseColor("#EF4444"))
                    tvFeedback.text = "Time's up! Progress reset. Keep going!"
                    startBlitzTimer()
                    loadNextQuestion()
                }
            }
        }.start()
    }

    private fun updateStatusText() {
        if (alarm.winCondition == WinCondition.BLITZ) return
        val mode = when (alarm.winCondition) {
            WinCondition.STREAK -> "Streak"
            else -> "Solved"
        }
        tvStatus.text = "$mode: $solvedCount / $requiredCount  •  Penalty: ${alarm.penaltyType.label}"
    }

    private fun loadNextQuestion(difficultyOverride: Int? = null) {
        val q = QuizEngine.nextQuestion(store, alarm, difficultyOverride)
        currentQuestion = q
        tvCategory.text = q.category.uppercase(Locale.getDefault())
        tvQuestion.text = q.prompt
        answerContainer.removeAllViews()

        when (q.format) {
            QuestionFormat.MULTIPLE_CHOICE, QuestionFormat.TRUE_FALSE -> {
                val opts = if (q.options.isNotEmpty()) q.options else listOf("True", "False")
                for (opt in opts) {
                    val b = Button(this).apply {
                        text = opt
                        isAllCaps = false
                        setTextColor(Color.WHITE)
                        setBackgroundResource(R.drawable.bg_button_primary)
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = 20 }
                        setOnClickListener { submitAnswer(opt) }
                    }
                    answerContainer.addView(b)
                }
            }
            QuestionFormat.TYPED, QuestionFormat.UNSCRAMBLE -> {
                val et = EditText(this).apply {
                    hint = "Type your answer..."
                    setHintTextColor(Color.parseColor("#64748B"))
                    setTextColor(Color.WHITE)
                    setBackgroundResource(R.drawable.bg_input)
                    setPadding(36, 28, 36, 28)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 22 }
                }
                val submit = Button(this).apply {
                    text = "Submit Answer"
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    setBackgroundResource(R.drawable.bg_button_primary)
                    setOnClickListener { submitAnswer(et.text.toString()) }
                }
                answerContainer.addView(et)
                answerContainer.addView(submit)
            }
        }
    }

    private fun submitAnswer(raw: String) {
        if (inCooldown || isSolved) return
        val q = currentQuestion ?: return
        totalAnswered++

        if (QuizEngine.isCorrect(q.answer, raw)) {
            totalCorrect++
            solvedCount++
            tvFeedback.setTextColor(Color.parseColor("#10B981"))
            tvFeedback.text = "Correct!"

            if (snoozeUsed == 99) {
                AlarmScheduler.scheduleSnooze(this, alarm.id, 5)
                finishAlarmFlow(recordStats = false)
                return
            }

            if (solvedCount >= requiredCount) {
                finishAlarmFlow(recordStats = true)
            } else {
                updateStatusText()
                loadNextQuestion()
            }
        } else {
            store.markQuestionMissed(q.id)
            tvFeedback.setTextColor(Color.parseColor("#EF4444"))
            when (alarm.penaltyType) {
                PenaltyType.ADD_QUESTION -> {
                    requiredCount++
                    tvFeedback.text = "Wrong! +1 extra question added."
                    loadNextQuestion()
                }
                PenaltyType.RESET_STREAK -> {
                    solvedCount = 0
                    tvFeedback.text = "Wrong! Progress reset to 0."
                    loadNextQuestion()
                }
                PenaltyType.VOLUME_BOOST -> {
                    val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                    runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0) }
                    tvFeedback.text = "Wrong! Alarm volume boosted to MAX."
                    loadNextQuestion()
                }
                PenaltyType.COOLDOWN -> {
                    inCooldown = true
                    tvFeedback.text = "Wrong! Locked for 5 seconds..."
                    Handler(Looper.getMainLooper()).postDelayed({
                        inCooldown = false
                        tvFeedback.text = "Try again!"
                    }, 5000L)
                }
                PenaltyType.HARDER_QUESTION -> {
                    tvFeedback.text = "Wrong! Swapping in a harder question."
                    loadNextQuestion(difficultyOverride = 3)
                }
            }
            updateStatusText()
        }
    }

    private fun showEmergencyDialog() {
        val phrase = store.getGlobalEmergencyPhrase()
        val input = EditText(this).apply {
            hint = "Type the phrase verbatim..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(32, 24, 32, 24)
        }
        val holdBtn = Button(this).apply {
            text = "Or hold this button for 30s"
            var holdStart = 0L
            setOnTouchListener { _, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> {
                        holdStart = System.currentTimeMillis()
                        text = "Keep holding (30s)..."
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val held = (System.currentTimeMillis() - holdStart) / 1000
                        if (held >= 30) {
                            finishAlarmFlow(recordStats = false)
                        } else {
                            text = "Held ${held}s / 30s — keep holding"
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
            addView(TextView(this@AlarmRingActivity).apply {
                text = "Type exactly:
"$phrase""
                setTextColor(Color.LTGRAY)
                setPadding(0, 0, 0, 16)
            })
            addView(input)
            addView(holdBtn)
        }
        AlertDialog.Builder(this)
            .setTitle("Emergency Escape Hatch")
            .setView(wrap)
            .setPositiveButton("Unlock") { _, _ ->
                if (input.text.toString().trim() == phrase.trim()) {
                    finishAlarmFlow(recordStats = false)
                } else {
                    Toast.makeText(this, "Phrase did not match.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun finishAlarmFlow(recordStats: Boolean) {
        isSolved = true
        blitzTimer?.cancel()
        clockHandler.removeCallbacks(clockRunnable)
        AlarmService.stop(this)

        if (recordStats) {
            val sec = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(1)
            store.recordAlarmSolved(alarm.label, totalAnswered, totalCorrect, sec)
            if (alarm.wakeCheckEnabled && !isTest) {
                AlarmScheduler.scheduleWakeCheck(this, alarm.id, store.getWakeCheckDelayMinutes())
            }
        }
        Toast.makeText(this, if (recordStats) "Good morning! Alarm dismissed." else "Alarm paused.", Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (!isSolved && alarm.lockVolumeButtons &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE)
        ) {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0) }
            tvFeedback.setTextColor(Color.parseColor("#F59E0B"))
            tvFeedback.text = "Volume buttons are locked until solved!"
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStop() {
        super.onStop()
        if (!isSolved && alarm.appSwitchPenalty) {
            leftAppWhileRinging = true
        }
    }

    override fun onResume() {
        super.onResume()
        if (leftAppWhileRinging && !isSolved) {
            leftAppWhileRinging = false
            solvedCount = 0
            tvFeedback.setTextColor(Color.parseColor("#EF4444"))
            tvFeedback.text = "App switch detected! Progress reset to prevent cheating."
            updateStatusText()
            loadNextQuestion()
        }
    }

    override fun onDestroy() {
        blitzTimer?.cancel()
        clockHandler.removeCallbacks(clockRunnable)
        super.onDestroy()
    }
}
