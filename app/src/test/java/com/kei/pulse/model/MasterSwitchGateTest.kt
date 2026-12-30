package com.kei.pulse.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** With the master switch off the system is in control: nothing may write clocks at sleep, wake or boot. */
class MasterSwitchGateTest {
    private val on = AppSettings(pulseEnabled = true, sleepProfileEnabled = true, applyLastProfileOnBoot = true)

    @Test fun `both run when asked for and PULSE is on`() {
        assertTrue(on.sleepProfileActive)
        assertTrue(on.bootApplyActive)
    }

    @Test fun `the master switch stops both`() {
        val off = on.copy(pulseEnabled = false)
        assertFalse(off.sleepProfileActive)
        assertFalse(off.bootApplyActive)
    }

    @Test fun `each still needs its own switch`() {
        assertFalse(on.copy(sleepProfileEnabled = false).sleepProfileActive)
        assertFalse(on.copy(applyLastProfileOnBoot = false).bootApplyActive)
    }
}
