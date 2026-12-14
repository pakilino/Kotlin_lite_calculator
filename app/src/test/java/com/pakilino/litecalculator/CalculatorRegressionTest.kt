package com.pakilino.litecalculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.File
import org.junit.Test

class CalculatorRegressionTest {
    private fun calculate(expression: String): Double =
        MainActivity.ArithmeticParser(expression).parse()

    @Test fun signedOperandsAndPowerPrecedence() {
        assertEquals(1.0, calculate("−2+3"), 1e-12)
        assertEquals(-10.0, calculate("5×−2"), 1e-12)
        assertEquals(-4.0, calculate("-2^2"), 1e-12)
    }

    @Test fun implicitMultiplicationWorks() {
        assertEquals(22.0, calculate("2(5+6)"), 1e-12)
        assertEquals(1.0, calculate("2sin(30)"), 1e-12)
        assertEquals(2.0 * Math.PI, calculate("2pi"), 1e-12)
        assertEquals(2.0 * Math.E, calculate("2e"), 1e-12)
    }

    @Test fun scientificFunctionsCanRemainInsideLargerExpressions() {
        assertEquals(2.5, calculate("2+sin(30)"), 1e-12)
        assertEquals(5.0, calculate("2+sqrt(9)"), 1e-12)
        assertEquals(2.0 * Math.PI + 1.0, calculate("2*pi+1"), 1e-12)
    }

    @Test fun currentOperandCanBeReplacedWithoutLosingItsPrefix() {
        assertEquals("2 + sin(30)", replaceTrailingNumericOperand("2 + 30", "30", "sin(30)"))
        assertEquals("5 × sqrt(9)", replaceTrailingNumericOperand("5 × 9", "9", "sqrt(9)"))
        assertEquals("2*sqrt(3)", replaceTrailingNumericOperand("2*π", Math.PI.toString(), "sqrt(3)"))
    }

    @Test fun percentagesAndFactorialExpressionsWork() {
        assertEquals(0.1, calculate("5%+5%"), 1e-12)
        assertEquals(122.0, calculate("5!+2"), 1e-12)
    }

    @Test fun trigonometryUsesDegreesAndCleansFloatingPointNoise() {
        assertEquals(1.0, calculate("sin(90)"), 1e-12)
        assertEquals(0.0, calculate("cos(90)"), 0.0)
    }

    @Test fun scientificFunctionsCoverInverseHyperbolicAndLogarithmicOperations() {
        assertEquals(30.0, calculate("asin(0.5)"), 1e-10)
        assertEquals(60.0, calculate("acos(0.5)"), 1e-10)
        assertEquals(45.0, calculate("atan(1)"), 1e-10)
        assertEquals(0.0, calculate("sinh(0)"), 1e-12)
        assertEquals(1.0, calculate("cosh(0)"), 1e-12)
        assertEquals(0.0, calculate("tanh(0)"), 1e-12)
        assertEquals(0.0, calculate("asinh(0)"), 1e-12)
        assertEquals(-0.881373587019543, calculate("asinh(-1)"), 1e-12)
        assertEquals(0.0, calculate("acosh(1)"), 1e-12)
        assertEquals(1.3169578969248166, calculate("acosh(2)"), 1e-12)
        assertEquals(0.0, calculate("atanh(0)"), 1e-12)
        assertEquals(0.5493061443340548, calculate("atanh(0.5)"), 1e-12)
        assertEquals(2.0, calculate("log(100)"), 1e-12)
        assertEquals(1.0, calculate("ln(e)"), 1e-12)
        assertEquals(3.0, calculate("log2(8)"), 1e-12)
    }

    @Test fun rootsPowersAndRoundingFunctionsWork() {
        assertEquals(3.0, calculate("sqrt(9)"), 1e-12)
        assertEquals(-2.0, calculate("cbrt(-8)"), 1e-12)
        assertEquals(2.0, calculate("fourthroot(16)"), 1e-12)
        assertEquals(25.0, calculate("square(5)"), 1e-12)
        assertEquals(125.0, calculate("cube(5)"), 1e-12)
        assertEquals(0.25, calculate("recip(4)"), 1e-12)
        assertEquals(4.0, calculate("abs(-4)"), 1e-12)
        assertEquals(1000.0, calculate("tenpow(3)"), 1e-12)
        assertEquals(Math.E, calculate("exp(1)"), 1e-12)
        assertEquals(2.0, calculate("floor(2.9)"), 1e-12)
        assertEquals(3.0, calculate("ceil(2.1)"), 1e-12)
        assertEquals(3.0, calculate("round(2.6)"), 1e-12)
        assertEquals(120.0, calculate("fact(5)"), 1e-12)
        assertEquals(9.0, MainActivity.ArithmeticParser("x^2", 3.0).parse(), 1e-12)
    }

    @Test fun combinationsAreExact() {
        assertEquals("10", exactCombination(5, 2).toString())
        assertEquals("2598960", exactCombination(52, 5).toString())
        assertEquals("1", exactCombination(100, 0).toString())
    }

    @Test fun baseConversionAndArithmeticAreCorrect() {
        assertEquals("A", convertBaseValue("1010", 2, 16).toString(16).uppercase())
        assertEquals("20", baseArithmeticValue("1010", 2, "A", 16, "B+").toString())
        assertEquals("11", baseArithmeticValue("110", 2, "10", 2, "B÷").toString(2))
        assertEquals("1000", baseArithmeticValue("100", 2, "10", 2, "B×").toString(2))
    }

    @Test(expected = IllegalArgumentException::class)
    fun baseDivisionRejectsNonWholeResults() {
        baseArithmeticValue("5", 10, "2", 10, "B÷")
    }

    @Test fun numericalCalculusUsesTheExpressionParser() {
        assertEquals(4.0, numericalDerivative("x^2", 2.0), 1e-6)
        assertEquals(1.0 / 3.0, numericalIntegral("x^2", 0.0, 1.0), 1e-8)
        assertEquals(-1.0 / 3.0, numericalIntegral("x^2", 1.0, 0.0), 1e-8)
    }

    @Test fun exactFactorialUsesBigIntegerAndMatchesExpressionLimit() {
        assertEquals("1", exactFactorial(0).toString())
        assertEquals("120", exactFactorial(5).toString())
        assertEquals(158, exactFactorial(100).toString().length)
        assertEquals(exactFactorial(20).toDouble(), calculate("20!"), 1e-12)
        assertEquals(exactFactorial(20).toDouble(), calculate("fact(20)"), 1e-12)
        assertEquals(exactFactorial(170).toDouble(), calculate("170!"), 1e292)
    }

    @Test fun roundingUsesHalfAwayFromZero() {
        assertEquals(3.0, calculate("round(2.5)"), 0.0)
        assertEquals(-3.0, calculate("round(-2.5)"), 0.0)
        assertEquals(3.0, roundHalfAwayFromZero(2.5), 0.0)
        assertEquals(-3.0, roundHalfAwayFromZero(-2.5), 0.0)
    }

    @Test fun factorialReplacementPreservesEarlierExpression() {
        assertEquals("2 + 5!", replaceTrailingNumericOperand("2 + 5", "5", "5!"))
    }

    @Test fun deleteRemovesMultiCharacterModOperatorAsOneToken() {
        assertEquals("5", removeLastExpressionToken("5 mod "))
        assertEquals("5 +", removeLastExpressionToken("5 + 2"))
        assertEquals("5", removeLastExpressionToken("5 +"))
        assertEquals("12.", removeLastExpressionToken("12.4"))
    }

    @Test fun absoluteValueFunctionWorksInsideExpressions() {
        assertEquals(7.0, calculate("3+abs(-4)"), 1e-12)
        assertEquals(4.0, calculate("abs(-4)"), 1e-12)
    }

    @Test(expected = IllegalArgumentException::class)
    fun incompleteScientificExpressionIsRejectedInsteadOfFallingBack() {
        MainActivity.ArithmeticParser("5+").parse()
    }

    @Test(expected = ArithmeticException::class)
    fun tangentAtNinetyDegreesIsRejected() {
        calculate("tan(90)")
    }
    @Test fun negativePercentagesRetainTheirPercentSemantics() {
        assertEquals(180.0, calculate("200+-10%"), 1e-12)
        assertEquals(180.0, calculate("200−10%"), 1e-12)
    }

    @Test fun scientificNotationDoesNotBreakEulerConstant() {
        assertEquals(1000.0, calculate("1e3"), 1e-12)
        assertEquals(0.0125, calculate("1.25E-2"), 1e-12)
        assertEquals(2.0 * Math.E, calculate("2e"), 1e-12)
    }

    @Test fun trigSpecialAnglesAreExactWithoutErasingSmallRealValues() {
        assertEquals(0.0, cosDegrees(90.0), 0.0)
        assertEquals(0.0, sinDegrees(180.0), 0.0)
        assertTrue(sinDegrees(1e-10) > 0.0)
        assertEquals(0.0, tanDegrees(180.0), 0.0)
    }

    @Test(expected = ArithmeticException::class)
    fun tangentHelperRejectsExactVerticalAngles() {
        tanDegrees(90.0)
    }

    @Test fun scientificFunctionWrappingPreservesTheWholeLastOperand() {
        assertEquals("abs(sqrt(9))", wrapTrailingOperand("sqrt(9)", "abs", "3"))
        assertEquals("5 + abs(2)", wrapTrailingOperand("5 + 2", "abs", "2"))
        assertEquals("abs((5+6))", wrapTrailingOperand("(5+6)", "abs", "11"))
        assertEquals("2*abs(pi)", wrapTrailingOperand("2*pi", "abs", "3.14159"))
        assertEquals("5 + fact(3!)", wrapTrailingOperand("5 + 3!", "fact", "6"))
    }

    @Test fun fivePointDerivativeAndAdaptiveIntegralRemainAccurate() {
        assertEquals(405.0, numericalDerivative("x^5", 3.0), 1e-5)
        assertEquals(1.0 / 3.0, numericalIntegral("x^2", 0.0, 1.0), 1e-10)
        assertEquals(0.0, numericalIntegral("x^2", 2.0, 2.0), 0.0)
    }

    @Test fun atomicHistoryReplacementLeavesCompleteContents() {
        val directory = File(System.getProperty("java.io.tmpdir"), "calculator-history-test-${System.nanoTime()}")
        assertTrue(directory.mkdirs())
        try {
            val target = File(directory, "history.json")
            target.writeText("old")
            writeFileAtomically(target, "[{\\"result\\":\\"new\\"}]")
            assertEquals("[{\\"result\\":\\"new\\"}]", target.readText())
            assertEquals(false, File(directory, "history.json.tmp").exists())
            assertEquals(false, File(directory, "history.json.bak").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

}
