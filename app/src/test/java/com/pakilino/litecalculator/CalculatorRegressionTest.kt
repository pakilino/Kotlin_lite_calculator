package com.pakilino.litecalculator

import org.junit.Assert.assertEquals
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
    }

    @Test fun percentagesAndFactorialExpressionsWork() {
        assertEquals(0.1, calculate("5%+5%"), 1e-12)
        assertEquals(122.0, calculate("5!+2"), 1e-12)
    }

    @Test fun trigonometryUsesDegreesAndCleansFloatingPointNoise() {
        assertEquals(1.0, calculate("sin(90)"), 1e-12)
        assertEquals(0.0, calculate("cos(90)"), 0.0)
    }

    @Test fun exactFactorialUsesBigInteger() {
        assertEquals("1", exactFactorial(0).toString())
        assertEquals("120", exactFactorial(5).toString())
        assertEquals(158, exactFactorial(100).toString().length)
    }

    @Test(expected = ArithmeticException::class)
    fun tangentAtNinetyDegreesIsRejected() {
        calculate("tan(90)")
    }
}
