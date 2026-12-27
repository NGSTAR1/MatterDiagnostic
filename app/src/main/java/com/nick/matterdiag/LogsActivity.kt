package com.nick.matterdiag

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

class LogsActivity :
    AppCompatActivity() {

    private lateinit var logText:
        TextView

    private val bg =
        Color.rgb(
            13,
            18,
            28
        )

    private val card =
        Color.rgb(
            24,
            31,
            44
        )

    private val card2 =
        Color.rgb(
            30,
            40,
            56
        )

    private val teal =
        Color.rgb(
            0,
            200,
            180
        )

    private val red =
        Color.rgb(
            248,
            113,
            113
        )

    private val white =
        Color.rgb(
            242,
            246,
            252
        )

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {

        super.onCreate(
            savedInstanceState
        )

        window.statusBarColor =
            bg

        window.navigationBarColor =
            bg

        val root =
            LinearLayout(this).apply {

                orientation =
                    LinearLayout.VERTICAL

                setPadding(
                    dp(18),
                    dp(20),
                    dp(18),
                    dp(30)
                )

                setBackgroundColor(
                    bg
                )
            }

        val title =
            TextView(this).apply {

                text =
                    "Diagnostic Logs"

                textSize =
                    28f

                setTextColor(
                    white
                )

                setTypeface(
                    null,
                    Typeface.BOLD
                )
            }

        val subtitle =
            TextView(this).apply {

                text =
                    "Tuya • Google Matter • Home Assistant"

                textSize =
                    14f

                setTextColor(
                    teal
                )
            }

        root.addView(
            title
        )

        root.addView(
            subtitle
        )

        spacer(
            root,
            18
        )

        val buttonRow =
            LinearLayout(this).apply {

                orientation =
                    LinearLayout.HORIZONTAL
            }

        val copyButton =
            MaterialButton(this).apply {

                text =
                    "COPY"

                setTextColor(
                    Color.BLACK
                )

                setBackgroundColor(
                    teal
                )

                cornerRadius =
                    dp(12)

                isAllCaps =
                    false

                layoutParams =
                    LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    )
            }

        val clearButton =
            MaterialButton(this).apply {

                text =
                    "CLEAR"

                setTextColor(
                    red
                )

                setBackgroundColor(
                    card2
                )

                cornerRadius =
                    dp(12)

                isAllCaps =
                    false

                layoutParams =
                    LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    ).apply {

                        marginStart =
                            dp(8)
                    }
            }

        buttonRow.addView(
            copyButton
        )

        buttonRow.addView(
            clearButton
        )

        root.addView(
            buttonRow
        )

        spacer(
            root,
            14
        )

        val logCard =
            MaterialCardView(this).apply {

                radius =
                    dp(18).toFloat()

                setCardBackgroundColor(
                    card
                )

                strokeWidth =
                    1

                strokeColor =
                    Color.rgb(
                        48,
                        60,
                        78
                    )
            }

        logText =
            TextView(this).apply {

                textSize =
                    12f

                typeface =
                    Typeface.MONOSPACE

                setTextColor(
                    Color.rgb(
                        183,
                        255,
                        225
                    )
                )

                setTextIsSelectable(
                    true
                )

                setPadding(
                    dp(14),
                    dp(14),
                    dp(14),
                    dp(14)
                )
            }

        val logScroll =
            ScrollView(this).apply {

                addView(
                    logText
                )
            }

        logCard.addView(
            logScroll
        )

        root.addView(
            logCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(
            root
        )

        refreshLogs()

        copyButton.setOnClickListener {

            val clipboard =
                getSystemService(
                    CLIPBOARD_SERVICE
                ) as ClipboardManager

            clipboard.setPrimaryClip(
                ClipData.newPlainText(
                    "Matter Diagnostic Logs",
                    AppLog.get(
                        this
                    )
                )
            )
        }

        clearButton.setOnClickListener {

            AppLog.clear(
                this
            )

            refreshLogs()
        }
    }

    override fun onResume() {

        super.onResume()

        if (
            ::logText.isInitialized
        ) {

            refreshLogs()
        }
    }

    private fun refreshLogs() {

        val logs =
            AppLog.get(
                this
            )

        logText.text =
            if (
                logs.isBlank()
            ) {

                "No diagnostic logs yet."

            } else {

                logs
            }
    }

    private fun spacer(
        layout: LinearLayout,
        height: Int
    ) {

        layout.addView(
            View(this).apply {

                layoutParams =
                    LinearLayout.LayoutParams(
                        1,
                        dp(height)
                    )
            }
        )
    }

    private fun dp(
        value: Int
    ): Int {

        return (
            value *
                resources
                    .displayMetrics
                    .density
            ).toInt()
    }
}