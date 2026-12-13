package com.pakilino.litecalculator

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.sqrt

class MainActivity : Activity() {
    private lateinit var display: TextView
    private lateinit var expression: TextView
    private var current = "0"
    private var stored = 0.0
    private var operation: String? = null
    private var startNewNumber = true
    private var error = false
    private var expressionText = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        window.statusBarColor = Color.rgb(250, 250, 250)
        window.navigationBarColor = Color.rgb(250, 250, 250)
        buildCalculator()
    }

    private fun buildCalculator() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 0)
            setBackgroundColor(Color.rgb(250, 250, 250))
        }

        val displayArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        expression = TextView(this).apply {
            text = ""
            textSize = 20f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(Color.rgb(110, 110, 110))
            maxLines = 2
        }
        expression.setBackgroundColor(Color.rgb(10, 10, 10))
        displayArea.addView(expression, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 3f
        ))

        display = TextView(this).apply {
            text = "0"
            textSize = 46f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(Color.rgb(25, 25, 25))
            maxLines = 1
        }
        display.setBackgroundColor(Color.rgb(38, 40, 45))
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
            setPadding(dp(10), dp(4), dp(10), dp(8))
        }
        rows.forEach { row ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, 0)
            }
            row.forEach { label ->
                val button = Button(this).apply {
                    text = label
                    textSize = 18f
                    isAllCaps = false
                    setTextColor(if (label in listOf("AC", "DEL", "%", "√", "÷", "×", "−", "+", "="))
                        Color.rgb(35, 75, 125) else Color.rgb(25, 25, 25))
                    setPadding(0, 0, 0, 0)
                    minWidth = 0
                    minHeight = 0
                    setOnClickListener { press(label) }
                }
                val buttonParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f
                ).apply {
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                }
                rowLayout.addView(button, buttonParams)
            }
            keypad.addView(rowLayout, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ))
        }
        root.addView(keypad, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 5.8f
        ))
        setContentView(root)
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
                unary { it / 100.0 }
                expressionText += key
            }
            "√" -> {
                unary { if (it < 0) throw ArithmeticException() else sqrt(it) }
                expressionText = "√($expressionText)"
            }
            "+", "−", "×", "÷" -> {
                chooseOperation(key)
                expressionText += " $key "
            }
            "=" -> {
                expressionText += " ="
                calculate()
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

    private fun calculate() {
        if (startNewNumber) return
        val second = current.toDoubleOrNull() ?: return
        val op = operation ?: return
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
        expression.text = expressionText
        display.text = current
        display.textSize = if (current.length > 12) 30f else 46f
    }

    private fun format(number: Double): String {
        if (!number.isFinite()) throw ArithmeticException()
        return BigDecimal(number.toString()).round(MathContext(12))
            .stripTrailingZeros().toPlainString()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
