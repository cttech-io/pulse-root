package com.kei.pulse.model

import com.kei.pulse.data.FanCurveController
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A kernel-driven fan (LineageOS) may stop: 0 %, or its slowest speed and up. */
class StoppableFanTest {
    private val table = KernelFan.tableFor("odin3portal")!!

    @Before fun kernelFan() = FanHardware.setForTest(FanHardware.kernel("/sys/class/hwmon/hwmon3", table))
    @After fun reset() = FanHardware.setForTest(null)

    private fun controller(writes: MutableList<Int>) =
        FanCurveController(writeDuty = { writes += it }, readRpm = { null }).apply { period = 255; slewPerSecond = 40 }

    @Test fun `percent maps to off or a speed the fan turns at`() {
        assertEquals(0, FanCurve.percentToDuty(0, 255))
        assertEquals(0, FanCurve.percentToDuty(15, 255))
        assertEquals(40, FanCurve.percentToDuty(16, 255)) // the kernel's own first level
        assertEquals(255, FanCurve.percentToDuty(100, 255))
    }

    @Test fun `a curve can be drawn down to zero`() {
        val points = listOf(FanCurvePoint(30, 40), FanCurvePoint(80, 80))
        assertEquals(0, FanCurveEditing.movePoint(points, 0, 30, 0)[0].percent)
        assertEquals(0, FanGraphGeometry.fromNorm(0f, 1f).percent)
        assertEquals(0, FanCurve(FanCurveEditing.movePoint(points, 0, 30, 0)).percentFor(25))
    }

    @Test fun `the system's curve is off when cool and matches the kernel's levels`() {
        assertEquals(0, KernelFan.CURVE.percentFor(40))
        for ((c, state) in mapOf(50 to 1, 55 to 2, 65 to 4, 85 to 8)) assertEquals(KernelFan.percentFor(state), KernelFan.CURVE.percentFor(c))
        assertEquals(100, KernelFan.CURVE.percentFor(90))
        assertTrue(KernelFan.CURVE.points.size <= FanCurveEditing.MAX_POINTS)
        assertEquals(KernelFan.CURVE, FanCurve.parse(KernelFan.CURVE.serialize()))
    }

    @Test fun `with nothing saved each fan starts on its own default curve`() {
        assertEquals(KernelFan.CURVE, FanCurve.parse(null))
        FanHardware.setForTest(null)
        assertEquals(FanCurve.DEFAULT, FanCurve.parse(null))
    }

    @Test fun `the fan ramps down to a stop and starts at its slowest speed`() {
        val w = mutableListOf<Int>()
        val c = controller(w).apply { startFrom(30) }
        c.setTargetPercent(0)
        repeat(10) { c.slew(300) }
        assertEquals(0, w.last())
        assertTrue("nothing between off and the slowest speed: $w", w.none { it in 1..39 })
        c.setTargetPercent(16)
        repeat(10) { c.slew(300) }
        assertEquals(40, w.last())
        assertTrue(w.none { it in 1..39 })
    }

    @Test fun `a wish wavering around the slowest speed does not switch the fan on and off`() {
        val w = mutableListOf<Int>()
        val c = controller(w)
        c.setTargetPercent(16)
        repeat(5) { c.slew(300) }
        for (p in listOf(15, 16, 12, 17, 14, 16)) {
            c.setTargetPercent(p)
            repeat(5) { c.slew(300) }
            assertTrue("$p", c.spinning && w.last() >= 40)
        }
        c.setTargetPercent(8)
        assertFalse(c.spinning)
        c.setTargetPercent(12)
        assertFalse("a stopped fan waits for its slowest speed", c.spinning)
    }

    @Test fun `the floor follows the kernel 10 degrees behind and holds a turning fan`() {
        fun floor(c: Int, spinning: Boolean, zone: String = "gpuss-0") = KernelFan.floorPercent(table, mapOf(zone to c * 1000), spinning)
        assertEquals(0, floor(59, spinning = false))
        assertEquals(16, floor(60, spinning = false))
        assertEquals(16, floor(56, spinning = true))
        assertEquals(0, floor(54, spinning = true))
        assertEquals(KernelFan.percentFor(4), floor(75, spinning = true))
        assertEquals(KernelFan.percentFor(4), floor(75, spinning = false, zone = "cpu-0-5-0"))
        assertEquals("the battery gets no slack", KernelFan.percentFor(7), floor(43, spinning = false, zone = "sys-therm-11"))
    }

    @Test fun `a turning fan holds until 5 degrees below where its curve starts it`() {
        assertEquals(16, KernelFan.CURVE.holdPercent(45))
        assertEquals(0, KernelFan.CURVE.holdPercent(44))
        assertEquals(16, FanPreset.QUIET.setup.curve.holdPercent(55))
        assertEquals(0, FanPreset.QUIET.setup.curve.holdPercent(54))
        FanHardware.setForTest(null)
        assertEquals("a fan that never stops needs no hold", 0, FanCurve.DEFAULT.holdPercent(80))
    }

    private fun checkPresets() {
        val (quiet, balanced, cool) = FanPreset.entries.map { it.setup.curve }
        for (t in 20..100) {
            assertTrue("$t", quiet.percentFor(t) <= balanced.percentFor(t) && balanced.percentFor(t) <= cool.percentFor(t))
            if (t > 20) for (c in listOf(quiet, balanced, cool)) assertTrue("never slower when hotter ($t)", c.percentFor(t) >= c.percentFor(t - 1))
        }
        for (p in FanPreset.entries) {
            assertEquals(100, p.setup.curve.percentFor(FanCurve.THERMAL_OVERRIDE_C))
            assertEquals("survives being saved", p, FanPreset.of(p.setup.copy(curve = FanCurve.parse(p.setup.curve.serialize()))))
            assertTrue(p.setup.curve.points.size <= FanCurveEditing.MAX_POINTS)
        }
        assertEquals(FanCurve.deviceDefault, balanced)
    }

    @Test fun `presets are ordered from quiet to cool on LineageOS`() = checkPresets()

    @Test fun `presets are ordered from quiet to cool on stock firmware`() {
        FanHardware.setForTest(null)
        checkPresets()
    }

    @Test fun `Quiet is not overridden by the floor and is really quieter than the system`() {
        for (t in 20..89) {
            val floor = KernelFan.floorPercent(table, mapOf("gpuss-0" to t * 1000, "cpu-0-0-0" to t * 1000), spinning = false)
            assertTrue("$t: floor $floor", FanPreset.QUIET.setup.curve.percentFor(t) >= floor)
        }
        assertEquals(0, FanCurve.percentToDuty(FanPreset.QUIET.setup.curve.percentFor(58), 255))
        assertTrue(FanPreset.QUIET.setup.curve.percentFor(70) < KernelFan.CURVE.percentFor(70))
    }

    @Test fun `the fan still goes to full at the thermal override and on a hot battery`() {
        val w = mutableListOf<Int>()
        controller(w).apply { curve = FanCurve(listOf(FanCurvePoint(30, 0), FanCurvePoint(95, 0))); setTarget(90); slew(300) }
        assertEquals(255, w.last())
        assertEquals(KernelFan.percentFor(8), KernelFan.floorPercent(table, mapOf("sys-therm-11" to 45_000, "gpuss-0" to 40_000), false))
    }

    @Test fun `holding a temperature lets the fan stop below the target`() {
        assertEquals(0, FanTempController().update(50, 78, 1.0))
        assertEquals(100, FanTempController().update(90, 78, 1.0))
    }

    @Test fun `the gate has a gap only where the fan can stop`() {
        assertEquals(50, CustomFanGate.thresholdC(active = false, canStop = true))
        assertEquals(45, CustomFanGate.thresholdC(active = true, canStop = true))
        assertEquals(50, CustomFanGate.thresholdC(active = true, canStop = false))
    }

    @Test fun `stock firmware keeps its 20 percent floor`() {
        FanHardware.setForTest(null)
        assertEquals(10_000, FanCurve.percentToDuty(0, 50_000))
        assertEquals(20, FanCurve(listOf(FanCurvePoint(30, 0), FanCurvePoint(80, 80))).percentFor(25))
    }
}
