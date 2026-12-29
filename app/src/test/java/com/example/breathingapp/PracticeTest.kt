package com.example.breathingapp

import org.junit.Assert.*
import org.junit.Test

class PracticeTest {
    private val wave = rhythms(listOf(3,0,5,0)).first()

    @Test fun pauseHoldsAnimationAndMilliseconds() {
        val p=Practice(wave,2)
        p.resume(500)
        p.pause(2500)
        val mid=p.frame(2500)
        assertEquals(0.5f,mid.expansion,.001f)
        assertEquals(2000L,mid.phaseLeft)
        assertEquals(mid,p.frame(90_000))
        p.resume(90_000)
        p.resume(90_005)
        assertEquals(1L,p.frame(91_999).phaseLeft)
        assertEquals(Breath.OUT,p.frame(92_000).phase.breath)
    }

    @Test fun survivesInterruptedCycleAndSlowFrame() {
        val p=Practice(wave,3,9300)
        val f=p.frame(98000)
        assertEquals(700L,f.phaseLeft)
        p.resume(98000)
        assertEquals(2,p.frame(109000).cycle)
        assertEquals(9700L,p.frame(109000).remaining)
        assertTrue(p.frame(300000).finished)
        assertEquals("0:00",clockText(p.frame(300000).remaining))
    }

    @Test fun allTransitionsAreContinuousAndFinite() {
        for (pattern in rhythms(listOf(1,0,1,0))) {
            val p=Practice(pattern,2)
            p.resume(0)
            var ms=0L
            repeat(2) {
                for (phase in pattern.phases) {
                    val f=p.frame(ms)
                    assertEquals(phase,f.phase)
                    assertEquals(phase.duration,f.phaseLeft)
                    assertEquals(phase.breath.from,f.expansion,.001f)
                    ms+=phase.duration
                    assertEquals(phase.breath.to,p.frame(ms).expansion,.001f)
                }
            }
            assertEquals(ms,p.total)
            assertTrue(p.frame(ms).finished)
        }
    }

    @Test fun zeroHoldsAndInvalidCustomValues() {
        assertEquals(2,rhythms(listOf(1,0,1,0)).last().phases.size)
        assertTrue(runCatching { rhythms(listOf(1,0,0,0)) }.isFailure)
        assertTrue(runCatching { rhythms(listOf(1,0,61,0)) }.isFailure)
        assertTrue(runCatching { Practice(wave,0) }.isFailure)
        assertEquals("1:00",clockText(59_100))
        assertEquals("1 цикл",cyclesText(1))
        assertEquals("11 циклов",cyclesText(11))
        assertEquals("22 цикла",cyclesText(22))
    }
}
