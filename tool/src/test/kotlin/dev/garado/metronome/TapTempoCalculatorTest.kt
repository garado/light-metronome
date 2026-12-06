package dev.garado.metronome

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TapTempoCalculatorTest {

    @Test
    fun `single tap returns null`() {
        val calculator = TapTempoCalculator()
        assertNull(calculator.onTap(0))
    }

    @Test
    fun `two taps 500ms apart is 120bpm`() {
        val calculator = TapTempoCalculator()
        calculator.onTap(0)
        val bpm = calculator.onTap(500)
        assertEquals(120, bpm)
    }

    @Test
    fun `steady 500ms taps stay at 120bpm`() {
        val calculator = TapTempoCalculator()
        var bpm: Int? = null
        for (now in listOf(0L, 500L, 1000L, 1500L, 2000L)) {
            bpm = calculator.onTap(now)
        }
        assertEquals(120, bpm)
    }

    @Test
    fun `gap over 2s resets history`() {
        val calculator = TapTempoCalculator()
        calculator.onTap(0)
        calculator.onTap(500) // 120bpm

        val bpmAfterGap = calculator.onTap(3000)
        assertNull(bpmAfterGap)

        val bpmAfterNextTap = calculator.onTap(3600)
        assertEquals(100, bpmAfterNextTap)
    }

    @Test
    fun `tap within 200ms is rejected as a bounce`() {
        val calculator = TapTempoCalculator()
        calculator.onTap(0)
        calculator.onTap(500) // 120bpm

        val bounced = calculator.onTap(550)
        assertNull(bounced)

        // bounce wasn't recorded, so this still measures against the tap at 500ms
        val next = calculator.onTap(1000)
        assertEquals(120, next)
    }

    @Test
    fun `history window caps at 8 timestamps`() {
        val calculator = TapTempoCalculator()

        // fill the window at 60bpm (1000ms apart): 8 taps, 7 intervals
        val slowTaps = (0..7).map { it * 1000L }
        slowTaps.forEach { calculator.onTap(it) }

        // then tap at 150bpm (400ms apart) until the slow taps age out of the window
        var now = slowTaps.last()
        var bpm: Int? = null
        repeat(7) {
            now += 400
            bpm = calculator.onTap(now)
        }

        assertEquals(150, bpm)
    }
}
