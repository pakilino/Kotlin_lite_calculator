package com.pakilino.litecalculator

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.sqrt

class MainActivity : Activity() {
    private lateinit var display: TextView
    private lateinit var expression: TextView
    private lateinit var historyButton: TextView

    private var current = "0"
    private var stored = 0.0
    private var operation: String? = null
    private var startNewNumber = true
    private var error = false
    private var expressionText = ""

    private data class HistoryEntry(val expression: String, val result: String, val time: Long)
    private val history = mutableListOf<HistoryEntry>()
    private val historyFile: File by lazy { File(filesDir, "calculation_history.json") }
    private val maxHistoryEntries = 5000

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        loadHistory()
        buildCalculator()
    }

    private fun buildCalculator() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 0)
            setBackgroundColor(Color.BLACK)
        }

        historyButton = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            setTextColor(Color.WHITE)
            setPadding(dp(12), 0, dp(16), 0)
            setBackgroundColor(Color.BLACK)
            setOnClickListener { showHistory() }
        }
        root.addView(historyButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(44)
        ))

        val displayArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setBackgroundColor(Color.BLACK)
        }

        expression = TextView(this).apply {
            text = ""
            textSize = 40f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(Color.WHITE)
            maxLines = 2
            includeFontPadding = false
        }
        expression.background = outlinedBlackBackground()
        displayArea.addView(expression, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 3f
        ))

        display = TextView(this).apply {
            text = "0"
            textSize = 40f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(Color.WHITE)
            maxLines = 1
            includeFontPadding = false
        }
        display.background = outlinedBlackBackground()
        displayArea.addView(display, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(displayArea, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 4.2f
        ))

        val rows = listOf(
            listOf("AC", "DEL", "%", "√"),
            listOf("7", "8", "9", "÷"),
            listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "−"),
            listOf("0", ".", "=", "+")
        )

        val keypad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 0)
            setBackgroundColor(Color.BLACK)
        }
        rows.forEach { row ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, 0)
                setBackgroundColor(Color.BLACK)
            }
            row.forEach { label ->
                val button = Button(this).apply {
                    text = label
                    textSize = 25f
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    setPadding(0, 0, 0, 0)
                    minWidth = 0
                    minHeight = 0
                    elevation = 0f
                    background = outlinedBlackBackground()
                    setOnClickListener { press(label) }
                }
                rowLayout.addView(button, LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f
                ))
            }
            keypad.addView(rowLayout, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ))
        }
        root.addView(keypad, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 5.8f
        ))
        setContentView(root)
        refresh()
    }

    private fun press(key: String) {
        if (error && key != "AC") clear()
        when (key) {
            "AC" -> clear()
            "DEL" -> {
                delete()
                if (expressionText.isNotEmpty()) expressionText = expressionText.dropLast(1)
            }
            "." -> {
                decimal()
                expressionText += key
            }
            "%" -> {
                val before = expressionText
                unary { it / 100.0 }
                expressionText = "$before%"
                if (!error) addHistory(expressionText, current)
            }
            "√" -> {
                val before = expressionText
                unary { if (it < 0) throw ArithmeticException() else sqrt(it) }
                expressionText = "√($before)"
                if (!error) addHistory(expressionText, current)
            }
            "+", "−", "×", "÷" -> {
                chooseOperation(key)
                expressionText += " $key "
            }
            "=" -> {
                calculate(saveToHistory = true)
                expressionText += " ="
            }
            else -> {
                digit(key)
                expressionText += key
            }
        }
        refresh()
    }

    private fun digit(value: String) {
        current = if (startNewNumber || current == "0") value else current + value
        startNewNumber = false
    }

    private fun decimal() {
        if (startNewNumber) {
            current = "0."
            startNewNumber = false
        } else if (!current.contains(".")) current += "."
    }

    private fun chooseOperation(symbol: String) {
        val value = current.toDoubleOrNull() ?: return
        if (operation != null && !startNewNumber) calculate()
        stored = current.toDoubleOrNull() ?: value
        operation = symbol
        startNewNumber = true
    }

    private fun calculate(saveToHistory: Boolean = false) {
        if (startNewNumber) return
        val second = current.toDoubleOrNull() ?: return
        val op = operation ?: return
        val historyExpression = expressionText.trim()
        try {
            val result = when (op) {
                "+" -> stored + second
                "−" -> stored - second
                "×" -> stored * second
                "÷" -> if (second == 0.0) throw ArithmeticException() else stored / second
                else -> second
            }
            current = format(result)
            stored = result
            operation = null
            startNewNumber = true
            if (saveToHistory) addHistory(historyExpression, current)
        } catch (_: Exception) {
            current = "Error"
            error = true
        }
    }

    private fun unary(action: (Double) -> Double) {
        try {
            val value = current.toDoubleOrNull() ?: return
            current = format(action(value))
            startNewNumber = true
        } catch (_: Exception) {
            current = "Error"
            error = true
        }
    }

    private fun delete() {
        if (startNewNumber) return
        current = if (current.length <= 1 || (current.length == 2 && current.startsWith("-")))
            "0" else current.dropLast(1)
        if (current.endsWith(".")) current = current.dropLast(1)
    }

    private fun clear() {
        current = "0"
        stored = 0.0
        operation = null
        startNewNumber = true
        error = false
        expressionText = ""
    }

    private fun refresh() {
        expression.text = formatExpression(expressionText)
        expression.textSize = 40f
        expression.post {
            val availableWidth = (expression.width - expression.paddingLeft - expression.paddingRight).coerceAtLeast(1)
            val allowedTextWidth = availableWidth * 2f
            val measuredWidth = expression.paint.measureText(expression.text.toString())
            if (measuredWidth > allowedTextWidth) {
                expression.textSize = (40f * allowedTextWidth / measuredWidth).coerceAtLeast(12f)
            }
        }
        display.text = if (current == "Error") current else groupNumber(current)
        historyButton.text = "HISTORY (${history.size})"
    }

    private fun formatExpression(value: String): String {
        val numberPattern = Regex("-?\\d+(?:\\.\\d*)?")
        return numberPattern.replace(value) { match -> groupNumber(match.value) }
    }

    private fun groupNumber(value: String): String {
        if (value.isEmpty() || value == "Error") return value
        val negative = value.startsWith("-")
        val unsigned = if (negative) value.substring(1) else value
        val parts = unsigned.split(".", limit = 2)
        val groupedInteger = parts[0].reversed().chunked(3).joinToString(",").reversed()
        val decimalPart = if (parts.size > 1) ".${parts[1]}" else ""
        return (if (negative) "-" else "") + groupedInteger + decimalPart
    }

    private fun addHistory(expressionValue: String, resultValue: String) {
        val cleanExpression = expressionValue.trim().ifEmpty { "Calculation" }
        history.add(HistoryEntry(cleanExpression, resultValue, System.currentTimeMillis()))
        while (history.size > maxHistoryEntries) history.removeAt(0)
        saveHistory()
    }

    private fun loadHistory() {
        try {
            if (!historyFile.exists()) return
            val array = JSONArray(historyFile.readText())
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                history.add(
                    HistoryEntry(
                        item.optString("expression"),
                        item.optString("result"),
                        item.optLong("time")
                    )
                )
            }
            while (history.size > maxHistoryEntries) history.removeAt(0)
        } catch (_: Exception) {
            history.clear()
        }
    }

    private fun saveHistory() {
        try {
            val array = JSONArray()
            history.forEach { entry ->
                array.put(JSONObject().apply {
                    put("expression", entry.expression)
                    put("result", entry.result)
                    put("time", entry.time)
                })
            }
            historyFile.writeText(array.toString())
        } catch (_: Exception) {
            // Keep the calculator usable if local history storage is unavailable.
        }
    }

    private fun showHistory() {
        val entries = history.asReversed().map { entry ->
            "${formatExpression(entry.expression)} = ${groupNumber(entry.result)}"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Calculation History (${history.size})")
            .setItems(entries, null)
            .setNegativeButton("CLOSE", null)
            .show()
    }

    private fun format(number: Double): String {
        if (!number.isFinite()) throw ArithmeticException()
        return BigDecimal(number.toString()).round(MathContext(12))
            .stripTrailingZeros().toPlainString()
    }

    private fun outlinedBlackBackground(): GradientDrawable =
        GradientDrawable().apply {
            setColor(Color.BLACK)
            cornerRadius = 0f
            setStroke(dp(1), Color.rgb(38, 38, 38))
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
