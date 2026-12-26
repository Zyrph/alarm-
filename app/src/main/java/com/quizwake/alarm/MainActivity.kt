package com.quizwake.alarm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {

    private lateinit var store: QuizWakeStore
    private lateinit var pageContainer: LinearLayout
    private lateinit var tvStreakBadge: TextView
    private lateinit var tvSubtitle: TextView
    private lateinit var bottomNav: BottomNavigationView
    private var activeTab = R.id.nav_alarms

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = QuizWakeStore(this)

        pageContainer = findViewById(R.id.pageContainer)
        tvStreakBadge = findViewById(R.id.tvStreakBadge)
        tvSubtitle = findViewById(R.id.tvSubtitle)
        bottomNav = findViewById(R.id.bottomNav)

        requestRuntimePermissions()

        bottomNav.setOnItemSelectedListener { item ->
            activeTab = item.itemId
            renderCurrentTab()
            true
        }
        renderCurrentTab()
    }

    override fun onResume() {
        super.onResume()
        renderCurrentTab()
    }

    private fun requestRuntimePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun renderCurrentTab() {
        val stats = store.getStats()
        tvStreakBadge.text = "${stats.streakDays}d Streak"
        pageContainer.removeAllViews()

        when (activeTab) {
            R.id.nav_alarms -> {
                tvSubtitle.text = "Alarms & Anti-Cheat"
                renderAlarmsTab()
            }
            R.id.nav_decks -> {
                tvSubtitle.text = "Custom Question Banks"
                renderDecksTab()
            }
            R.id.nav_stats -> {
                tvSubtitle.text = "Performance & Streaks"
                renderStatsTab()
            }
            R.id.nav_settings -> {
                tvSubtitle.text = "Global Defaults & Safety"
                renderSettingsTab()
            }
        }
    }

    private fun renderAlarmsTab() {
        val alarms = store.getAlarms()

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }

        val addBtn = Button(this).apply {
            text = "+ New Alarm"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_primary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 10
            }
            setOnClickListener {
                startActivity(Intent(this@MainActivity, AlarmEditorActivity::class.java))
            }
        }

        val quickTestBtn = Button(this).apply {
            text = "Quick Test"
            isAllCaps = false
            setTextColor(Color.parseColor("#22D3EE"))
            setBackgroundResource(R.drawable.bg_card)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f)
            setOnClickListener {
                val sample = alarms.firstOrNull() ?: AlarmConfig(label = "Quick Test")
                val svc = Intent(this@MainActivity, AlarmService::class.java).apply {
                    putExtra("alarm_id", sample.id)
                    putExtra("is_test", true)
                }
                ContextCompat.startForegroundService(this@MainActivity, svc)
            }
        }
        actionRow.addView(addBtn)
        actionRow.addView(quickTestBtn)
        pageContainer.addView(actionRow)

        if (alarms.isEmpty()) {
            pageContainer.addView(emptyHint("No alarms yet. Tap + New Alarm to create one."))
            return
        }

        for (alarm in alarms) {
            val card = makeCard(accent = alarm.enabled)
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val left = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            left.addView(TextView(this).apply {
                text = alarm.formattedTime()
                setTextColor(if (alarm.enabled) Color.WHITE else Color.parseColor("#64748B"))
                textSize = 32f
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            left.addView(TextView(this).apply {
                text = "${alarm.label}  •  ${alarm.daysSummary()}"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 13f
            })

            val sw = Switch(this).apply {
                isChecked = alarm.enabled
                setOnCheckedChangeListener { _, checked ->
                    val updated = alarm.copy(enabled = checked)
                    store.upsertAlarm(updated)
                    if (checked) AlarmScheduler.scheduleAlarm(this@MainActivity, updated)
                    else AlarmScheduler.cancelAlarm(this@MainActivity, updated.id)
                    renderCurrentTab()
                }
            }
            top.addView(left)
            top.addView(sw)
            card.addView(top)

            val meta = TextView(this).apply {
                text = "${alarm.winCondition.label}: ${alarm.targetCount}  •  ${alarm.penaltyType.label}  •  ${alarm.snoozeMode.label}"
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 12f
                setPadding(0, 14, 0, 12)
            }
            card.addView(meta)

            val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val editBtn = Button(this).apply {
                text = "Customize"
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.bg_chip)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, AlarmEditorActivity::class.java).apply {
                        putExtra("alarm_id", alarm.id)
                    })
                }
            }
            val testBtn = Button(this).apply {
                text = "Test"
                isAllCaps = false
                setTextColor(Color.parseColor("#22D3EE"))
                setBackgroundResource(R.drawable.bg_chip)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.6f).apply { marginEnd = 8 }
                setOnClickListener {
                    val svc = Intent(this@MainActivity, AlarmService::class.java).apply {
                        putExtra("alarm_id", alarm.id)
                        putExtra("is_test", true)
                    }
                    ContextCompat.startForegroundService(this@MainActivity, svc)
                }
            }
            val delBtn = Button(this).apply {
                text = "Delete"
                isAllCaps = false
                setTextColor(Color.parseColor("#EF4444"))
                setBackgroundResource(R.drawable.bg_chip)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.6f)
                setOnClickListener {
                    AlarmScheduler.cancelAlarm(this@MainActivity, alarm.id)
                    store.deleteAlarm(alarm.id)
                    renderCurrentTab()
                }
            }
            btnRow.addView(editBtn)
            btnRow.addView(testBtn)
            btnRow.addView(delBtn)
            card.addView(btnRow)
            pageContainer.addView(card)
        }
    }

    private fun renderDecksTab() {
        val addDeck = Button(this).apply {
            text = "+ Create Custom Deck"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_primary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
            setOnClickListener {
                startActivity(Intent(this@MainActivity, DeckEditorActivity::class.java))
            }
        }
        pageContainer.addView(addDeck)

        val decks = store.getDecks()
        for (deck in decks) {
            val card = makeCard(accent = false)
            card.addView(TextView(this).apply {
                text = deck.name
                setTextColor(Color.WHITE)
                textSize = 18f
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            card.addView(TextView(this).apply {
                text = "${deck.questions.size} questions  •  ${deck.description.ifBlank { "Custom deck" }}"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 13f
                setPadding(0, 6, 0, 14)
            })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(Button(this).apply {
                text = "Edit / Import CSV"
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.bg_chip)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, DeckEditorActivity::class.java).apply {
                        putExtra("deck_id", deck.id)
                    })
                }
            })
            row.addView(Button(this).apply {
                text = "Delete"
                isAllCaps = false
                setTextColor(Color.parseColor("#EF4444"))
                setBackgroundResource(R.drawable.bg_chip)
                setOnClickListener {
                    store.deleteDeck(deck.id)
                    renderCurrentTab()
                }
            })
            card.addView(row)
            pageContainer.addView(card)
        }
    }

    private fun renderStatsTab() {
        val s = store.getStats()
        val card = makeCard(accent = true)
        card.addView(TextView(this).apply {
            text = "Morning Performance"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = "Current Streak: ${s.streakDays} days
" +
                "Alarms Dismissed: ${s.totalDismissed}
" +
                "Quiz Accuracy: ${s.accuracyPercent()}% (${s.totalCorrect}/${s.totalAnswered})
" +
                "Fastest Solve: ${if (s.bestSolveSeconds == 0) "—" else "${s.bestSolveSeconds}s"}"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 15f
            setLineSpacing(8f, 1.15f)
            setPadding(0, 14, 0, 6)
        })
        pageContainer.addView(card)

        val historyCard = makeCard(accent = false)
        historyCard.addView(TextView(this).apply {
            text = "Recent Wake-Up Logs"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 10)
        })
        if (s.recentLogs.isEmpty()) {
            historyCard.addView(emptyHint("No solved alarms yet. Try Quick Test!"))
        } else {
            s.recentLogs.reversed().forEach { log ->
                historyCard.addView(TextView(this).apply {
                    text = "• $log"
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 13f
                    setPadding(0, 4, 0, 4)
                })
            }
        }
        pageContainer.addView(historyCard)
    }

    private fun renderSettingsTab() {
        val card = makeCard(accent = false)
        card.addView(TextView(this).apply {
            text = "Emergency Escape Phrase"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        val etPhrase = EditText(this).apply {
            setText(store.getGlobalEmergencyPhrase())
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_input)
            setPadding(28, 22, 28, 22)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12; bottomMargin = 14 }
        }
        card.addView(etPhrase)

        card.addView(TextView(this).apply {
            text = "Smart Wake-Up Check Delay (minutes)"
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        val etDelay = EditText(this).apply {
            setText(store.getWakeCheckDelayMinutes().toString())
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_input)
            setPadding(28, 22, 28, 22)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 10; bottomMargin = 16 }
        }
        card.addView(etDelay)

        card.addView(Button(this).apply {
            text = "Save Global Settings"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_primary)
            setOnClickListener {
                val p = etPhrase.text.toString().trim()
                if (p.length < 15) {
                    Toast.makeText(this@MainActivity, "Phrase must be at least 15 chars.", Toast.LENGTH_SHORT).show()
                } else {
                    store.setGlobalEmergencyPhrase(p)
                    store.setWakeCheckDelayMinutes(etDelay.text.toString().toIntOrNull() ?: 5)
                    Toast.makeText(this@MainActivity, "Settings saved!", Toast.LENGTH_SHORT).show()
                }
            }
        })
        pageContainer.addView(card)

        val resetCard = makeCard(accent = false)
        resetCard.addView(Button(this).apply {
            text = "Reset All Stats"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_danger)
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Reset Stats?")
                    .setMessage("This clears your streak and solve history.")
                    .setPositiveButton("Reset") { _, _ ->
                        store.saveStats(StatsRecord())
                        renderCurrentTab()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        })
        pageContainer.addView(resetCard)
    }

    private fun makeCard(accent: Boolean): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(if (accent) R.drawable.bg_card_accent else R.drawable.bg_card)
        setPadding(36, 30, 36, 30)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 20 }
    }

    private fun emptyHint(msg: String): TextView = TextView(this).apply {
        text = msg
        setTextColor(Color.parseColor("#64748B"))
        textSize = 14f
        setPadding(8, 24, 8, 24)
    }
}
