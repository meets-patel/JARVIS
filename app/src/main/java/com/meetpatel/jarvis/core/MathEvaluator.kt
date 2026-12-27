package com.meetpatel.jarvis.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure-Kotlin safe recursive-descent mathematical expression evaluator.
 * Never uses reflection, scripting engines, or shell execution.
 */
object MathEvaluator {

    sealed class EvalResult {
        data class Success(val value: Double, val formatted: String, val normalizedExpression: String) : EvalResult()
        data class Failure(val reason: String) : EvalResult()
    }

    fun extractExpression(input: String): String? {
        var s = input.trim().lowercase()
        // Natural phrase normalizations
        val prefixes = listOf(
            "calculate ", "compute ", "evaluate ", "solve ", "what is ", "what's ",
            "how much is ", "find ", "math ", "ganit ", "hisab "
        )
        for (p in prefixes) {
            if (s.startsWith(p)) s = s.removePrefix(p).trim()
        }
        s = s.removeSuffix("?").trim()
        // Support "X% of Y" -> "(X/100)*Y"
        val pctOfRegex = Regex("""(\d+(?:\.\d+)?)\s*%\s*of\s*(\d+(?:\.\d+)?)""")
        s = pctOfRegex.replace(s) { m ->
            "(${m.groupValues[1]}/100)*${m.groupValues[2]}"
        }
        s = s.replace("plus", "+")
            .replace("minus", "-")
            .replace("multiplied by", "*")
            .replace("multiply by", "*")
            .replace("times", "*")
            .replace("into", "*")
            .replace("×", "*")
            .replace("divided by", "/")
            .replace("divide by", "/")
            .replace("÷", "/")
            .replace("over", "/")
            .replace("square root of", "sqrt")
            .replace("power of", "^")
            .replace("to the power", "^")
            .replace("percent", "%")
            .replace("x", "*")

        // Guard: must contain at least one digit and look like math
        val cleaned = s.replace(Regex("""\s+"""), "")
        if (cleaned.isEmpty()) return null
        if (!cleaned.any { it.isDigit() }) return null
        val allowed = Regex("""^[0-9+\-*/^%().a-z]+$""")
        if (!allowed.matches(cleaned)) return null
        // Must contain an operator or math function or parentheses
        val hasMathOp = cleaned.any { it in "+-*/^%()" } ||
            listOf("sqrt", "sin", "cos", "tan", "log", "ln", "abs").any { cleaned.contains(it) }
        if (!hasMathOp) return null
        return cleaned
    }

    fun evaluate(rawInput: String): EvalResult {
        val expr = extractExpression(rawInput) ?: rawInput.trim().replace(" ", "")
        return try {
            val parser = Parser(expr)
            val result = parser.parse()
            if (result.isNaN() || result.isInfinite()) {
                EvalResult.Failure("Result is undefined or infinite.")
            } else {
                EvalResult.Success(
                    value = result,
                    formatted = formatNumber(result),
                    normalizedExpression = expr
                )
            }
        } catch (e: IllegalArgumentException) {
            EvalResult.Failure(e.message ?: "Invalid math expression.")
        }
    }

    fun formatNumber(value: Double): String {
        val rounded = if (abs(value - value.toLong()) < 1e-10 && abs(value) < 1e15) {
            value.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
        }
        return rounded.ifEmpty { "0" }
    }

    private class Parser(private val str: String) {
        private var pos = -1
        private var ch = 0

        private fun nextChar() {
            ch = if (++pos < str.length) str[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < str.length) {
                throw IllegalArgumentException("Unexpected character: '${ch.toChar()}'")
            }
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*'.code) -> x * parseFactor()
                    eat('/'.code) -> {
                        val d = parseFactor()
                        if (d == 0.0) throw IllegalArgumentException("Cannot divide by zero.")
                        x / d
                    }
                    eat('%'.code) -> {
                        // Postfix percentage if next isn't a factor start, else modulo
                        if (pos >= str.length || ch.toChar() in "+-*/)") {
                            x / 100.0
                        } else {
                            val d = parseFactor()
                            if (d == 0.0) throw IllegalArgumentException("Cannot take modulo by zero.")
                            x % d
                        }
                    }
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return +parseFactor()
            if (eat('-'.code)) return -parseFactor()

            var x: Double
            val startPos = pos
            when {
                eat('('.code) -> {
                    x = parseExpression()
                    if (!eat(')'.code)) throw IllegalArgumentException("Missing closing parenthesis.")
                }
                ch in '0'.code..'9'.code || ch == '.'.code -> {
                    while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                    val numStr = str.substring(startPos, pos)
                    x = numStr.toDoubleOrNull()
                        ?: throw IllegalArgumentException("Invalid number: $numStr")
                }
                ch in 'a'.code..'z'.code -> {
                    while (ch in 'a'.code..'z'.code) nextChar()
                    val func = str.substring(startPos, pos)
                    x = when (func) {
                        "pi" -> PI
                        "e" -> kotlin.math.E
                        "sqrt" -> sqrt(parseFactor().also {
                            if (it < 0) throw IllegalArgumentException("Cannot take square root of a negative number.")
                        })
                        "sin" -> sin(Math.toRadians(parseFactor()))
                        "cos" -> cos(Math.toRadians(parseFactor()))
                        "tan" -> tan(Math.toRadians(parseFactor()))
                        "log" -> log10(parseFactor())
                        "ln" -> ln(parseFactor())
                        "abs" -> abs(parseFactor())
                        else -> throw IllegalArgumentException("Unknown function: $func")
                    }
                }
                else -> throw IllegalArgumentException("Unexpected expression syntax.")
            }

            if (eat('^'.code)) {
                x = x.pow(parseFactor())
            }
            return x
        }
    }
}
