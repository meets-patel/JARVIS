package com.meetpatel.jarvis

import com.meetpatel.jarvis.core.MathEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathEvaluatorTest {

    @Test
    fun basicArithmeticWorks() {
        val r = MathEvaluator.evaluate("25 + 17 * 2")
        assertTrue(r is MathEvaluator.EvalResult.Success)
        assertEquals("59", (r as MathEvaluator.EvalResult.Success).formatted)
    }

    @Test
    fun parenthesesAndExponentWork() {
        val r = MathEvaluator.evaluate("(3 + 5)^2 / 4")
        assertTrue(r is MathEvaluator.EvalResult.Success)
        assertEquals("16", (r as MathEvaluator.EvalResult.Success).formatted)
    }

    @Test
    fun naturalPercentageQueryWorks() {
        val r = MathEvaluator.evaluate("Calculate 15% of 450")
        assertTrue(r is MathEvaluator.EvalResult.Success)
        assertEquals("67.5", (r as MathEvaluator.EvalResult.Success).formatted)
    }

    @Test
    fun sqrtAndTrigWork() {
        val sqrtRes = MathEvaluator.evaluate("sqrt(144)")
        assertEquals("12", (sqrtRes as MathEvaluator.EvalResult.Success).formatted)
        val sinRes = MathEvaluator.evaluate("sin(30)")
        assertEquals(0.5, (sinRes as MathEvaluator.EvalResult.Success).value, 1e-6)
    }

    @Test
    fun divideByZeroFailsGracefully() {
        val r = MathEvaluator.evaluate("10 / 0")
        assertTrue(r is MathEvaluator.EvalResult.Failure)
    }

    @Test
    fun negativeSqrtFailsGracefully() {
        val r = MathEvaluator.evaluate("sqrt(-9)")
        assertTrue(r is MathEvaluator.EvalResult.Failure)
    }

    @Test
    fun rejectsArbitraryTextInjection() {
        val expr = MathEvaluator.extractExpression("rm -rf /; exec('ls')")
        assertEquals(null, expr)
    }
}
