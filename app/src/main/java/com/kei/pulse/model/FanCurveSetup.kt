package com.kei.pulse.model

/** Everything that shapes the Custom fan's curve mode: what "Reset curve" replaces and its undo brings back. */
data class FanCurveSetup(val curve: FanCurve, val bias: Int, val responseStep: Int) {
    companion object {
        val deviceDefault: FanCurveSetup get() = FanCurveSetup(FanCurve.deviceDefault, bias = 0, responseStep = FanCurve.DEFAULT_SLEW)
    }
}
