package com.kei.pulse.model

import com.kei.pulse.model.HandBack.Exit
import com.kei.pulse.model.HandBack.MasterOff
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HandBackTest {

    @Test fun `a failed clock write is a miss even when every readback matches`() {
        assertEquals("clocks", HandBack.miss(readbackMiss = null, clocksOwed = true, clocksWritten = false))
        assertEquals("clocks,fan:4!=5", HandBack.miss("fan:4!=5", clocksOwed = true, clocksWritten = false))
    }

    @Test fun `written clocks, or none owed, leave the readbacks to decide`() {
        assertNull(HandBack.miss(null, clocksOwed = true, clocksWritten = true))
        assertNull(HandBack.miss(null, clocksOwed = false, clocksWritten = false))
        assertEquals("fan:4!=5", HandBack.miss("fan:4!=5", clocksOwed = true, clocksWritten = true))
    }

    @Test fun `an unproven exit restore keeps the snapshot until the tries run out`() {
        assertEquals(Exit.KEEP_AND_RETRY, HandBack.exit(unproven = true, retries = 0, limit = 10))
        assertEquals(Exit.KEEP_AND_RETRY, HandBack.exit(unproven = true, retries = 9, limit = 10))
        assertEquals(Exit.GIVE_UP, HandBack.exit(unproven = true, retries = 10, limit = 10))
        assertEquals(Exit.DONE, HandBack.exit(unproven = false, retries = 3, limit = 10))
    }

    private var reverts = 0
    private var pauses = 0
    private fun masterOff(worksOn: Int, backOnAfter: Int = Int.MAX_VALUE) = runBlocking {
        HandBack.masterOff(
            tries = 5,
            stillOff = { reverts < backOnAfter },
            revert = { ++reverts >= worksOn },
            pause = { pauses++ },
        )
    }

    @Test fun `a master off that works first time does not wait`() {
        assertEquals(MasterOff.HANDED_BACK, masterOff(worksOn = 1))
        assertEquals(1 to 0, reverts to pauses)
    }

    @Test fun `a failed master off is retried`() {
        assertEquals(MasterOff.HANDED_BACK, masterOff(worksOn = 3))
        assertEquals(3 to 2, reverts to pauses)
    }

    @Test fun `a master off that never works is reported as failed, not done`() {
        assertEquals(MasterOff.FAILED, masterOff(worksOn = Int.MAX_VALUE))
        assertEquals(5 to 4, reverts to pauses)
    }

    @Test fun `turning PULSE back on stops the retries`() {
        assertEquals(MasterOff.SWITCHED_BACK_ON, masterOff(worksOn = 4, backOnAfter = 2))
        assertEquals(2, reverts)
    }
}
