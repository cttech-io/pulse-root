package com.kei.pulse.model

/** Everything that shapes the Custom fan's curve mode: what a preset replaces and its undo brings back. */
data class FanCurveSetup(val curve: FanCurve, val bias: Int, val responseStep: Int)

/** Ready-made curves for the Custom fan. [BALANCED] is this device's default, so picking it resets the curve. */
enum class FanPreset(val label: String) {
    QUIET("Quiet"),
    BALANCED("Balanced"),
    COOL("Cool");

    /** The preset for this device's fan: one that may stop (LineageOS), or one that always turns (stock firmware). */
    val setup: FanCurveSetup
        get() {
            val canStop = FanHardware.current.kernelGoverned
            return when (this) {
                QUIET -> FanCurveSetup(if (canStop) QUIET_CAN_STOP else QUIET_ALWAYS_ON, bias = 0, responseStep = 6)
                BALANCED -> FanCurveSetup(FanCurve.deviceDefault, bias = 0, responseStep = FanCurve.DEFAULT_SLEW)
                COOL -> FanCurveSetup(if (canStop) COOL_CAN_STOP else COOL_ALWAYS_ON, bias = 0, responseStep = 20)
            }
        }

    companion object {
        fun of(setup: FanCurveSetup): FanPreset? = entries.firstOrNull { it.setup == setup }

        private fun curve(vararg points: Pair<Int, Int>) = FanCurve(points.map { (t, p) -> FanCurvePoint(t, p) })

        /** The system's curve about 10 °C later, as late as [KernelFan.floorPercent] allows. */
        private val QUIET_CAN_STOP = curve(50 to 0, 60 to 16, 65 to 26, 70 to 30, 75 to 36, 80 to 42, 85 to 60, 90 to 100)
        private val COOL_CAN_STOP = curve(40 to 16, 50 to 30, 60 to 45, 70 to 65, 80 to 90, 85 to 100)
        private val QUIET_ALWAYS_ON = curve(30 to 20, 55 to 20, 65 to 30, 75 to 45, 85 to 75, 90 to 100)
        private val COOL_ALWAYS_ON = curve(30 to 45, 50 to 60, 65 to 80, 75 to 95, 80 to 100)
    }
}
