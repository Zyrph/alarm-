package com.quizwake.alarm

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class AlarmEditorActivity : AppCompatActivity() {

    private lateinit var store: QuizWakeStore
    private lateinit var alarm: AlarmConfig
    private var selectedSoundUri: String = ""

    private val soundPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri = res.data?.data ?: return@registerForActivityResult
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            selectedSoundUri = uri.toString()
            Toast.makeText(this, "Custom audio selected!", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_alarm_editor)
        store = QuizWakeStore(this)

        val alarmId = intent.getStringExtra("alarm_id")
        alarm = store.getAlarmById(alarmId) ?: AlarmConfig()
        selectedSoundUri = alarm.customSoundUri

        val root = findViewById<LinearLayout>(R.id.editorRoot)

        root.addView(sectionTitle("Customize Alarm"))

        val timePicker = TimePicker(this).apply {
            setIs24HourView(true)
            hour = alarm.hour
            minute = alarm.minute
        }
        root.addView(timePicker)

        val etLabel = inputBox("Alarm Label", alarm.label)
        root.addView(etLabel)

        // Repeat Days
        root.addView(label("Repeat Days"))
        val dayLabels = listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
        val dayBoxes = mutableMapOf<Int, CheckBox>()
        val dayRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((d, name) in dayLabels) {
            val cb = CheckBox(this).apply {
                text = name
                textSize = 11f
                setTextColor(Color.WHITE)
                isChecked = alarm.daysOfWeek.contains(d)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            dayBoxes[d] = cb
            dayRow.addView(cb)
        }
        root.addView(dayRow)

        // Question Sources
        root.addView(label("Built-in Offline Question Packs"))
        val cbMath = check("Mental Math", alarm.includeOfflineMath).also { root.addView(it) }
        val cbUnits = check("Unit Conversions", alarm.includeOfflineUnits).also { root.addView(it) }
        val cbSeq = check("Sequence Puzzles", alarm.includeOfflineSequence).also { root.addView(it) }
        val cbTrivia = check("General Trivia", alarm.includeOfflineTrivia).also { root.addView(it) }
        val cbTyping = check("Typing / Unscramble", alarm.includeOfflineTyping).also { root.addView(it) }

        root.addView(label("Custom Decks"))
        val deckBoxes = mutableMapOf<String, CheckBox>()
        for (deck in store.getDecks()) {
            val cb = check("${deck.name} (${deck.questions.size}q)", alarm.selectedDeckIds.contains(deck.id))
            deckBoxes[deck.id] = cb
            root.addView(cb)
        }

        // Win condition, Penalty, Snooze, Theme
        root.addView(label("Win Condition"))
        val spWin = makeSpinner(WinCondition.entries.map { it.label }, alarm.winCondition.ordinal).also { root.addView(it) }

        root.addView(label("Target Questions / Streak Count"))
        val etTarget = inputBox("Count (e.g., 3)", alarm.targetCount.toString()).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        root.addView(etTarget)

        root.addView(label("Wrong-Answer Penalty"))
        val spPenalty = makeSpinner(PenaltyType.entries.map { it.label }, alarm.penaltyType.ordinal).also { root.addView(it) }

        root.addView(label("Snooze Rule"))
        val spSnooze = makeSpinner(SnoozeMode.entries.map { it.label }, alarm.snoozeMode.ordinal).also { root.addView(it) }

        root.addView(label("Difficulty (1=Easy, 2=Medium, 3=Hard)"))
        val spDiff = makeSpinner(listOf("Easy (1)", "Medium (2)", "Hard (3)"), (alarm.difficulty - 1).coerceIn(0, 2)).also { root.addView(it) }

        root.addView(label("Alarm Screen Theme"))
        val spTheme = makeSpinner(AlarmTheme.entries.map { it.label }, alarm.theme.ordinal).also { root.addView(it) }

        // Anti-cheat & audio toggles
        root.addView(label("Audio & Anti-Cheat Options"))
        val swRamp = toggle("Gradual Volume Ramp-Up", alarm.volumeRamp).also { root.addView(it) }
        val swBright = toggle("Force Max Screen Brightness", alarm.forceMaxBrightness).also { root.addView(it) }
        val swVib = toggle("Strong Vibration Pattern", alarm.vibrate).also { root.addView(it) }
        val swVolLock = toggle("Lock Volume-Down / Mute Buttons", alarm.lockVolumeButtons).also { root.addView(it) }
        val swAppSwitch = toggle("Reset Progress on App Switch", alarm.appSwitchPenalty).also { root.addView(it) }
        val swWakeCheck = toggle("5-Min Smart Wake-Up Check", alarm.wakeCheckEnabled).also { root.addView(it) }
        val swAdaptive = toggle("Adaptive Difficulty (Repeat Missed)", alarm.adaptiveDifficulty).also { root.addView(it) }

        val pickAudio = Button(this).apply {
            text = if (selectedSoundUri.isBlank()) "Pick Custom MP3 Alarm Sound" else "Change Custom Sound (Selected)"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_card)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16; bottomMargin = 20 }
            setOnClickListener {
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                }
                soundPicker.launch(i)
            }
        }
        root.addView(pickAudio)

        val saveBtn = Button(this).apply {
            text = "Save & Schedule Alarm"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_primary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 24 }
            setOnClickListener {
                val updated = alarm.copy(
                    label = etLabel.text.toString().ifBlank { "Alarm" },
                    hour = timePicker.hour,
                    minute = timePicker.minute,
                    enabled = true,
                    daysOfWeek = dayBoxes.filterValues { it.isChecked }.keys,
                    selectedDeckIds = deckBoxes.filterValues { it.isChecked }.keys,
                    includeOfflineMath = cbMath.isChecked,
                    includeOfflineUnits = cbUnits.isChecked,
                    includeOfflineSequence = cbSeq.isChecked,
                    includeOfflineTrivia = cbTrivia.isChecked,
                    includeOfflineTyping = cbTyping.isChecked,
                    winCondition = WinCondition.entries[spWin.selectedItemPosition],
                    targetCount = (etTarget.text.toString().toIntOrNull() ?: 3).coerceIn(1, 20),
                    penaltyType = PenaltyType.entries[spPenalty.selectedItemPosition],
                    snoozeMode = SnoozeMode.entries[spSnooze.selectedItemPosition],
                    difficulty = spDiff.selectedItemPosition + 1,
                    theme = AlarmTheme.entries[spTheme.selectedItemPosition],
                    volumeRamp = swRamp.isChecked,
                    forceMaxBrightness = swBright.isChecked,
                    vibrate = swVib.isChecked,
                    lockVolumeButtons = swVolLock.isChecked,
                    appSwitchPenalty = swAppSwitch.isChecked,
                    wakeCheckEnabled = swWakeCheck.isChecked,
                    adaptiveDifficulty = swAdaptive.isChecked,
                    customSoundUri = selectedSoundUri
                )
                store.upsertAlarm(updated)
                AlarmScheduler.scheduleAlarm(this@AlarmEditorActivity, updated)
                Toast.makeText(this@AlarmEditorActivity, "Alarm scheduled for ${updated.formattedTime()}!", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        root.addView(saveBtn)
    }

    private fun sectionTitle(t: String) = TextView(this).apply {
        text = t
        setTextColor(Color.WHITE)
        textSize = 22f
        setTypeface(null, android.graphics.Typeface.BOLD)
        setPadding(0, 0, 0, 14)
    }

    private fun label(t: String) = TextView(this).apply {
        text = t
        setTextColor(Color.parseColor("#22D3EE"))
        textSize = 13f
        setTypeface(null, android.graphics.Typeface.BOLD)
        setPadding(0, 18, 0, 6)
    }

    private fun inputBox(hintText: String, value: String) = EditText(this).apply {
        hint = hintText
        setText(value)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.parseColor("#64748B"))
        setBackgroundResource(R.drawable.bg_input)
        setPadding(28, 22, 28, 22)
    }

    private fun check(t: String, checked: Boolean) = CheckBox(this).apply {
        text = t
        setTextColor(Color.WHITE)
        isChecked = checked
    }

    private fun toggle(t: String, checked: Boolean) = Switch(this).apply {
        text = t
        setTextColor(Color.WHITE)
        isChecked = checked
        setPadding(0, 10, 0, 10)
    }

    private fun makeSpinner(items: List<String>, selected: Int): Spinner {
        val sp = Spinner(this)
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        sp.adapter = adapter
        sp.setSelection(selected.coerceIn(0, items.lastIndex))
        return sp
    }
}
