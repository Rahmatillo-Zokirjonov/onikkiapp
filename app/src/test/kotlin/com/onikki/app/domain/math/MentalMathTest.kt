package com.onikki.app.domain.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MentalMathTest {
    @Test fun exampleFromTheUser() {
        val p = MathProblem(listOf(MathTerm('+', 344), MathTerm('+', 558), MathTerm('+', 982), MathTerm('-', 5547)), -3663)
        assertEquals(-3663L, MentalMath.value(p.terms))
        assertEquals("344 + 558 + 982 − 5547", p.text)
        assertTrue(MentalMath.isRight("−3663", p))
        assertTrue(MentalMath.isRight("-3 663", p))
        assertNull(MentalMath.parse("abc"))
    }

    @Test fun generatedProblemsMatchTheSettings() {
        val r = Random(1)
        repeat(200) {
            val c = MathConfig(digits = 4, terms = 5, ops = MathOps.PLUS_MINUS, negative = false)
            val p = MentalMath.generate(c, r)
            assertEquals(5, p.terms.size)
            assertTrue(p.terms.all { it.value in 1000..9999 })
            assertEquals(MentalMath.value(p.terms), p.answer)
            // Never below zero along the way when negatives are off.
            var t = 0L
            p.terms.forEach { x -> t += if (x.op == '-') -x.value else x.value; assertTrue(t >= 0) }
        }
    }

    @Test fun onlyPlusHasNoMinus() {
        val p = MentalMath.generate(MathConfig(3, 6, MathOps.PLUS), Random(3))
        assertTrue(p.terms.all { it.op == '+' })
    }

    @Test fun timesBindsFirst() {
        val terms = listOf(MathTerm('+', 34), MathTerm('×', 7), MathTerm('+', 120), MathTerm('-', 55))
        assertEquals(34L * 7 + 120 - 55, MentalMath.value(terms))
        val p = MentalMath.generate(MathConfig(3, 4, MathOps.WITH_TIMES), Random(5))
        assertEquals('×', p.terms[1].op)
        assertEquals(MentalMath.value(p.terms), p.answer)
    }

    @Test fun levelGoesUpAndDown() {
        val c = MathConfig(2, 3)
        assertEquals(4, MentalMath.adapt(c, true, 5).terms)
        assertEquals(c, MentalMath.adapt(c, true, 2))
        assertEquals(3, MentalMath.adapt(MathConfig(3, 6), true, 5).copy().let { MentalMath.adapt(MathConfig(2, 6), true, 5) }.terms)
        assertEquals(2, MentalMath.adapt(MathConfig(3, 3), false, 0).digits)
    }
}
