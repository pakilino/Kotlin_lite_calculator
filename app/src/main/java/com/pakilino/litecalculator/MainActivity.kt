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
    private var current = "0"
    private var stored = 0.0
    private var operation: String? = null
    private var startNewNumber = true
    private var error = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(245, 245, 245)
        window.navigationBarColor = Color.rgb(245, 245, 245)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        buildCalculator()
    }

    private fun buildCalculator() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(18), dp(12), dp(12))
            setBackgroundColor(Color.rgb(250, 250, 250))
        }

        display = TextView(this).apply {
            text = "0"
            textSize = 42f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(Color.rgb(25, 25, 25))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            maxLines = 1
        }
        root.addView(display, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.4f
        ))

        val rows = listOf(
            listOf("AC", "DEL", "%", "√"),
            listOf("7", "8", "9", "÷"),
            listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "−"),
            listOf("0", ".", "=", "+")
        )

        rows.forEach { row ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            row.forEach { label ->
                val button = Button(this).apply {
                    text = label
                    textSize = 20f
                    isAllCaps = false
                    setTextColor(if (label in listOf("AC", "DEL", "%", "√", "÷", "×", "−", "+", "="))
                        Color.rgb(35, 75, 125) else Color.rgb(25, 25, 25))
                    setOnClickListener { press(label) }
                }
                rowLayout.addView(button, LinearLayout.LayoutParams(0, 0, 1f).apply {
                    height = dp(68)
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
            }
            root.addView(rowLayout, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ))
        }
        setContentView(root)
    }

    private fun press(key: String) {
        if (error && key != "AC") clear()
        when (key) {
            "AC" -> clear()
            "DEL" -> delete()
            "." -> decimal()
            "%" -> unary { it / 100.0 }
            "√" -> unary { if (it < 0) throw ArithmeticException() else sqrt(it) }
            "+", "−", "×", "÷" -> chooseOperation(key)
            "=" -> calculate()
            else -> digit(key)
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
    }

    private fun refresh() {
        display.text = current
        display.textSize = if (current.length > 12) 30f else 42f
    }

    private fun format(number: Double): String {
        if (!number.isFinite()) throw ArithmeticException()
        return BigDecimal(number.toString()).round(MathContext(12))
            .stripTrailingZeros().toPlainString()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
