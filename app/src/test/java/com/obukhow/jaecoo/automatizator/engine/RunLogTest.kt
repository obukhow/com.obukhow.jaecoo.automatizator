package com.obukhow.jaecoo.automatizator.engine

import com.obukhow.jaecoo.automatizator.model.RuleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RunLogTest {
    @Test
    fun newestStartStaysFirstAndTheListIsCapped() {
        var entries = emptyList<RunEntry>()
        repeat(RunLog.LIMIT + 5) { index ->
            entries = RunLog.begin(entries, index.toLong(), index)
        }
        assertEquals(RunLog.LIMIT, entries.size)
        assertEquals((RunLog.LIMIT + 4).toLong(), entries.first().startedAt)
        assertEquals(5L, entries.last().startedAt)
    }

    @Test
    fun temperatureIsFilledOnceAndNotReplaced() {
        val started = RunLog.begin(emptyList(), 10L, null)
        val filled = RunLog.noteTemp(started, -3)
        assertEquals(-3, filled.first().outsideC)
        assertEquals(-3, RunLog.noteTemp(filled, 8).first().outsideC)
        assertNull(RunLog.noteTemp(started, null).first().outsideC)
    }

    @Test
    fun automationIsListedOnceOnTheLatestStart() {
        val started = RunLog.begin(RunLog.begin(emptyList(), 1L, 4), 2L, -3)
        val once = RunLog.note(started, RunLog.rule(RuleId.DRIVER_HEAT, 2))
        val twice = RunLog.note(once, RunLog.rule(RuleId.DRIVER_HEAT, 2))
        val withWheel = RunLog.note(twice, RunLog.rule(RuleId.WHEEL, 1))
        assertEquals(listOf("DRIVER_HEAT:2", "WHEEL:1"), withWheel.first().events)
        assertEquals(emptyList<String>(), withWheel[1].events)
        assertEquals(emptyList<RunEntry>(), RunLog.note(emptyList(), RunLog.CLIMATE))
    }

    @Test
    fun encodedLogRoundTrips() {
        val entries = RunLog.note(
            RunLog.begin(emptyList(), 1_700_000_000_000L, null, "Денис"),
            RunLog.CLIMATE,
        )
        val decoded = RunLog.decode(RunLog.encode(entries))
        assertEquals(entries, decoded)
        assertEquals("Денис", decoded.first().driver)
    }

    @Test
    fun olderLogWithoutADriverStillReads() {
        val decoded = RunLog.decode("10|-3|CLIMATE")
        assertEquals("", decoded.first().driver)
        assertEquals(-3, decoded.first().outsideC)
        assertEquals(listOf("CLIMATE"), decoded.first().events)
    }
}
