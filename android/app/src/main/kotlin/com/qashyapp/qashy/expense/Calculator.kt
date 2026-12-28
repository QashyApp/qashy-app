package com.qashyapp.qashy.expense

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The keypad's arithmetic. An expression such as "50+3%" runs left to right, and a percentage is
 * of the total so far, so that one is 51.50.
 */
object Calculator {
    const val DELETE = '<'
    const val EQUALS = '='
    const val CLEAR = 'C'

    private const val MAX_LENGTH = 24
    private const val MAX_WHOLE_DIGITS = 9

    /** What an expression may come to. Percentages of percentages would otherwise run off. */
    private val MOST = BigDecimal(999_999_999)

    fun total(expression: String, decimals: Int): BigDecimal {
        var sum = BigDecimal.ZERO
        var sign = '+'
        var term = StringBuilder()

        fun apply() {
            if (term.isEmpty()) return
            val percent = term.last() == '%'
            val number = term.toString().removeSuffix("%").toBigDecimalOrNull() ?: BigDecimal.ZERO
            val value = if (percent) (sum * number).movePointLeft(2) else number
            sum = if (sign == '-') sum - value else sum + value
            term = StringBuilder()
        }

        expression.forEach { key ->
            if (key == '+' || key == '-') {
                apply()
                sign = key
            } else {
                term.append(key)
            }
        }
        apply()
        return sum.setScale(decimals, RoundingMode.HALF_UP)
    }

    /** True once there is something to work out, so the result is worth showing. */
    fun isSum(expression: String): Boolean = expression.drop(1).any { it == '+' || it == '-' || it == '%' }

    /** The expression after a key, unchanged when the key makes no sense there. */
    fun press(expression: String, key: Char, decimals: Int): String {
        val next = typed(expression, key, decimals)
        // Deleting always works, so that nothing typed before this limit can get stuck.
        return if (key != DELETE && total(next, decimals).abs() > MOST) expression else next
    }

    /** The expression in a currency with this many [decimals]: worked out where it has more than that. */
    fun fit(expression: String, decimals: Int): String {
        val fits = expression.split('+', '-').all {
            '.' !in it || (decimals > 0 && it.removeSuffix("%").substringAfter('.').length <= decimals)
        }
        return if (fits) expression else typed(expression, EQUALS, decimals)
    }

    private fun typed(expression: String, key: Char, decimals: Int): String {
        val term = expression.takeLastWhile { it != '+' && it != '-' }
        val percent = term.endsWith('%')
        val endsWithSign = expression.endsWith('+') || expression.endsWith('-')
        return when {
            key == DELETE -> expression.dropLast(1)
            key == CLEAR -> ""
            key == EQUALS -> total(expression, decimals).takeIf { it.signum() > 0 }?.plain() ?: ""
            key == '+' || key == '-' -> when {
                expression.isEmpty() -> ""
                endsWithSign -> expression.dropLast(1) + key
                else -> expression.removeSuffix(".") + key
            }
            // Only after an amount to take a part of.
            key == '%' ->
                if (term.isNotEmpty() && !percent && term.length < expression.length) "$expression%" else expression
            percent || expression.length >= MAX_LENGTH -> expression
            key == '.' -> when {
                decimals == 0 || '.' in term -> expression
                term.isEmpty() -> expression + "0."
                else -> "$expression."
            }
            '.' in term && term.substringAfter('.').length >= decimals -> expression
            '.' !in term && term.length >= MAX_WHOLE_DIGITS -> expression
            term == "0" -> expression.dropLast(1) + key
            else -> expression + key
        }
    }

    private val WHOLE = Regex("(?<![.\\d])\\d{4,}")

    /** The expression with its thousands marked, as in 800,000: digits after a point are left alone. */
    fun grouped(expression: String): String =
        WHOLE.replace(expression) { it.value.reversed().chunked(3).joinToString(",").reversed() }

    /** "12.5" rather than "12.50", and never scientific notation. */
    private fun BigDecimal.plain(): String =
        if (stripTrailingZeros().scale() <= 0) toBigInteger().toString() else toPlainString()
}
