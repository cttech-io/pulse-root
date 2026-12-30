package com.kei.pulse.data

import com.kei.pulse.root.SuRoot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A scan that root never answered must not leave the temperatures blank until the process restarts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ZoneScanRetryTest {
    private val suProbed = SuRoot::class.java.getDeclaredField("probed").apply { isAccessible = true }
    private var suBefore: Any? = null

    @Before fun noRealSuStarts() {
        suBefore = suProbed.get(SuRoot)
        suProbed.set(SuRoot, false)
    }

    @After fun reset() = suProbed.set(SuRoot, suBefore)

    private var now = 0L
    private var scans = 0
    private var rootUp = false
    private val nodes = mutableMapOf(
        "/sys/class/thermal/thermal_zone0/type" to "cpu-0-0",
        "/sys/class/thermal/thermal_zone1/type" to "gpuss-0",
    )
    private val reader = TelemetryReader(
        zoneRetry = RetryGate(RetryGate.PROBE_RETRY_MS) { now },
        readNode = { path ->
            if (path == "/sys/class/thermal/thermal_zone0/type") scans++
            if (rootUp) nodes[path] else null
        },
    )

    private fun field(name: String) =
        TelemetryReader::class.java.getDeclaredField(name).apply { isAccessible = true }.get(reader)

    @Test fun `a scan root never answered is retried after the wait, not on every tick`() {
        reader.read(emptyList())
        assertEquals(false, field("zonesResolved"))
        rootUp = true
        now = RetryGate.PROBE_RETRY_MS - 1
        reader.read(emptyList())
        assertEquals("no rescan before the wait is over", 1, scans)
        now = RetryGate.PROBE_RETRY_MS
        reader.read(emptyList())
        assertEquals("/sys/class/thermal/thermal_zone0", field("cpuZone"))
        assertEquals("/sys/class/thermal/thermal_zone1", field("gpuZone"))
    }

    @Test fun `a device without a GPU zone is scanned once`() {
        rootUp = true
        nodes.remove("/sys/class/thermal/thermal_zone1/type")
        reader.read(emptyList())
        assertEquals(true, field("zonesResolved"))
        val afterFirst = scans
        now = RetryGate.PROBE_RETRY_MS * 10
        reader.read(emptyList())
        assertEquals(afterFirst, scans)
    }

    @Test fun `the gate opens first time and again only after the wait`() {
        val gate = RetryGate(100) { now }
        assertTrue(gate.due())
        gate.failed()
        assertFalse(gate.due())
        now = 100
        assertTrue(gate.due())
    }
}
