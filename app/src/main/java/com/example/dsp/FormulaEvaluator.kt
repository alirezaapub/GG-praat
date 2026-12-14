package com.example.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/**
 * Recursive-descent mathematical expression evaluator supporting Praat Formula & Script expressions.
 */
object FormulaEvaluator {

    fun evaluate(
        expression: String,
        variables: Map<String, Double> = emptyMap(),
        random: Random = Random.Default
    ): Double {
        val parser = Parser(expression, variables, random)
        val result = parser.parseExpression()
        return result
    }

    private class Parser(
        private val input: String,
        private val vars: Map<String, Double>,
        private val random: Random
    ) {
        private var pos = 0

        private fun skipWs() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? {
            skipWs()
            return if (pos < input.length) input[pos] else null
        }

        private fun match(ch: Char): Boolean {
            if (peek() == ch) {
                pos++
                return true
            }
            return false
        }

        private fun matchStr(s: String): Boolean {
            skipWs()
            if (input.startsWith(s, pos)) {
                pos += s.length
                return true
            }
            return false
        }

        fun parseExpression(): Double = parseOr()

        private fun parseOr(): Double {
            var v = parseAnd()
            while (matchStr("or") || matchStr("||")) {
                val r = parseAnd()
                v = if (v != 0.0 || r != 0.0) 1.0 else 0.0
            }
            return v
        }

        private fun parseAnd(): Double {
            var v = parseComparison()
            while (matchStr("and") || matchStr("&&")) {
                val r = parseComparison()
                v = if (v != 0.0 && r != 0.0) 1.0 else 0.0
            }
            return v
        }

        private fun parseComparison(): Double {
            val left = parseAddSub()
            return when {
                matchStr(">=") -> if (left >= parseAddSub()) 1.0 else 0.0
                matchStr("<=") -> if (left <= parseAddSub()) 1.0 else 0.0
                matchStr("<>") || matchStr("!=") -> if (left != parseAddSub()) 1.0 else 0.0
                matchStr("==") || match('=') -> if (left == parseAddSub()) 1.0 else 0.0
                match('>') -> if (left > parseAddSub()) 1.0 else 0.0
                match('<') -> if (left < parseAddSub()) 1.0 else 0.0
                else -> left
            }
        }

        private fun parseAddSub(): Double {
            var v = parseMulDiv()
            while (true) {
                v = when {
                    match('+') -> v + parseMulDiv()
                    match('-') -> v - parseMulDiv()
                    else -> return v
                }
            }
        }

        private fun parseMulDiv(): Double {
            var v = parsePower()
            while (true) {
                v = when {
                    match('*') -> v * parsePower()
                    match('/') -> {
                        val d = parsePower()
                        if (abs(d) < 1e-18) 0.0 else v / d
                    }
                    matchStr("mod") || match('%') -> v % parsePower()
                    else -> return v
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (match('^')) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double {
            return when {
                match('+') -> parseUnary()
                match('-') -> -parseUnary()
                match('!') -> if (parseUnary() == 0.0) 1.0 else 0.0
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double {
            skipWs()
            if (match('(')) {
                val v = parseExpression()
                match(')')
                return v
            }
            if (pos >= input.length) return 0.0

            val c = input[pos]
            if (c.isDigit() || c == '.') {
                val start = pos
                while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
                if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                    pos++
                    if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                    while (pos < input.length && input[pos].isDigit()) pos++
                }
                return input.substring(start, pos).toDoubleOrNull() ?: 0.0
            }

            if (c.isLetter() || c == '_') {
                val start = pos
                while (pos < input.length && (input[pos].isLetterOrDigit() || input[pos] == '_' || input[pos] == '$')) pos++
                val ident = input.substring(start, pos)
                if (match('(')) {
                    val args = mutableListOf<Double>()
                    if (peek() != ')') {
                        args.add(parseExpression())
                        while (match(',')) args.add(parseExpression())
                    }
                    match(')')
                    return callFunction(ident, args)
                }
                return when (ident.lowercase()) {
                    "pi" -> PI
                    "e" -> kotlin.math.E
                    "undefined" -> Double.NaN
                    else -> vars[ident] ?: vars[ident.lowercase()] ?: 0.0
                }
            }
            pos++
            return 0.0
        }

        private fun callFunction(name: String, args: List<Double>): Double {
            val a0 = args.getOrElse(0) { 0.0 }
            val a1 = args.getOrElse(1) { 0.0 }
            return when (name.lowercase()) {
                "sin" -> sin(a0)
                "cos" -> cos(a0)
                "tan" -> tan(a0)
                "asin", "arcsin" -> kotlin.math.asin(a0.coerceIn(-1.0, 1.0))
                "acos", "arccos" -> kotlin.math.acos(a0.coerceIn(-1.0, 1.0))
                "atan", "arctan" -> kotlin.math.atan(a0)
                "exp" -> exp(a0)
                "ln" -> if (a0 > 0) ln(a0) else 0.0
                "log10" -> if (a0 > 0) log10(a0) else 0.0
                "log2" -> if (a0 > 0) ln(a0) / ln(2.0) else 0.0
                "sqrt" -> if (a0 >= 0) sqrt(a0) else 0.0
                "abs" -> abs(a0)
                "round" -> round(a0)
                "floor" -> floor(a0)
                "ceiling" -> ceil(a0)
                "min" -> args.minOrNull() ?: 0.0
                "max" -> args.maxOrNull() ?: 0.0
                "randomuniform" -> a0 + random.nextDouble() * (a1 - a0)
                "randomgauss" -> {
                    val u1 = random.nextDouble().coerceAtLeast(1e-12)
                    val u2 = random.nextDouble()
                    val z = sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
                    a0 + a1 * z
                }
                "hertztobark" -> 7.0 * ln(a0 / 650.0 + sqrt(1.0 + (a0 / 650.0).pow(2)))
                "barktohertz" -> 650.0 * kotlin.math.sinh(a0 / 7.0)
                "hertztomel" -> 550.0 * ln(1.0 + a0 / 550.0)
                "meltohertz" -> 550.0 * (exp(a0 / 550.0) - 1.0)
                "hertztosemitones" -> 12.0 * ln(max(a0, 1e-6) / 100.0) / ln(2.0)
                "semitonestohertz" -> 100.0 * exp(a0 * ln(2.0) / 12.0)
                "if" -> if (a0 != 0.0) a1 else args.getOrElse(2) { 0.0 }
                else -> 0.0
            }
        }
    }
}
