package com.example.engine

import java.text.DecimalFormat
import kotlin.math.abs

object SafeMathEvaluator {

    private val bengaliToAsciiDigits = mapOf(
        '০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4',
        '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9'
    )

    private val pureMathRegex = Regex("^[\\d০-৯\\s+\\-*/×÷xX()%.,]+$")
    private val hasOperatorRegex = Regex("[+\\-*/×÷xX%]")

    fun looksLikeMathExpression(input: String): Boolean {
        val trimmed = input.trim()
        return trimmed.length >= 3 &&
            pureMathRegex.matches(trimmed) &&
            hasOperatorRegex.containsMatchIn(trimmed) &&
            trimmed.any { it.isDigit() || it in bengaliToAsciiDigits }
    }

    fun evaluateFormatted(rawExpr: String): String {
        val result = evaluate(rawExpr)
        if (result.isNaN() || result.isInfinite()) {
            throw IllegalArgumentException("অসীম বা অবৈধ ফলাফল")
        }
        return if (abs(result - result.toLong()) < 1e-10) {
            result.toLong().toString()
        } else {
            DecimalFormat("#.########").format(result)
        }
    }

    fun evaluate(rawExpr: String): Double {
        val normalized = normalize(rawExpr)
        if (normalized.isEmpty()) {
            throw IllegalArgumentException("কোনো হিসাব পাওয়া যায়নি")
        }
        val tokens = tokenize(normalized)
        val parser = Parser(tokens)
        val value = parser.parseExpression()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("অবৈধ এক্সপ্রেশন")
        }
        return value
    }

    private fun normalize(expr: String): String {
        val sb = StringBuilder(expr.length)
        for (ch in expr) {
            when {
                ch in bengaliToAsciiDigits -> sb.append(bengaliToAsciiDigits[ch])
                ch == '×' || ch == 'x' || ch == 'X' -> sb.append('*')
                ch == '÷' -> sb.append('/')
                ch == ',' || ch.isWhitespace() -> Unit
                ch == '।' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun tokenize(s: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c.isDigit() || c == '.') {
                val sb = StringBuilder()
                var dotSeen = false
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) {
                    if (s[i] == '.') {
                        if (dotSeen) throw IllegalArgumentException("অবৈধ দশমিক সংখ্যা")
                        dotSeen = true
                    }
                    sb.append(s[i])
                    i++
                }
                out.add(sb.toString())
            } else if (c in "+-*/()%") {
                out.add(c.toString())
                i++
            } else {
                throw IllegalArgumentException("অবৈধ অক্ষর: $c")
            }
        }
        return out
    }

    private class Parser(private val tokens: List<String>) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= tokens.size

        fun parseExpression(): Double {
            var left = parseTerm()
            while (pos < tokens.size && (tokens[pos] == "+" || tokens[pos] == "-")) {
                val op = tokens[pos++]
                val right = parseTerm()
                left = if (op == "+") left + right else left - right
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parseFactor()
            while (pos < tokens.size && (tokens[pos] == "*" || tokens[pos] == "/" || tokens[pos] == "%")) {
                val op = tokens[pos++]
                val right = parseFactor()
                if ((op == "/" || op == "%") && abs(right) < 1e-15) {
                    throw IllegalArgumentException("শূন্য দিয়ে ভাগ করা যায় না")
                }
                left = when (op) {
                    "*" -> left * right
                    "/" -> left / right
                    else -> left % right
                }
            }
            return left
        }

        private fun parseFactor(): Double {
            if (pos >= tokens.size) throw IllegalArgumentException("হিসাবটি অসম্পূর্ণ")
            val token = tokens[pos]
            return when (token) {
                "(" -> {
                    pos++
                    val value = parseExpression()
                    if (pos >= tokens.size || tokens[pos] != ")") {
                        throw IllegalArgumentException("বন্ধনী মেলেনি")
                    }
                    pos++
                    value
                }
                "-" -> {
                    pos++
                    -parseFactor()
                }
                "+" -> {
                    pos++
                    parseFactor()
                }
                else -> {
                    pos++
                    token.toDoubleOrNull() ?: throw IllegalArgumentException("অবৈধ সংখ্যা: $token")
                }
            }
        }
    }
}
