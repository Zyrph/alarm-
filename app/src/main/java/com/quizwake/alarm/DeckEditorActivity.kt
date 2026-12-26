package com.quizwake.alarm

import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class DeckEditorActivity : AppCompatActivity() {

    private lateinit var store: QuizWakeStore
    private lateinit var deck: Deck
    private lateinit var listContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_deck_editor)
        store = QuizWakeStore(this)

        val deckId = intent.getStringExtra("deck_id")
        deck = store.getDecks().firstOrNull { it.id == deckId } ?: Deck(name = "My Study Deck")

        val root = findViewById<LinearLayout>(R.id.deckEditorRoot)
        root.addView(TextView(this).apply {
            text = "Deck Editor"
            setTextColor(Color.WHITE)
            textSize = 22f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 14)
        })

        val etName = input("Deck Name", deck.name).also { root.addView(it) }
        val etDesc = input("Description", deck.description).also { root.addView(it) }

        root.addView(TextView(this).apply {
            text = "Add Question"
            setTextColor(Color.parseColor("#22D3EE"))
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 20, 0, 6)
        })
        val etPrompt = input("Question prompt", "").also { root.addView(it) }
        val etAnswer = input("Exact answer", "").also { root.addView(it) }
        val etOptions = input("Multiple choice options (comma-separated, optional)", "").also { root.addView(it) }

        root.addView(Button(this).apply {
            text = "+ Add Question to Deck"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_primary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 10; bottomMargin = 18 }
            setOnClickListener {
                val p = etPrompt.text.toString().trim()
                val a = etAnswer.text.toString().trim()
                if (p.isEmpty() || a.isEmpty()) {
                    Toast.makeText(this@DeckEditorActivity, "Enter prompt and answer.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val opts = etOptions.text.toString().split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val format = when {
                    opts.size >= 2 -> QuestionFormat.MULTIPLE_CHOICE
                    a.equals("true", true) || a.equals("false", true) -> QuestionFormat.TRUE_FALSE
                    else -> QuestionFormat.TYPED
                }
                deck.questions.add(
                    Question(
                        category = etName.text.toString().ifBlank { "Custom" },
                        prompt = p,
                        answer = a,
                        format = format,
                        options = if (format == QuestionFormat.TRUE_FALSE) listOf("True", "False") else opts
                    )
                )
                etPrompt.setText("")
                etAnswer.setText("")
                etOptions.setText("")
                refreshQuestions()
            }
        })

        // Bulk CSV Import
        root.addView(TextView(this).apply {
            text = "Bulk CSV Import (question,answer)"
            setTextColor(Color.parseColor("#22D3EE"))
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 12, 0, 6)
        })
        val etCsv = input("Example:
Capital of France,Paris
7 x 8,56", "").apply { minLines = 3 }
        root.addView(etCsv)
        root.addView(Button(this).apply {
            text = "Import CSV Lines"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_card)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8; bottomMargin = 18 }
            setOnClickListener {
                var added = 0
                etCsv.text.toString().lines().forEach { line ->
                    val parts = line.split(",")
                    if (parts.size >= 2) {
                        val p = parts[0].trim()
                        val a = parts[1].trim()
                        if (p.isNotEmpty() && a.isNotEmpty()) {
                            deck.questions.add(
                                Question(
                                    category = etName.text.toString().ifBlank { "CSV" },
                                    prompt = p,
                                    answer = a,
                                    format = QuestionFormat.TYPED
                                )
                            )
                            added++
                        }
                    }
                }
                etCsv.setText("")
                Toast.makeText(this@DeckEditorActivity, "Imported $added questions!", Toast.LENGTH_SHORT).show()
                refreshQuestions()
            }
        })

        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listContainer)
        refreshQuestions()

        root.addView(Button(this).apply {
            text = "Save Deck"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_button_primary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20; bottomMargin = 24 }
            setOnClickListener {
                deck.name = etName.text.toString().ifBlank { "Custom Deck" }
                deck.description = etDesc.text.toString().trim()
                store.upsertDeck(deck)
                Toast.makeText(this@DeckEditorActivity, "Deck saved!", Toast.LENGTH_SHORT).show()
                finish()
            }
        })
    }

    private fun refreshQuestions() {
        listContainer.removeAllViews()
        listContainer.addView(TextView(this).apply {
            text = "Questions in Deck (${deck.questions.size})"
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 8, 0, 8)
        })
        deck.questions.forEachIndexed { idx, q ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(24, 18, 24, 18)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 10 }
            }
            row.addView(TextView(this).apply {
                text = "Q${idx + 1}: ${q.prompt}"
                setTextColor(Color.WHITE)
                textSize = 14f
            })
            row.addView(TextView(this).apply {
                text = "Answer: ${q.answer}  •  ${q.format.label}"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12f
            })
            listContainer.addView(row)
        }
    }

    private fun input(h: String, value: String) = EditText(this).apply {
        hint = h
        setText(value)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.parseColor("#64748B"))
        setBackgroundResource(R.drawable.bg_input)
        setPadding(26, 20, 26, 20)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 10 }
    }
}
