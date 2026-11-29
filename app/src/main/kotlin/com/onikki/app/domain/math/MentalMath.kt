package com.onikki.app.domain.math

import kotlin.random.Random

/** Which operations a problem may use. */
enum class MathOps(val label: String) {
    PLUS("Faqat +"),
    PLUS_MINUS("+ va −"),
    WITH_TIMES("+ − ×")
}

/** How hard a problem is: digits per number, how many numbers, which operations, may the answer go below 0. */
data class MathConfig(
    val digits: Int = 3,
    val terms: Int = 3,
    val ops: MathOps = MathOps.PLUS_MINUS,
    val negative: Boolean = true
) {
    val label: String get() = "$digits xonali · $terms ta son · ${ops.label}"
}

/** One step of a problem: its sign and number ("−5547"). The first step has '+'. */
data class MathTerm(val op: Char, val value: Long) {
    val shown: String get() = when (op) {
        '+' -> "+$value"
        '-' -> "−$value"
        else -> "×$value"
    }
}

/** A problem to solve in the head, e.g. 344 + 558 + 982 − 5547. */
data class MathProblem(val terms: List<MathTerm>, val answer: Long) {
    /** As written: "344 + 558 + 982 − 5547" (× binds first, as in school). */
    val text: String get() = terms.mapIndexed { i, t ->
        when {
            i == 0 -> "${t.value}"
            t.op == '+' -> "+ ${t.value}"
            t.op == '-' -> "− ${t.value}"
            else -> "× ${t.value}"
        }
    }.joinToString(" ")
    /** How it sounds: "344 plus 558 minus 5547". */
    val spoken: String get() = terms.mapIndexed { i, t ->
        when {
            i == 0 -> "${t.value}"
            t.op == '+' -> "plus ${t.value}"
            t.op == '-' -> "minus ${t.value}"
            else -> "times ${t.value}"
        }
    }.joinToString(", ")
}

/** Problems for mental arithmetic (the unlock challenge and the trainer). Pure. */
object MentalMath {
    val DIGIT_OPTIONS = listOf(1, 2, 3, 4, 5)
    val TERM_OPTIONS = listOf(2, 3, 4, 5, 6)

    private fun number(digits: Int, random: Random): Long {
        val d = digits.coerceIn(1, 9)
        val low = if (d == 1) 1L else pow10(d - 1)
        return random.nextLong(low, pow10(d))
    }

    private fun pow10(n: Int): Long { var r = 1L; repeat(n) { r *= 10 }; return r }

    fun generate(config: MathConfig, random: Random = Random.Default): MathProblem {
        val n = config.terms.coerceIn(2, 8)
        val terms = ArrayList<MathTerm>()
        // With ×: the first two numbers are a product (the multiplier one digit shorter, at least 1 digit), then ±.
        if (config.ops == MathOps.WITH_TIMES) {
            terms += MathTerm('+', number(config.digits, random))
            terms += MathTerm('×', number((config.digits - 1).coerceAtLeast(1), random).coerceAtLeast(2))
        } else {
            terms += MathTerm('+', number(config.digits, random))
        }
        var total = value(terms)
        while (terms.size < n) {
            val v = number(config.digits, random)
            val minus = config.ops != MathOps.PLUS && random.nextBoolean() && (config.negative || total - v >= 0)
            terms += MathTerm(if (minus) '-' else '+', v)
            total = value(terms)
        }
        return MathProblem(terms, total)
    }

    /** The value with × first, then left to right. */
    fun value(terms: List<MathTerm>): Long {
        var total = 0L
        var current = 0L
        var sign = 1L
        terms.forEachIndexed { i, t ->
            when {
                i == 0 -> current = t.value
                t.op == '×' -> current *= t.value
                else -> {
                    total += sign * current
                    sign = if (t.op == '-') -1 else 1
                    current = t.value
                }
            }
        }
        return total + sign * current
    }

    /** "−3 663", "-3663", "3663" … → the number typed; null if it isn't one. */
    fun parse(input: String): Long? = input.replace(" ", "").replace('−', '-').replace(" ", "").toLongOrNull()

    fun isRight(input: String, problem: MathProblem): Boolean = parse(input) == problem.answer

    /**
     * The trainer's own level: after [streak] right answers in a row it gets harder (more numbers, then more
     * digits); after a miss it gets a little easier. Bounded by the options above.
     */
    fun adapt(config: MathConfig, right: Boolean, streak: Int): MathConfig = when {
        right && streak >= 5 -> when {
            config.terms < TERM_OPTIONS.last() -> config.copy(terms = config.terms + 1)
            config.digits < DIGIT_OPTIONS.last() -> config.copy(digits = config.digits + 1, terms = 3)
            else -> config
        }
        !right -> when {
            config.terms > 3 -> config.copy(terms = config.terms - 1)
            config.digits > 2 -> config.copy(digits = config.digits - 1)
            else -> config
        }
        else -> config
    }
}
