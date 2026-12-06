package dev.garado.metronome

import kotlin.test.Test
import kotlin.test.assertEquals

class MetronomeStateTest {

    @Test
    fun `setBpm clamps below min`() {
        MetronomeState.setBpm(1)
        assertEquals(20, MetronomeState.bpm.value)
    }

    @Test
    fun `setBpm clamps above max`() {
        MetronomeState.setBpm(1000)
        assertEquals(300, MetronomeState.bpm.value)
    }

    @Test
    fun `setBpm in range`() {
        MetronomeState.setBpm(140)
        assertEquals(140, MetronomeState.bpm.value)
    }

    @Test
    fun `incrementBpm clamps at max`() {
        MetronomeState.setBpm(300)
        MetronomeState.incrementBpm()
        assertEquals(300, MetronomeState.bpm.value)
    }

    @Test
    fun `decrementBpm clamps at min`() {
        MetronomeState.setBpm(20)
        MetronomeState.decrementBpm()
        assertEquals(20, MetronomeState.bpm.value)
    }

    @Test
    fun `togglePlaying flips isPlaying`() {
        val initial = MetronomeState.isPlaying.value
        MetronomeState.togglePlaying()
        assertEquals(!initial, MetronomeState.isPlaying.value)
        MetronomeState.togglePlaying()
        assertEquals(initial, MetronomeState.isPlaying.value)
    }

    @Test
    fun `toggleSetting flips only matching label`() {
        val before = MetronomeState.settings.value.associate { it.label to it.enabled }

        MetronomeState.toggleSetting("Haptic Feedback")

        val after = MetronomeState.settings.value.associate { it.label to it.enabled }
        assertEquals(!before["Haptic Feedback"]!!, after["Haptic Feedback"])
        for (label in before.keys - "Haptic Feedback") {
            assertEquals(before[label], after[label])
        }

        // leave global state as it was, for other tests
        MetronomeState.toggleSetting("Haptic Feedback")
    }

    @Test
    fun `toggleSetting unknown label is a no-op`() {
        val before = MetronomeState.settings.value
        MetronomeState.toggleSetting("Not A Real Setting")
        assertEquals(before, MetronomeState.settings.value)
    }

    @Test
    fun `TimeSignature toString`() {
        assertEquals("3/4", TimeSignature(3, 4).toString())
        assertEquals("7/8", TimeSignature(7, 8).toString())
    }

    @Test
    fun `subdivisionCount values`() {
        assertEquals(1, Subdivision.QUARTER.subdivisionCount)
        assertEquals(2, Subdivision.EIGHTH.subdivisionCount)
        assertEquals(3, Subdivision.TRIPLET.subdivisionCount)
        assertEquals(4, Subdivision.SIXTEENTH.subdivisionCount)
        assertEquals(5, Subdivision.QUINTUPLET.subdivisionCount)
        assertEquals(6, Subdivision.SEXTUPLET.subdivisionCount)
    }
}
