package com.pakilino.litecalculator

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.tan
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.asin
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ceil

internal fun sinDegrees(degrees: Double): Double {
    val angle = ((degrees % 360.0) + 360.0) % 360.0
    return when (angle) { 0.0, 180.0 -> 0.0; 90.0 -> 1.0; 270.0 -> -1.0; else -> sin(Math.toRadians(degrees)) }
}
internal fun cosDegrees(degrees: Double): Double {
    val angle = ((degrees % 360.0) + 360.0) % 360.0
    return when (angle) { 90.0, 270.0 -> 0.0; 0.0 -> 1.0; 180.0 -> -1.0; else -> cos(Math.toRadians(degrees)) }
}
internal fun tanDegrees(degrees: Double): Double {
    val angle = ((degrees % 360.0) + 360.0) % 360.0
    if (angle == 90.0 || angle == 270.0) throw ArithmeticException()
    return if (angle == 0.0 || angle == 180.0) 0.0 else tan(Math.toRadians(degrees))
}
internal fun wrapTrailingOperand(expression: String, function: String, fallbackValue: String): String {
    val source = expression.trimEnd()
    if (source.isEmpty()) return "$function($fallbackValue)"
    var start = source.length
    if (source.endsWith(")")) {
        var depth = 0
        var open = -1
        for (i in source.lastIndex downTo 0) {
            when (source[i]) {
                ')' -> depth++
                '(' -> { depth--; if (depth == 0) { open = i; break } }
            }
        }
        if (open >= 0) {
            start = open
            var nameStart = open
            while (nameStart > 0 && (source[nameStart - 1].isLetter() || source[nameStart - 1] == '_')) nameStart--
            if (nameStart < open) start = nameStart
        }
    } else {
        val token = Regex("[+−-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[!%])?$").find(source)
        if (token != null) start = token.range.first
        else {
            val constant = listOf("π", "pi", "e").firstOrNull { source.endsWith(it) }
            if (constant != null) start = source.length - constant.length
        }
    }
    if (start >= source.length) return "$source$function($fallbackValue)"
    return source.substring(0, start) + function + "(" + source.substring(start).trim() + ")"
}
internal fun replaceTrailingNumericOperand(expression: String, currentValue: String, replacement: String): String {
    val token = Regex("[+−-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)$").find(expression)?.value
    val current = currentValue.replace("−", "-").replace(",", "")
    if (token != null && token.replace("−", "-").toBigDecimalOrNull() != null &&
        token.replace("−", "-").toBigDecimal() == current.toBigDecimalOrNull()) {
        return expression.dropLast(token.length) + replacement
    }
    val constantSuffix = listOf("π", "pi", "e").firstOrNull { expression.endsWith(it) }
    if (constantSuffix != null) return expression.dropLast(constantSuffix.length) + replacement
    return if (expression.isBlank()) replacement else expression + replacement
}

private fun inverseHyperbolicSine(value: Double): Double {
    val magnitude = kotlin.math.abs(value)
    val result = when {
        magnitude > 1e154 -> ln(magnitude) + ln(2.0)
        magnitude < 1e-8 -> magnitude
        else -> kotlin.math.ln1p(magnitude + (magnitude * magnitude) /
            (1.0 + sqrt(1.0 + magnitude * magnitude)))
    }
    return if (value < 0.0) -result else result
}

private fun inverseHyperbolicCosine(value: Double): Double {
    if (value < 1.0) throw ArithmeticException()
    val result = if (value > 1e154) ln(value) + ln(2.0)
        else kotlin.math.ln1p((value - 1.0) + sqrt((value - 1.0) * (value + 1.0)))
    return result
}

internal fun replaceTrailingNumericOperand(expression: String, currentValue: String, replacement: String): String {
    val token = Regex("[+−-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)$").find(expression)?.value
    val current = currentValue.replace("−", "-").replace(",", "")
    if (token != null && token.replace("−", "-").toBigDecimalOrNull() != null &&
        token.replace("−", "-").toBigDecimal() == current.toBigDecimalOrNull()) {
        return expression.dropLast(token.length) + replacement
    }
    val constantSuffix = listOf("π", "pi", "e").firstOrNull { expression.endsWith(it) }
    if (constantSuffix != null) return expression.dropLast(constantSuffix.length) + replacement
    return if (expression.isBlank()) replacement else expression + replacement
}

internal fun writeFileAtomically(target: File, content: String) {
    val parent = target.parentFile ?: throw IllegalArgumentException("Target file needs a parent directory")
    if (!parent.exists() && !parent.mkdirs()) throw IllegalStateException("Could not create history directory")
    val temporary = File(parent, target.name + ".tmp")
    val backup = File(parent, target.name + ".bak")
    temporary.writeText(content)
    backup.delete()
    if (target.exists()) target.copyTo(backup, overwrite = true)
    if (target.exists() && !target.delete()) throw IllegalStateException("Could not replace history file")
    if (!temporary.renameTo(target)) {
        if (backup.exists()) backup.renameTo(target)
        temporary.delete()
        throw IllegalStateException("Could not commit history file")
    }
    backup.delete()
}

internal fun removeLastExpressionToken(expression: String): String {
    val source = expression.trimEnd()
    if (source.isEmpty()) return ""
    if (source.endsWith("mod") && source.length > 3 &&
        (source[source.length - 4].isWhitespace() || source[source.length - 4] == '(')) {
        return source.dropLast(3).trimEnd()
    }
    if (source.last() in charArrayOf('+', '−', '-', '×', '*', '÷', '/')) {
        return source.dropLast(1).trimEnd()
    }
    return source.dropLast(1).trimEnd()
}

internal fun exactFactorial(n: Int): BigInteger {
    require(n in 0..170)
    var result = BigInteger.ONE
    for (value in 2..n) result = result.multiply(BigInteger.valueOf(value.toLong()))
    return result
}

internal fun roundHalfAwayFromZero(value: Double): Double =
    if (value >= 0.0) kotlin.math.floor(value + 0.5) else kotlin.math.ceil(value - 0.5)

internal fun exactCombination(n: Int, r: Int): BigInteger {
    require(n >= 0 && r >= 0 && r <= n && n <= 10000)
    val k = minOf(r, n - r)
    var result = BigInteger.ONE
    for (i in 1..k) {
        result = result.multiply(BigInteger.valueOf((n - k + i).toLong()))
            .divide(BigInteger.valueOf(i.toLong()))
    }
    return result
}

internal fun numericalDerivative(function: String, x: Double): Double {
    require(x.isFinite() && function.isNotBlank())
    val h = Math.cbrt(2.220446049250313e-16) * maxOf(1.0, kotlin.math.abs(x))
    val fm2 = MainActivity.ArithmeticParser(function, x - 2.0 * h).parse()
    val fm1 = MainActivity.ArithmeticParser(function, x - h).parse()
    val fp1 = MainActivity.ArithmeticParser(function, x + h).parse()
    val fp2 = MainActivity.ArithmeticParser(function, x + 2.0 * h).parse()
    return ((fm2 - 8.0 * fm1 + 8.0 * fp1 - fp2) / (12.0 * h)).also { require(it.isFinite()) }
}

internal fun numericalIntegral(function: String, lower: Double, upper: Double): Double {
    require(function.isNotBlank() && lower.isFinite() && upper.isFinite())
    if (lower == upper) return 0.0
    val direction = if (upper > lower) 1.0 else -1.0
    val a = minOf(lower, upper)
    val b = maxOf(lower, upper)
    fun f(x: Double): Double = MainActivity.ArithmeticParser(function, x).parse().also { require(it.isFinite()) }
    fun adaptive(
        left: Double, right: Double, fLeft: Double, fMiddle: Double, fRight: Double,
        whole: Double, tolerance: Double, depth: Int
    ): Double {
        val middle = (left + right) / 2.0
        val leftMiddle = (left + middle) / 2.0
        val rightMiddle = (middle + right) / 2.0
        val fLeftMiddle = f(leftMiddle)
        val fRightMiddle = f(rightMiddle)
        val leftArea = (middle - left) / 6.0 * (fLeft + 4.0 * fLeftMiddle + fMiddle)
        val rightArea = (right - middle) / 6.0 * (fMiddle + 4.0 * fRightMiddle + fRight)
        val refined = leftArea + rightArea
        val difference = refined - whole
        if (depth <= 0 || kotlin.math.abs(difference) <= 15.0 * tolerance) {
            return refined + difference / 15.0
        }
        return adaptive(left, middle, fLeft, fLeftMiddle, fMiddle, leftArea, tolerance / 2.0, depth - 1) +
            adaptive(middle, right, fMiddle, fRightMiddle, fRight, rightArea, tolerance / 2.0, depth - 1)
    }
    val middle = (a + b) / 2.0
    val fa = f(a)
    val fm = f(middle)
    val fb = f(b)
    val initial = (b - a) / 6.0 * (fa + 4.0 * fm + fb)
    val tolerance = 1e-10 * maxOf(1.0, kotlin.math.abs(initial))
    val result = direction * adaptive(a, b, fa, fm, fb, initial, tolerance, 20)
    return result.also { require(it.isFinite()) }
}

internal fun convertBaseValue(number: String, fromBase: Int, toBase: Int): BigInteger {
    require(fromBase in 2..36 && toBase in 2..36)
    return BigInteger(number.trim().replace("_", ""), fromBase)
}

internal fun baseArithmeticValue(
    first: String, firstBase: Int, second: String, secondBase: Int, operation: String
): BigInteger {
    require(firstBase in 2..36 && secondBase in 2..36)
    val a = BigInteger(first.trim(), firstBase)
    val b = BigInteger(second.trim(), secondBase)
    return when (operation) {
        "B+" -> a.add(b)
        "B−" -> a.subtract(b)
        "B×" -> a.multiply(b)
        "B÷" -> {
            require(b != BigInteger.ZERO)
            val quotientAndRemainder = a.divideAndRemainder(b)
            require(quotientAndRemainder[1] == BigInteger.ZERO) { "Division must be exact." }
            quotientAndRemainder[0]
        }
        else -> throw IllegalArgumentException("Unknown base operation")
    }
}

class MainActivity : Activity() {
    private lateinit var display: TextView
    private lateinit var expression: TextView
    private lateinit var historyButton: TextView
    private lateinit var prefs: android.content.SharedPreferences
    private var current = "0"
    private var stored = 0.0
    private var operation: String? = null
    private var startNewNumber = true
    private var error = false
    private var expressionText = ""
    private var equalsConfirmed = false

    private data class HistoryEntry(val expression: String, val result: String, val time: Long, var label: String = "")
    private val history = mutableListOf<HistoryEntry>()
    private val historyFile: File by lazy { File(filesDir, "calculation_history.json") }
    private val maxHistoryEntries = 5000

    private var autoCalculate = true
    private var thousandsSeparators = true
    private var longPressZeros = true
    private var showDateTime = true
    private var vibrationEnabled = false
    private var soundEnabled = false
    private var boundaryLevel = 2
    private var buttonFontSize = 25
    private var displayFontSize = 40
    private var decimalPrecision = 12
    private var copyPasteEnabled = true
    private var pastedExpression = false
    private var scientificMode = false
    private var secondFunctions = false
    private var hyperbolicFunctions = false
    private var secondButton: Button? = null
    private var hypButton: Button? = null
    private var lastAnswer = "0"
    private var lastAnswerDecimal: BigDecimal? = BigDecimal.ZERO

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        prefs = getSharedPreferences("calculator_settings", MODE_PRIVATE)
        loadSettings()
        loadHistory()
        buildCalculator()
    }

    private fun loadSettings() {
        autoCalculate = prefs.getBoolean("autoCalculate", true)
        thousandsSeparators = prefs.getBoolean("thousandsSeparators", true)
        longPressZeros = prefs.getBoolean("longPressZeros", true)
        showDateTime = prefs.getBoolean("showDateTime", true)
        vibrationEnabled = prefs.getBoolean("vibrationEnabled", false)
        soundEnabled = prefs.getBoolean("soundEnabled", false)
        boundaryLevel = prefs.getInt("boundaryLevel", 2).coerceIn(1, 3)
        buttonFontSize = prefs.getInt("buttonFontSize", 25).coerceIn(18, 36)
        displayFontSize = prefs.getInt("displayFontSize", 40).coerceIn(28, 52)
        decimalPrecision = prefs.getInt("decimalPrecision", 12).coerceIn(6, 16)
        copyPasteEnabled = prefs.getBoolean("copyPasteEnabled", true)
        scientificMode = prefs.getBoolean("scientificMode", false)
    }

    private fun saveSettings() {
        prefs.edit().putBoolean("autoCalculate", autoCalculate)
            .putBoolean("thousandsSeparators", thousandsSeparators)
            .putBoolean("longPressZeros", longPressZeros)
            .putBoolean("showDateTime", showDateTime)
            .putBoolean("vibrationEnabled", vibrationEnabled)
            .putBoolean("soundEnabled", soundEnabled)
            .putInt("boundaryLevel", boundaryLevel)
            .putInt("buttonFontSize", buttonFontSize)
            .putInt("displayFontSize", displayFontSize)
            .putInt("decimalPrecision", decimalPrecision)
            .putBoolean("copyPasteEnabled", copyPasteEnabled)
            .putBoolean("scientificMode", scientificMode).apply()
    }

    private fun toggleScientificMode() {
        scientificMode = !scientificMode
        saveSettings()
        buildCalculator()
    }

    private fun buildCalculator() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0,0,0,0); setBackgroundColor(Color.BLACK) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Color.BLACK) }
        historyButton = TextView(this).apply {
            textSize = 16f; gravity = Gravity.CENTER_VERTICAL or Gravity.START; setTextColor(Color.WHITE)
            setPadding(dp(12),0,dp(12),0); setBackgroundColor(Color.BLACK); setOnClickListener { showHistory() }
        }
        top.addView(historyButton, LinearLayout.LayoutParams(0,dp(46),1f))
        val menu = TextView(this).apply {
            text = "☰"; textSize = 30f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            setPadding(dp(12),0,dp(16),0); setBackgroundColor(Color.BLACK); contentDescription = "Settings"
            setOnClickListener { showSettings() }
        }
        top.addView(menu, LinearLayout.LayoutParams(dp(58),dp(46)))
        root.addView(top)

        val area = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0,dp(4),0,0); setBackgroundColor(Color.BLACK) }
        expression = TextView(this).apply {
            text = ""; textSize = displayFontSize.toFloat(); gravity = Gravity.END or Gravity.BOTTOM
            setTextColor(Color.WHITE); maxLines = Int.MAX_VALUE; includeFontPadding = false; setPadding(dp(10),dp(4),dp(10),dp(4))
            if (copyPasteEnabled) { setTextIsSelectable(true); setOnLongClickListener { showDisplayClipboardMenu(this,true); true } }
            background = outlinedBlackBackground()
        }
        area.addView(expression, LinearLayout.LayoutParams(-1,0,3f))
        display = TextView(this).apply {
            text = "0"; textSize = displayFontSize.toFloat(); gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(Color.WHITE); maxLines = 1; includeFontPadding = false; setPadding(dp(10),dp(4),dp(10),dp(4))
            if (copyPasteEnabled) { setTextIsSelectable(true); setOnLongClickListener { showDisplayClipboardMenu(this,false); true } }
            background = outlinedBlackBackground()
        }
        area.addView(display, LinearLayout.LayoutParams(-1,0,1f))
        root.addView(area, LinearLayout.LayoutParams(-1,0,4.2f))

        val rows = if (scientificMode) listOf(
            listOf("","","","","→"),
            listOf("2nd","HYP","sin","cos","tan"),
            listOf("log","ln","x²","√x","nCr"),
            listOf("x^y","n!","EXP","floor","ceil"),
            listOf("π","e","mod","abs","logₐ"),
            listOf("Ans","sin⁻¹","cos⁻¹","tan⁻¹","1/x"),
            listOf("round","d/dx","∫","∫ₐᵇ","xⁿ"),
            listOf("BASE","B+","B−","B×","B÷")
        ) else listOf(
            listOf("AC","DEL","%","(",")","→"),
            listOf("7","8","9","÷"),
            listOf("4","5","6","×"),
            listOf("1","2","3","−"),
            listOf("0",".","=","+")
        )
        val keypad = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0,0,0,0); setBackgroundColor(Color.BLACK) }
        rows.forEach { row ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0,0,0,0); setBackgroundColor(Color.BLACK) }
            row.forEach { key ->
                val b = Button(this).apply {
                    text = key; textSize = buttonFontSize.toFloat(); isAllCaps = false; setTextColor(Color.WHITE)
                    if (key.isEmpty()) { visibility = View.INVISIBLE; isEnabled = false }
                    setPadding(0,0,0,0); minWidth = 0; minHeight = 0; elevation = 0f
                    backgroundTintList = null
                    background = outlinedBlackBackground()
                    if (key == "2nd") { secondButton=this; refreshToggleButton(this,secondFunctions) }
                    if (key == "HYP") { hypButton=this; refreshToggleButton(this,hyperbolicFunctions) }
                    setOnClickListener { press(key) }
                    if (key in listOf("2","3","4","5","6","7","8","9")) setOnLongClickListener {
                        if (longPressZeros) insertZeros(key.toInt()); true
                    }
                }
                line.addView(b, LinearLayout.LayoutParams(0,-1,1f))
            }
            keypad.addView(line, LinearLayout.LayoutParams(-1,0,1f))
        }
        root.addView(keypad, LinearLayout.LayoutParams(-1,0,5.8f).apply { topMargin = -dp(2) })
        setContentView(root)
        refresh()
    }

    private fun commitDialogResult(expression: String, result: String, decimalValue: BigDecimal? = result.toBigDecimalOrNull()) {
        expressionText = expression
        current = result
        lastAnswer = result
        lastAnswerDecimal = decimalValue
        stored = (decimalValue?.toDouble() ?: result.toDoubleOrNull() ?: Double.NaN)
            .takeIf { it.isFinite() } ?: Double.NaN
        operation = null
        startNewNumber = true
        equalsConfirmed = true
        addHistory(expression, result)
        afterInput()
    }

    private fun currentExpressionValue(): Pair<String, Double> {
        val entered = expressionText.trim().removeSuffix("=").trim()
        val source = entered.ifEmpty { current.replace(",", "").trim() }
        require(source.isNotEmpty()) { "Enter a value first." }
        val value = ArithmeticParser(source).parse()
        require(value.isFinite())
        return source to value
    }

    private fun showCalculationError(message: String = "Check the entered values and make sure the operation is mathematically valid.") {
        AlertDialog.Builder(this).setTitle("Calculation error").setMessage(message)
            .setPositiveButton("OK", null).show().also { styleDialog(it) }
    }

    private fun showExponentDialog() {
        val (source, baseValue) = try { currentExpressionValue() } catch (_: Exception) { showCalculationError("Enter a valid expression first."); return }
        val baseText = if (source.matches(Regex("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)"))) source else "($source)"
        val field=EditText(this).apply { setText("3"); setTextColor(Color.WHITE); hint="Exponent"; inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED; background=outlinedBlackBackground() }
        val box=LinearLayout(this).apply { setPadding(dp(20),dp(8),dp(20),dp(4)); addView(field,LinearLayout.LayoutParams(-1,dp(52))) }
        AlertDialog.Builder(this).setTitle("Scientific notation").setMessage("Multiply $baseText by 10 raised to the exponent.")
            .setView(box).setPositiveButton("APPLY") { _,_ ->
                try {
                    val exponent=field.text.toString().toInt()
                    require(exponent in -308..308)
                    val value=baseValue*10.0.pow(exponent)
                    require(value.isFinite())
                    commitDialogResult("$baseText × 10^$exponent", format(value), value.toBigDecimal())
                } catch (_:Exception) { showCalculationError("Enter an exponent from −308 to 308 and make sure the result is finite.") }
            }.setNegativeButton("CANCEL",null).show().also { styleDialog(it) }
    }

    private fun showScientificBinaryDialog(key:String) {
        val (source, a) = try { currentExpressionValue() } catch (_: Exception) { showCalculationError("Enter a valid expression first."); return }
        val left = if (source.matches(Regex("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)"))) source else "($source)"
        val field=EditText(this).apply { setText("2"); setTextColor(Color.WHITE); hint=if(key=="mod") "Second number" else "Exponent"; inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED; background=outlinedBlackBackground() }
        val box=LinearLayout(this).apply { setPadding(dp(20),dp(8),dp(20),dp(4)); addView(field,LinearLayout.LayoutParams(-1,dp(52))) }
        AlertDialog.Builder(this).setTitle(if(key=="mod") "Remainder" else "Power").setMessage("$left $key …")
            .setView(box).setPositiveButton("CALCULATE") { _,_ ->
                try {
                    val b=field.text.toString().toDouble()
                    val result=if(key=="mod") { require(b!=0.0); a%b } else a.pow(b)
                    require(result.isFinite())
                    val expressionOperator = if (key == "mod") "mod" else "^"
                    commitDialogResult("$left $expressionOperator $b", format(result), result.toBigDecimal())
                } catch (_:Exception) {
                    showCalculationError(if(key=="mod") "The second number must be valid and cannot be zero." else "Enter a valid exponent and make sure the result is finite.")
                }
            }.setNegativeButton("CANCEL",null).show().also { styleDialog(it) }
    }

    private fun showCombinationDialog() {
        val fields=baseDialogFields(listOf("n (total items)","r (items selected)"),listOf("5","2"))
        AlertDialog.Builder(this).setTitle("Combination (nCr)").setView(fields.first)
            .setPositiveButton("CALCULATE") { _,_ ->
                try {
                    val n=fields.second[0].text.toString().toInt()
                    val r=fields.second[1].text.toString().toInt()
                    require(n>=0 && r>=0 && r<=n && n<=10000)
                    val result = exactCombination(n, r)
                    commitDialogResult("$n nCr $r", result.toString(), BigDecimal(result))
                } catch (_:Exception) { showCalculationError("Enter whole numbers with 0 ≤ r ≤ n. The total n cannot exceed 10,000.") }
            }.setNegativeButton("CANCEL",null).show().also { styleDialog(it) }
    }

    private fun showLogBaseDialog() {
        val (source, value) = try { currentExpressionValue() } catch (_: Exception) { showCalculationError("Enter a valid expression first."); return }
        val fields=baseDialogFields(listOf("Number","Logarithm base"),listOf(format(value),"2"))
        AlertDialog.Builder(this).setTitle("Logarithm with a chosen base").setView(fields.first)
            .setPositiveButton("CALCULATE") { _,_ ->
                try {
                    val number=fields.second[0].text.toString().toDouble()
                    val base=fields.second[1].text.toString().toDouble()
                    require(number>0 && base>0 && base!=1.0)
                    val result=ln(number)/ln(base)
                    commitDialogResult("log base $base of $source", format(result), result.toBigDecimal())
                } catch (_:Exception) { showCalculationError("The number and logarithm base must be positive, and the base cannot be 1.") }
            }.setNegativeButton("CANCEL",null).show().also { styleDialog(it) }
    }

    private fun showCalculusDialog(integral:Boolean, boundedIntegral:Boolean = true) {
        val labels=when {
            !integral -> listOf("Function in x (e.g. x^2)","Evaluate at x")
            boundedIntegral -> listOf("Function in x (e.g. x^2)","Lower limit","Upper limit")
            else -> listOf("Function in x (e.g. x^2)","Upper limit (lower limit is 0)")
        }
        val defaults=when {
            !integral -> listOf("x^2","2")
            boundedIntegral -> listOf("x^2","0","1")
            else -> listOf("x^2","1")
        }
        val fields=baseDialogFields(labels,defaults)
        val title = when {
            !integral -> "Numerical derivative"
            boundedIntegral -> "Definite numerical integration"
            else -> "Numerical integration from zero"
        }
        AlertDialog.Builder(this).setTitle(title)
            .setMessage(if (integral && !boundedIntegral) "Calculates the integral from 0 to the upper limit. Use x, +, −, ×, ÷, powers and parentheses."
                else "Use x, +, −, ×, ÷, powers and parentheses.")
            .setView(fields.first)
            .setPositiveButton("CALCULATE") { _,_ ->
                try {
                    val function=fields.second[0].text.toString().trim()
                    require(function.isNotEmpty())
                    val result:Double
                    if(integral) {
                        val a=if (boundedIntegral) fields.second[1].text.toString().toDouble() else 0.0
                        val b=fields.second[if (boundedIntegral) 2 else 1].text.toString().toDouble()
                        require(a.isFinite() && b.isFinite())
                        result = numericalIntegral(function, a, b)
                        expressionText="∫[$a,$b] $function dx"
                    } else {
                        val x=fields.second[1].text.toString().toDouble()
                        result = numericalDerivative(function, x)
                        expressionText="d/dx($function) at x=$x"
                    }
                    commitDialogResult(expressionText, format(result), result.toBigDecimal())
                } catch (_:Exception) {
                    AlertDialog.Builder(this).setTitle("Calculation error")
                        .setMessage("Check the function and input values. The function must be valid over the selected interval.")
                        .setPositiveButton("OK",null).show().also { styleDialog(it) }
                }
            }.setNegativeButton("CANCEL",null).show().also { styleDialog(it) }
    }

    private fun showBaseConversion() {
        val fields = baseDialogFields(listOf("Number to convert", "From base (2–36)", "To base (2–36)"), listOf("1010", "2", "10"))
        AlertDialog.Builder(this).setTitle("Base conversion")
            .setView(fields.first)
            .setPositiveButton("CONVERT") { _, _ ->
                try {
                    val number = fields.second[0].text.toString().trim().replace("_", "")
                    val from = fields.second[1].text.toString().toInt()
                    val to = fields.second[2].text.toString().toInt()
                    require(from in 2..36 && to in 2..36)
                    val value = convertBaseValue(number, from, to)
                    val answer = value.toString(to).uppercase(Locale.ROOT)
                    commitDialogResult("$number (base $from) → (base $to)", answer, BigDecimal(value))
                } catch (_: Exception) {
                    showBaseError()
                }
            }.setNegativeButton("CANCEL", null).show().also { styleDialog(it) }
    }

    private fun showBaseArithmetic(operationKey: String) {
        val fields = baseDialogFields(
            listOf("First number", "First base (2–36)", "Second number", "Second base (2–36)", "Answer base (2–36)"),
            listOf("1010", "2", "A", "16", "10")
        )
        val symbol = when (operationKey) { "B+" -> "+"; "B−" -> "−"; "B×" -> "×"; else -> "÷" }
        AlertDialog.Builder(this).setTitle("Base arithmetic: $symbol")
            .setView(fields.first)
            .setPositiveButton("CALCULATE") { _, _ ->
                try {
                    val aText = fields.second[0].text.toString().trim()
                    val aBase = fields.second[1].text.toString().toInt()
                    val bText = fields.second[2].text.toString().trim()
                    val bBase = fields.second[3].text.toString().toInt()
                    val outBase = fields.second[4].text.toString().toInt()
                    require(aBase in 2..36 && bBase in 2..36 && outBase in 2..36)
                    val result = baseArithmeticValue(aText, aBase, bText, bBase, operationKey)
                    val answer = result.toString(outBase).uppercase(Locale.ROOT)
                    commitDialogResult("$aText (base $aBase) $symbol $bText (base $bBase)", answer, BigDecimal(result))
                } catch (_: Exception) {
                    showBaseError()
                }
            }.setNegativeButton("CANCEL", null).show().also { styleDialog(it) }
    }

    private fun baseDialogFields(labels: List<String>, defaults: List<String>): Pair<LinearLayout, List<EditText>> {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
            setBackgroundColor(Color.BLACK)
        }
        val inputs = labels.mapIndexed { index, label ->
            val field = EditText(this).apply {
                hint = label
                setText(defaults[index])
                setTextColor(Color.WHITE)
                setHintTextColor(Color.LTGRAY)
                inputType = android.text.InputType.TYPE_CLASS_TEXT
                background = outlinedBlackBackground()
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }
            body.addView(field, LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(7) })
            field
        }
        return body to inputs
    }

    private fun showBaseError() {
        AlertDialog.Builder(this).setTitle("Invalid base calculation")
            .setMessage("Use valid whole numbers and bases from 2 to 36. Division must produce a whole-number result.")
            .setPositiveButton("OK", null).show().also { styleDialog(it) }
    }

    private fun insertZeros(count: Int) {
        beginFresh()
        val zeros = "0".repeat(count)
        current = if (startNewNumber || current == "0") zeros else current + zeros
        startNewNumber = false
        expressionText += zeros
        afterInput()
    }

    private fun press(key: String) {
        if (error && key != "AC") clear()
        when (key) {
            "→","←" -> { toggleScientificMode(); return }
            "BASE" -> { showBaseConversion(); return }
            "B+","B−","B×","B÷" -> { showBaseArithmetic(key); return }
            "2nd" -> { secondFunctions = !secondFunctions; updateScientificToggleColours(); afterInput(); return }
            "HYP" -> { hyperbolicFunctions = !hyperbolicFunctions; updateScientificToggleColours(); afterInput(); return }
            "nCr" -> { showCombinationDialog(); return }
            "logₐ" -> { showLogBaseDialog(); return }
            "x^y","xⁿ","mod" -> { showScientificBinaryDialog(key); return }
            "Ans" -> {
                val recalled = lastAnswerDecimal?.stripTrailingZeros()?.toPlainString() ?: lastAnswer
                current = recalled
                expressionText = recalled
                stored = recalled.toDoubleOrNull() ?: 0.0
                operation = null
                startNewNumber = true
                equalsConfirmed = true
                pastedExpression = false
                afterInput()
                return
            }
            "d/dx" -> { showCalculusDialog(false); return }
            "∫" -> { showCalculusDialog(true, false); return }
            "∫ₐᵇ" -> { showCalculusDialog(true, true); return }
            "EXP" -> { showExponentDialog(); return }
            "," -> { expressionText += ","; afterInput(); return }
            "(" -> { beginFresh(); expressionText += "("; current = "0"; startNewNumber = true }
            ")" -> { expressionText += ")"; startNewNumber = true }
            "AC" -> clear()
            "DEL" -> if (equalsConfirmed) clear() else delete()
            "." -> { beginFresh(); decimal(); if (!expressionText.endsWith(".")) expressionText += "." }
            "%" -> { beginFresh(); if (expressionText.isNotBlank() && !expressionText.endsWith("%")) expressionText += "%"; startNewNumber = true; equalsConfirmed = false }
            "π","e" -> {
                beginFresh()
                val constant = format(if (key == "π") Math.PI else Math.E)
                val hadOperand = !startNewNumber && expressionText.isNotBlank()
                expressionText += (if (hadOperand) "*" else "") + key
                current = constant
                lastAnswer = current
                lastAnswerDecimal = current.toBigDecimalOrNull()
                startNewNumber = true
                equalsConfirmed = false
                afterInput()
                return
            }
            "√","√x","∛","⁴√","sin","cos","tan","asin","acos","atan","sin⁻¹","cos⁻¹","tan⁻¹",
            "sinh","cosh","tanh","asinh","acosh","atanh",
            "ln","log","log₂","exp","10ˣ","eˣ","x²","x³","1/x","abs","round",
            "|x|","n!","floor","ceil" -> {
                val function = when (key) {
                    "√x" -> "√"
                    "sin⁻¹" -> "asin"
                    "cos⁻¹" -> "acos"
                    "tan⁻¹" -> "atan"
                    "abs" -> "abs"
                    "n!" -> "x!"
                    "sin" -> if (secondFunctions && hyperbolicFunctions) "asinh" else if (secondFunctions) "asin" else if (hyperbolicFunctions) "sinh" else "sin"
                    "cos" -> if (secondFunctions && hyperbolicFunctions) "acosh" else if (secondFunctions) "acos" else if (hyperbolicFunctions) "cosh" else "cos"
                    "tan" -> if (secondFunctions && hyperbolicFunctions) "atanh" else if (secondFunctions) "atan" else if (hyperbolicFunctions) "tanh" else "tan"
                    "log" -> if (secondFunctions) "10ˣ" else "log"
                    "ln" -> if (secondFunctions) "eˣ" else "ln"
                    "x²" -> if (secondFunctions) "x³" else "x²"
                    else -> key
                }
                val constantOperand = expressionText.endsWith("π") || expressionText.endsWith("pi") || expressionText.endsWith("e")
                val hasCurrentOperand = !startNewNumber || constantOperand || equalsConfirmed
                if (key in listOf("sin","cos","tan","sin⁻¹","cos⁻¹","tan⁻¹","asin","acos","atan","sinh","cosh","tanh","asinh","acosh","atanh")) {
                    if (hasCurrentOperand && current.toDoubleOrNull() != null) {
                        applyScientific(function)
                    } else {
                        beginFresh()
                        expressionText += function + "("
                        current = "0"
                        startNewNumber = true
                        equalsConfirmed = false
                    }
                    secondFunctions = false
                    updateScientificToggleColours()
                    afterInput()
                    return
                }
                if (!hasCurrentOperand && operation != null) {
                    val parserFunction = when (function) {
                        "√" -> "sqrt"; "∛" -> "cbrt"; "⁴√" -> "fourthroot"
                        "10ˣ" -> "tenpow"; "eˣ" -> "exp"; "x²" -> "square"; "x³" -> "cube"
                        "1/x" -> "recip"; "abs" -> "abs"; "|x|" -> "abs"; "log₂" -> "log2"; "x!" -> "fact"
                        else -> function
                    }
                    expressionText += parserFunction + "("
                    current = "0"
                    startNewNumber = true
                    equalsConfirmed = false
                    secondFunctions = false
                    updateScientificToggleColours()
                    afterInput()
                    return
                }
                secondFunctions = false
                updateScientificToggleColours()
                applyScientific(function); afterInput(); return
            }
            "+","−","×","÷","x^y","xⁿ","mod" -> {
                if ((key == "+" || key == "−") && expressionText.isBlank() &&
                    operation == null && (current == "0" || startNewNumber)) {
                    expressionText = key
                    current = if (key == "−") "-0" else "0"
                    startNewNumber = true
                    equalsConfirmed = false
                } else if ((key == "+" || key == "−") && operation != null && startNewNumber) {
                    if (key == "+") {
                        expressionText = expressionText.trimEnd().removeSuffix("−").removeSuffix("+").trimEnd() + " +"
                        operation = "+"
                        current = "0"
                    } else {
                        expressionText = expressionText.trimEnd() + " −"
                        current = "-0"
                    }
                    startNewNumber = true
                    equalsConfirmed = false
                } else {
                    if (equalsConfirmed) {
                        val recalled = lastAnswerDecimal?.stripTrailingZeros()?.toPlainString() ?: current
                        expressionText = recalled
                        current = recalled
                        equalsConfirmed = false
                    }
                    val op = when (key) { "x^y","xⁿ" -> "^"; "mod" -> "mod"; else -> key }
                    if (operation != null && startNewNumber) {
                        val trimmed = expressionText.trimEnd()
                        val hasTrailingOperator = listOf("+", "−", "×", "÷", "mod").any { trimmed.endsWith(it) }
                        if (hasTrailingOperator) {
                            expressionText = trimmed.removeSuffix("mod").trimEnd()
                                .removeSuffix("×").removeSuffix("÷").removeSuffix("−").removeSuffix("+").trimEnd()
                            operation = null
                        } else {
                            val completedValue = try { ArithmeticParser(trimmed).parse() } catch (_: Exception) { null }
                            if (completedValue != null && completedValue.isFinite()) {
                                current = format(completedValue)
                                stored = completedValue
                                expressionText = current
                                operation = null
                            }
                        }
                    }
                    chooseOperation(op)
                    if (expressionText.isNotEmpty() && operation == op) expressionText = expressionText.trimEnd() + " " + key + " "
                }
            }
            "=" -> confirmResult()
            else -> {
                if (scientificMode) return
                beginFresh(); digit(key); expressionText += key
            }
        }
        afterInput()
    }

    private fun beginFresh() { if (equalsConfirmed) clear() }
    private fun refreshToggleButton(button: Button, active: Boolean) {
        val shade = when(boundaryLevel) { 1 -> 58; 2 -> 82; else -> 112 }
        button.backgroundTintList = null
        button.background = GradientDrawable().apply {
            setColor(if(active) Color.RED else Color.BLACK)
            setStroke(dp(boundaryLevel), Color.rgb(shade,shade,shade))
        }
        button.setTextColor(Color.WHITE)
    }
    private fun updateScientificToggleColours() {
        secondButton?.let { refreshToggleButton(it,secondFunctions) }
        hypButton?.let { refreshToggleButton(it,hyperbolicFunctions) }
    }
    private fun completeOpenBrackets(source:String):String {
        var depth=0
        source.forEach { if(it=='(') depth++ else if(it==')' && depth>0) depth-- }
        return source + ")".repeat(depth)
    }
    private fun afterInput() {
        if (vibrationEnabled) try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (android.os.Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(18,VibrationEffect.DEFAULT_AMPLITUDE))
            else { @Suppress("DEPRECATION") v.vibrate(18) }
        } catch (_: Exception) {}
        if (soundEnabled) try {
            val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_SYSTEM,35)
            tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP,35); tone.release()
        } catch (_: Exception) {}
        refresh()
    }
    private fun digit(v: String) {
        current = when {
            startNewNumber && current == "-0" -> "-$v"
            startNewNumber || current == "0" -> v
            else -> current + v
        }
        startNewNumber = false
    }
    private fun decimal() {
        if (startNewNumber) {
            current = if (current == "-0") "-0." else "0."
            startNewNumber = false
        } else if (!current.contains(".")) current += "."
    }
    private fun chooseOperation(op: String) {
        val currentValue = current.replace(",", "").toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: lastAnswerDecimal?.toDouble()?.takeIf { it.isFinite() }
            ?: run { current = "Error"; error = true; return }
        val value = if (operation == null && expressionText.isNotBlank()) {
            try { ArithmeticParser(expressionText.trim()).parse().takeIf { it.isFinite() } ?: currentValue }
            catch (_: Exception) { currentValue }
        } else currentValue
        if (operation != null && !startNewNumber) {
            val result = evaluate(stored,currentValue,operation!!) ?: return
            stored=result; current=format(result)
        } else stored=value
        operation=op; startNewNumber=true
    }
    private fun evaluate(a: Double,b: Double,op: String): Double? = try {
        val n = when(op) { "+" -> a+b; "−" -> a-b; "×" -> a*b; "÷" -> if (b==0.0) throw ArithmeticException() else a/b; "^" -> a.pow(b); "mod" -> if (b==0.0) throw ArithmeticException() else a%b; else -> b }
        if (n.isFinite()) n else null
    } catch (_: Exception) { null }
    private fun preview(): String? {
        if (error || !autoCalculate) return null
        val source=expressionText.trim().removeSuffix("=").trim()
        if(source.isNotEmpty()) try { return format(ArithmeticParser(source).parse()) } catch (_:Exception) {}
        if(operation==null || startNewNumber) return null
        return current.toDoubleOrNull()?.let { evaluate(stored,it,operation!!)?.let { n -> format(n) } }
    }
    private fun confirmResult() {
        if (equalsConfirmed) return
        val trimmedExpression = expressionText.trimStart()
        val requiresParser = pastedExpression || expressionText.contains("(") || expressionText.contains(")") ||
            expressionText.contains("%") || expressionText.contains("^") || expressionText.contains("mod") ||
            (operation == null && (trimmedExpression.startsWith("-") || trimmedExpression.startsWith("−") ||
                trimmedExpression.startsWith("+") || expressionText.any { it.isLetter() }))
        if (requiresParser) {
            try {
                val completed = completeOpenBrackets(expressionText.trim())
                val result = ArithmeticParser(completed).parse()
                val saved = completed
                current = format(result)
                lastAnswer = current
                lastAnswerDecimal = result.toBigDecimal()
                stored = result
                operation = null
                startNewNumber = true
                expressionText = saved + " ="
                addHistory(saved, current)
                equalsConfirmed = true
                pastedExpression = false
                return
            } catch (_: Exception) {
                current = "Error"
                error = true
                return
            }
        }
        val op=operation
        if (op==null) {
            if (expressionText.isNotBlank() && !equalsConfirmed) { addHistory(expressionText,current); expressionText += " ="; equalsConfirmed=true; pastedExpression=false }
            return
        }
        val second=current.toDoubleOrNull() ?: return
        val result=evaluate(stored,second,op)
        if (result==null) { current="Error"; error=true; return }
        val saved=expressionText.trim()
        current=format(result); lastAnswer=current; lastAnswerDecimal=result.toBigDecimal(); stored=result; operation=null; startNewNumber=true
        expressionText=saved+" ="
        if (!equalsConfirmed) addHistory(saved,current)
        equalsConfirmed=true
    }
    private fun applyScientific(key: String) {
        try {
            if (equalsConfirmed) {
                expressionText = current.replace(",", "")
                operation = null
                equalsConfirmed = false
            }
            if (key == "x!") {
                val raw = current.replace(",", "")
                val number = raw.toBigDecimalOrNull() ?: throw ArithmeticException()
                require(number.stripTrailingZeros().scale() <= 0)
                val n = number.toBigIntegerExact()
                require(n >= BigInteger.ZERO && n <= BigInteger.valueOf(170))
                val exact = exactFactorial(n.toInt())
                val result = exact.toString()
                current = result
                lastAnswer = result
                lastAnswerDecimal = BigDecimal(exact)
                expressionText = wrapTrailingOperand(expressionText, "fact", raw)
                startNewNumber = true
                equalsConfirmed = false
                return
            }
            val value = current.toDoubleOrNull() ?: return
            val result = when (key) {
                "√" -> if (value < 0.0) throw ArithmeticException() else sqrt(value)
                "∛" -> Math.cbrt(value)
                "⁴√" -> if (value < 0.0) throw ArithmeticException() else sqrt(sqrt(value))
                "sin" -> sinDegrees(value)
                "cos" -> cosDegrees(value)
                "tan" -> tanDegrees(value)
                "asin" -> Math.toDegrees(asin(value))
                "acos" -> Math.toDegrees(acos(value))
                "atan" -> Math.toDegrees(atan(value))
                "sinh" -> kotlin.math.sinh(value)
                "cosh" -> kotlin.math.cosh(value)
                "tanh" -> kotlin.math.tanh(value)
                "asinh" -> inverseHyperbolicSine(value)
                "acosh" -> inverseHyperbolicCosine(value)
                "atanh" -> if (value <= -1.0 || value >= 1.0) throw ArithmeticException() else 0.5*(kotlin.math.ln1p(value)-kotlin.math.ln1p(-value))
                "ln" -> if (value <= 0.0) throw ArithmeticException() else ln(value)
                "log" -> if (value <= 0.0) throw ArithmeticException() else log10(value)
                "log₂" -> if (value <= 0.0) throw ArithmeticException() else ln(value)/ln(2.0)
                "exp" -> Math.exp(value)
                "10ˣ" -> 10.0.pow(value)
                "eˣ" -> Math.exp(value)
                "x²" -> value * value
                "x³" -> value * value * value
                "1/x" -> if (value == 0.0) throw ArithmeticException() else 1.0 / value
                "abs", "|x|" -> kotlin.math.abs(value)
                "x!" -> {
                    if (value < 0.0 || value > 170.0 || value % 1.0 != 0.0) throw ArithmeticException()
                    (2..value.toInt()).fold(1.0) { acc, n -> acc*n }
                }
                "floor" -> floor(value)
                "ceil" -> ceil(value)
                "round" -> roundHalfAwayFromZero(value)
                else -> value
            }
            current = format(result)
            lastAnswer = current
            lastAnswerDecimal = current.toBigDecimalOrNull()
            val parserFunction = when (key) {
                "√" -> "sqrt"; "∛" -> "cbrt"; "⁴√" -> "fourthroot"
                "10ˣ" -> "tenpow"; "eˣ" -> "exp"; "x²" -> "square"; "x³" -> "cube"
                "1/x" -> "recip"; "abs", "|x|" -> "abs"; "x!" -> "fact"; "log₂" -> "log2"
                else -> key
            }
            expressionText = wrapTrailingOperand(expressionText, parserFunction, format(value))
            startNewNumber = true
            equalsConfirmed = false
        } catch (_: Exception) {
            current = "Error"
            error = true
        }
    }

    internal class ArithmeticParser(source: String, private val xValue: Double = 0.0) {
        private val input=source.replace(",","").replace(" ","").replace("=","").replace("−","-").replace("×","*").replace("÷","/").replace("π","pi")
        private var position=0
        private data class Value(val number:Double,val percent:Boolean=false)
        fun parse():Double {
            val result=expression().number
            if(position!=input.length || !result.isFinite()) throw IllegalArgumentException("Invalid expression")
            return result
        }
        private fun expression():Value {
            var left=term()
            while(position<input.length && (input[position]=='+' || input[position]=='-')) {
                val op=input[position++]; val right=term()
                val result=if(right.percent && !left.percent) {
                    if(op=='+') left.number+left.number*right.number else left.number-left.number*right.number
                } else if(op=='+') left.number+right.number else left.number-right.number
                left=Value(result,left.percent && right.percent)
                if(!result.isFinite()) throw ArithmeticException()
            }
            return left
        }
        private fun term():Value {
            var left=unary()
            while(position<input.length) {
                val c=input[position]
                val isMod=input.startsWith("mod",position)
                val implicit=c=='(' || c=='x' || c=='X' || c.isDigit() || c.isLetter() || c=='π'
                if(c=='*' || c=='/' || isMod || implicit) {
                    if(c=='*' || c=='/') position++ else if(isMod) position+=3
                    val right=unary()
                    val result=when { c=='/' -> left.number/right.number; isMod -> left.number%right.number; else -> left.number*right.number }
                    if(!result.isFinite()) throw ArithmeticException()
                    left=Value(result)
                } else break
            }
            return left
        }
        private fun unary():Value {
            if(position<input.length && input[position]=='+') { position++; return unary() }
            if(position<input.length && input[position]=='-') {
                position++
                val value = unary()
                return Value(-value.number, value.percent)
            }
            return power()
        }
        private fun power():Value {
            var left=factor()
            if(position<input.length && input[position]=='^') { position++; left=Value(left.number.pow(unary().number)) }
            return left
        }
        private fun factor():Value {
            if(position>=input.length) throw IllegalArgumentException("Missing value")
            if(input[position]=='+') { position++; return factor() }
            if(input[position]=='-') { position++; return Value(-factor().number) }
            if(input[position]=='(') {
                position++; val v=expression()
                if(position>=input.length || input[position]!=')') throw IllegalArgumentException("Missing )")
                position++; return postfix(v)
            }
            if(input[position]=='x' || input[position]=='X') { position++; return postfix(Value(xValue)) }
            if(input[position].isLetter()) {
                val start=position
                while(position<input.length && input[position].isLetterOrDigit()) position++
                val name=input.substring(start,position).lowercase(Locale.ROOT)
                if(name=="pi") return postfix(Value(Math.PI))
                if(name=="e") return postfix(Value(Math.E))
                if(position>=input.length || input[position]!='(') throw IllegalArgumentException("Function needs parentheses")
                position++
                val arg=expression().number
                if(position>=input.length || input[position]!=')') throw IllegalArgumentException("Missing )")
                position++
                val result=when(name) {
                    "sin" -> sinDegrees(arg); "cos" -> cosDegrees(arg); "tan" -> tanDegrees(arg)
                    "asin" -> Math.toDegrees(asin(arg)); "acos" -> Math.toDegrees(acos(arg)); "atan" -> Math.toDegrees(atan(arg))
                    "sinh" -> kotlin.math.sinh(arg); "cosh" -> kotlin.math.cosh(arg); "tanh" -> kotlin.math.tanh(arg)
                    "asinh" -> inverseHyperbolicSine(arg); "acosh" -> inverseHyperbolicCosine(arg)
                    "atanh" -> if(arg<=-1 || arg>=1) throw ArithmeticException() else 0.5*(kotlin.math.ln1p(arg)-kotlin.math.ln1p(-arg))
                    "sqrt" -> sqrt(arg); "cbrt" -> Math.cbrt(arg)
                    "fourthroot" -> if(arg<0) throw ArithmeticException() else sqrt(sqrt(arg))
                    "ln" -> ln(arg); "log" -> log10(arg); "log2" -> ln(arg)/ln(2.0)
                    "abs" -> kotlin.math.abs(arg); "exp" -> kotlin.math.exp(arg); "tenpow" -> 10.0.pow(arg)
                    "floor" -> floor(arg); "ceil" -> ceil(arg); "round" -> roundHalfAwayFromZero(arg)
                    "square" -> arg*arg; "cube" -> arg*arg*arg
                    "recip" -> if(arg==0.0) throw ArithmeticException() else 1.0/arg
                    "fact" -> {
                        if(arg<0 || arg>170 || arg%1.0!=0.0) throw ArithmeticException()
                        exactFactorial(arg.toInt()).toDouble()
                    }
                    else -> throw IllegalArgumentException("Unknown function")
                }
                if(!result.isFinite()) throw ArithmeticException()
                return postfix(Value(result))
            }
            val start=position
            while(position<input.length && (input[position].isDigit() || input[position]=='.')) position++
            if(start==position) throw IllegalArgumentException("Invalid number")
            if (position < input.length && (input[position] == 'e' || input[position] == 'E')) {
                var exponentEnd = position + 1
                if (exponentEnd < input.length && (input[exponentEnd] == '+' || input[exponentEnd] == '-')) exponentEnd++
                val digitsStart = exponentEnd
                while (exponentEnd < input.length && input[exponentEnd].isDigit()) exponentEnd++
                if (exponentEnd > digitsStart) position = exponentEnd
            }
            return postfix(Value(input.substring(start,position).toDouble()))
        }
        private fun postfix(v0:Value):Value {
            var v=v0
            while(position<input.length && (input[position]=='%' || input[position]=='!')) {
                if (input[position]=='%') {
                    position++
                    v=Value(v.number/100.0,true)
                } else {
                    position++
                    if (v.number < 0.0 || v.number > 170.0 || v.number % 1.0 != 0.0) throw ArithmeticException()
                    v=Value(exactFactorial(v.number.toInt()).toDouble())
                }
            }
            return v
        }
    }

    private fun unary(action:(Double)->Double) {
        try {
            current=format(action(current.toDoubleOrNull() ?: return))
            lastAnswer=current
            lastAnswerDecimal=current.toBigDecimalOrNull()
            startNewNumber=true
        } catch (_: Exception) { current="Error"; error=true }
    }
    private fun delete() {
        if (expressionText.isNotEmpty()) {
            expressionText = removeLastExpressionToken(expressionText)
            val source = expressionText.trim()
            val trailingOperator = when {
                source.endsWith("mod") -> "mod"
                source.endsWith("+") -> "+"
                source.endsWith("−") || source.endsWith("-") -> "−"
                source.endsWith("×") || source.endsWith("*") -> "×"
                source.endsWith("÷") || source.endsWith("/") -> "÷"
                else -> null
            }
            if (trailingOperator != null) {
                val prefix = source.removeSuffix("mod").trimEnd()
                    .removeSuffix("+").removeSuffix("−").removeSuffix("-")
                    .removeSuffix("×").removeSuffix("*").removeSuffix("÷").removeSuffix("/").trim()
                stored = try {
                    if (prefix.isBlank()) 0.0 else ArithmeticParser(prefix).parse().also { require(it.isFinite()) }
                } catch (_: Exception) { 0.0 }
                operation = trailingOperator
                current = "0"
                startNewNumber = true
                equalsConfirmed = false
                return
            }
            operation = null
            val parsed = try { ArithmeticParser(source).parse() } catch (_: Exception) { null }
            if (parsed != null && parsed.isFinite()) {
                current = format(parsed)
                stored = parsed
                startNewNumber = true
            } else {
                val trailingNumber = Regex("-?(?:\\d+(?:\\.\\d*)?|\\.\\d+)$").find(source)?.value
                current = trailingNumber ?: "0"
                startNewNumber = trailingNumber == null
                stored = current.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
            }
            equalsConfirmed = false
            return
        }
        if (startNewNumber) return
        current=if (current.length<=1 || (current.length==2 && current.startsWith("-"))) "0" else current.dropLast(1)
        if (current.endsWith(".")) current=current.dropLast(1)
    }
    private fun clear() { current="0"; stored=0.0; operation=null; startNewNumber=true; error=false; expressionText=""; equalsConfirmed=false; pastedExpression=false }

    private fun refresh() {
        expression.text=formatExpression(expressionText)
        expression.textSize=displayFontSize.toFloat()
        expression.post {
            val available=(expression.height-expression.paddingTop-expression.paddingBottom).coerceAtLeast(1)
            val width=(expression.width-expression.paddingLeft-expression.paddingRight).coerceAtLeast(1)
            var size=displayFontSize.toFloat()
            val paint=android.text.TextPaint(expression.paint)
            var measured=0
            do {
                paint.textSize=size
                measured=android.text.StaticLayout(expression.text,paint,width,android.text.Layout.Alignment.ALIGN_NORMAL,1f,0f,false).height
                if(measured>available && size>12f) size-=1f else break
            } while(size>12f)
            expression.textSize=size
        }
        val answer=preview() ?: current
        val shown=if(answer=="Error") answer else formatForDisplay(answer)
        display.text=if(answer=="Error") answer else fitAnswerToScientific(shown,answer)
        display.post {
            val latest=preview() ?: current
            display.text=if(latest=="Error") latest else fitAnswerToScientific(formatForDisplay(latest),latest)
        }
        historyButton.text="HISTORY ("+history.size+")"
    }
    private fun fitAnswerToScientific(shown:String,raw:String):String {
        val available=(display.width-display.paddingLeft-display.paddingRight).coerceAtLeast(1)
        if(display.paint.measureText(shown)<=available) return shown
        val number=raw.replace(",","").toBigDecimalOrNull() ?: return shown
        if(number.compareTo(java.math.BigDecimal.ZERO)==0) return "0"
        return number.stripTrailingZeros().toString().replace("E+"," × 10^").replace("E-"," × 10^-")
    }
    private fun formatExpression(v:String):String = if (!thousandsSeparators) v else Regex("-?\\d+(?:\\.\\d*)?").replace(v) { groupNumber(it.value) }
    private fun formatForDisplay(v:String)=if (thousandsSeparators) groupNumber(v) else v
    private fun groupNumber(v:String):String {
        if (v.isEmpty() || v=="Error") return v
        val neg=v.startsWith("-"); val u=if(neg) v.substring(1) else v; val p=u.split(".",limit=2)
        val integer=p[0].reversed().chunked(3).joinToString(",").reversed()
        return (if(neg) "-" else "")+integer+(if(p.size>1) "."+p[1] else "")
    }
    private fun addHistory(e:String,r:String) {
        history.add(HistoryEntry(e.trim().ifEmpty { "Calculation" },r,System.currentTimeMillis()))
        while(history.size>maxHistoryEntries) history.removeAt(0)
        saveHistory()
    }
    private fun loadHistory() {
        try {
            if(!historyFile.exists()) return
            val a=JSONArray(historyFile.readText())
            for(i in 0 until a.length()) { val x=a.optJSONObject(i) ?: continue
                history.add(HistoryEntry(x.optString("expression"),x.optString("result"),x.optLong("time"),x.optString("label", x.optString("note"))))
            }
            while(history.size>maxHistoryEntries) history.removeAt(0)
        } catch (_:Exception) { history.clear() }
    }
    private fun saveHistory() {
        try {
            val a=JSONArray()
            history.forEach { e -> a.put(JSONObject().apply { put("expression",e.expression); put("result",e.result); put("time",e.time); put("label",e.label) }) }
            writeFileAtomically(historyFile, a.toString())
        } catch (_:Exception) {}
    }

    private fun showHistory() {
        val list=ListView(this).apply {
            setBackgroundColor(Color.BLACK); divider=android.graphics.drawable.ColorDrawable(Color.rgb(65,65,65)); dividerHeight=dp(1)
            adapter=object:ArrayAdapter<HistoryEntry>(this@MainActivity,android.R.layout.simple_list_item_2,android.R.id.text1,history.asReversed()) {
                override fun getView(position:Int,convertView:View?,parent:ViewGroup):View {
                    val row=super.getView(position,convertView,parent); val e=getItem(position)!!
                    val t1=row.findViewById<TextView>(android.R.id.text1); val t2=row.findViewById<TextView>(android.R.id.text2)
                    t1.setTextColor(Color.WHITE); t2.setTextColor(Color.LTGRAY)
                    t1.text=if (e.label.isNotBlank()) e.label else formatExpression(e.expression)+" = "+formatForDisplay(e.result)
                    val date=SimpleDateFormat("yyyy-MM-dd  HH:mm:ss",Locale.getDefault()).format(Date(e.time))
                    t2.text=(if(showDateTime) date else "")+(if(e.label.isNotBlank()) "   •   "+formatExpression(e.expression)+" = "+formatForDisplay(e.result) else "")
                    row.setBackgroundColor(Color.BLACK); return row
                }
            }
            setOnItemClickListener { _,_,pos,_ -> showHistoryActions(history[history.lastIndex-pos]) }
            setOnItemLongClickListener { _,_,pos,_ -> showHistoryActions(history[history.lastIndex-pos]); true }
        }
        val d=AlertDialog.Builder(this).setTitle("Calculation History ("+history.size+"/5000)").setView(list).setNegativeButton("CLOSE",null).create()
        d.show(); styleDialog(d)
    }
    private fun restoreHistoryAnswer(expression: String, result: String) {
        expressionText = expression
        current = result
        lastAnswer = result
        lastAnswerDecimal = result.replace(",", "").toBigDecimalOrNull()
        stored = lastAnswerDecimal?.toDouble()?.takeIf { it.isFinite() } ?: 0.0
        operation = null
        startNewNumber = true
        equalsConfirmed = true
        pastedExpression = false
        refresh()
    }

    private fun showHistoryActions(e:HistoryEntry) {
        AlertDialog.Builder(this).setTitle("History options")
            .setItems(arrayOf("Take expression","Take result","Copy","Share","Note","Delete")) { _,which ->
                when(which) {
                    0 -> restoreHistoryAnswer(e.expression + " =", e.result)
                    1 -> restoreHistoryAnswer(e.result, e.result)
                    2 -> showCopyOptions(e)
                    3 -> { val i=Intent(Intent.ACTION_SEND).apply { type="text/plain"; putExtra(Intent.EXTRA_TEXT,e.expression+" = "+e.result) }; startActivity(Intent.createChooser(i,"Share calculation")) }
                    4 -> editNote(e)
                    5 -> { history.remove(e); saveHistory(); refresh(); showHistory() }
                }
            }.show().also { styleDialog(it) }
    }
    private fun showCopyOptions(e:HistoryEntry) {
        AlertDialog.Builder(this).setTitle("Copy").setItems(arrayOf("Full","Expression only","Result only")) { _,which ->
            copy(if(which==0) e.expression+" = "+e.result else if(which==1) e.expression else e.result)
        }.show().also { styleDialog(it) }
    }
    private fun editNote(e:HistoryEntry) {
        val input=EditText(this).apply { setText(e.label); setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY); hint="e.g. Christmas budget"; background=outlinedBlackBackground() }
        AlertDialog.Builder(this).setTitle("Note").setView(input)
            .setPositiveButton("SAVE") { _,_ -> e.label=input.text.toString().trim(); saveHistory(); refresh() }
            .setNegativeButton("CANCEL",null).show().also { styleDialog(it) }
    }
    private fun showDisplayClipboardMenu(view:TextView,isExpression:Boolean) {
        if(!copyPasteEnabled) return
        AlertDialog.Builder(this).setItems(arrayOf("Copy","Paste")) { _,which ->
            if(which==0) copy(view.text.toString()) else {
                val cb=getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val value=cb.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: return@setItems
                val numericValue = value.trim().replace(",", "").toDoubleOrNull()
                if (isExpression) {
                    expressionText = value.trim()
                    pastedExpression = true
                    operation = null
                    startNewNumber = true
                    equalsConfirmed = false
                    current = try { format(ArithmeticParser(expressionText).parse()) } catch (_: Exception) { "0" }
                } else if (numericValue != null && numericValue.isFinite()) {
                    current = format(numericValue)
                    expressionText = current
                    stored = numericValue
                    lastAnswer = current
                    lastAnswerDecimal = current.toBigDecimalOrNull()
                    operation = null
                    startNewNumber = true
                    equalsConfirmed = true
                    pastedExpression = false
                } else showCalculationError("The clipboard does not contain a valid number.")
                refresh()
            }
        }.show().also { styleDialog(it) }
    }
    private fun copy(v:String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Calculator",v))
    }

    private fun showSettings() {
        val body=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(18),dp(8),dp(18),dp(8)); setBackgroundColor(Color.BLACK) }
        val scroll=ScrollView(this).apply { addView(body) }
        heading(body,"CALCULATION")
        settingSwitch(body,"Automatic calculation",autoCalculate) { autoCalculate=it; saveSettings(); refresh() }
        settingSwitch(body,"Thousands separators",thousandsSeparators) { thousandsSeparators=it; saveSettings(); refresh() }
        settingSwitch(body,"Long-press zero shortcuts",longPressZeros) { longPressZeros=it; saveSettings() }
        settingValue(body,"Decimal precision","$decimalPrecision significant digits") {
            picker("Decimal precision", decimalPrecision, 6, 16) { decimalPrecision=it; saveSettings(); refresh() }
        }
        heading(body,"DISPLAY")
        settingSwitch(body,"Copy and paste",copyPasteEnabled) { copyPasteEnabled=it; saveSettings(); buildCalculator() }
        settingValue(body,"Boundary visibility",boundaryLevel.toString()+" / 3") { picker("Boundary visibility",boundaryLevel,1,3) { boundaryLevel=it; saveSettings(); buildCalculator() } }
        settingValue(body,"Button text size",buttonFontSize.toString()+" sp") { picker("Button text size",buttonFontSize,18,36) { buttonFontSize=it; saveSettings(); buildCalculator() } }
        settingValue(body,"Display text size",displayFontSize.toString()+" sp") { picker("Display text size",displayFontSize,28,52) { displayFontSize=it; saveSettings(); buildCalculator() } }
        heading(body,"HISTORY")
        settingSwitch(body,"Show date and time",showDateTime) { showDateTime=it; saveSettings() }
        settingValue(body,"Maximum history entries","5,000 (fixed)") {}
        settingValue(body,"Clear all history","Delete saved calculations") {
            AlertDialog.Builder(this).setTitle("Clear all history?").setMessage("This permanently deletes all saved calculations and notes.")
                .setPositiveButton("CLEAR") { _,_ -> history.clear(); saveHistory(); refresh() }.setNegativeButton("CANCEL",null).show().also { styleDialog(it) }
        }
        heading(body,"INTERACTION")
        settingSwitch(body,"Button vibration",vibrationEnabled) { vibrationEnabled=it; saveSettings() }
        settingSwitch(body,"Button sound",soundEnabled) { soundEnabled=it; saveSettings() }
        val d=AlertDialog.Builder(this).setTitle("Settings").setView(scroll).setNegativeButton("CLOSE",null).create()
        d.show(); styleDialog(d)
    }
    private fun heading(parent:LinearLayout,title:String) {
        parent.addView(TextView(this).apply { text=title; textSize=12f; setTextColor(Color.rgb(150,150,150)); setPadding(0,dp(18),0,dp(6)) })
    }
    private fun settingSwitch(parent:LinearLayout,title:String,checked:Boolean,changed:(Boolean)->Unit) {
        parent.addView(Switch(this).apply { text=title; textSize=15f; setTextColor(Color.WHITE); isChecked=checked; setPadding(0,dp(5),0,dp(5)); setOnCheckedChangeListener { _,v -> changed(v) } },
            LinearLayout.LayoutParams(-1,dp(48)))
    }
    private fun settingValue(parent:LinearLayout,title:String,value:String,click:()->Unit) {
        val row=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL; setPadding(0,dp(7),0,dp(7)); setOnClickListener { click() } }
        row.addView(TextView(this).apply { text=title; textSize=15f; setTextColor(Color.WHITE) })
        row.addView(TextView(this).apply { text=value; textSize=12f; setTextColor(Color.LTGRAY) })
        parent.addView(row,LinearLayout.LayoutParams(-1,dp(52)))
    }
    private fun picker(title:String,value:Int,min:Int,max:Int,done:(Int)->Unit) {
        val seek=SeekBar(this).apply { this.max=max-min; progress=value-min }
        val box=LinearLayout(this).apply { setPadding(dp(22),dp(12),dp(22),dp(8)); addView(seek) }
        AlertDialog.Builder(this).setTitle(title).setView(box).setPositiveButton("SAVE") { _,_ -> done(min+seek.progress) }
            .setNegativeButton("CANCEL",null).show().also { styleDialog(it) }
    }
    private fun styleDialog(d:AlertDialog) {
        d.window?.setBackgroundDrawableResource(android.R.color.black)
        d.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(Color.WHITE)
        d.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(Color.WHITE)
        d.getButton(AlertDialog.BUTTON_NEUTRAL)?.setTextColor(Color.WHITE)
    }

    private fun format(n:Double):String {
        if(!n.isFinite()) throw ArithmeticException()
        return BigDecimal(n.toString()).round(MathContext(decimalPrecision)).stripTrailingZeros().toPlainString()
    }
    private fun outlinedBlackBackground():GradientDrawable=GradientDrawable().apply {
        setColor(Color.BLACK)
        val shade=when(boundaryLevel) { 1 -> 58; 2 -> 82; else -> 112 }
        setStroke(dp(boundaryLevel),Color.rgb(shade,shade,shade))
    }
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}
