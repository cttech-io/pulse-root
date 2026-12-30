package com.kei.pulse.ui.shots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kei.pulse.data.FanController
import com.kei.pulse.model.AppSettings
import com.kei.pulse.model.FanCurve
import com.kei.pulse.model.FanCurvePoint
import com.kei.pulse.model.FanCurveSetup
import com.kei.pulse.model.FanHardware
import com.kei.pulse.model.FanPreset
import com.kei.pulse.model.KernelFan
import com.kei.pulse.model.PulseThemeId
import com.kei.pulse.ui.shots.ShotSupport.shoot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Custom fan's presets and their undo, with the page's callbacks really changing the settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = ControllerPagesTest.PORTAL)
class FanPresetsTest {
    @get:Rule val rule = createComposeRule()

    private val mine = FanCurveSetup(FanCurve(listOf(FanCurvePoint(40, 33), FanCurvePoint(85, 90))), bias = -10, responseStep = 25)
    private var setup by mutableStateOf(mine)

    @Before fun only() = ShotSupport.requireShots()
    @After fun reset() = FanHardware.setForTest(null)

    private fun show() {
        val settings = AppSettings(themeId = PulseThemeId.SIGNAL)
        rule.setContent {
            ShotScreens.FanPage(
                settings, FanController.CUSTOM, hold = false,
                editor = ShotScreens.fanEditor(settings).copy(
                    curve = setup.curve, bias = setup.bias, responseStep = setup.responseStep,
                    onCurveChange = { setup = setup.copy(curve = it) },
                    onBiasChange = { setup = setup.copy(bias = it) },
                    onResponseStepChange = { setup = setup.copy(responseStep = it) },
                ),
            )
        }
    }

    private fun tap(text: String) = rule.onNodeWithText(text).performScrollTo().performClick().also { rule.waitForIdle() }

    private fun lineage() = FanHardware.setForTest(FanHardware.kernel("/sys/class/hwmon/hwmon3", KernelFan.tableFor("odin3portal")!!))

    private fun everyPresetThenBack() {
        for (preset in FanPreset.entries) {
            tap(preset.label)
            assertEquals(preset.setup, setup)
        }
        tap("Back to my curve")
        assertEquals("the undo returns the user's own curve, not the last preset", mine, setup)
        rule.onNodeWithText("Back to my curve").assertDoesNotExist()
    }

    @Test fun stockFirmwarePresets() {
        show()
        everyPresetThenBack()
        rule.onNodeWithText("Auto-calibrate").assertExists()
    }

    @Test fun lineagePresetsAndNoCalibration() {
        lineage()
        show()
        everyPresetThenBack()
        rule.onNodeWithText("Auto-calibrate").assertDoesNotExist()
        for (preset in FanPreset.entries) {
            tap(preset.label)
            with(ShotSupport) { rule.shoot("fan-preset-${preset.name.lowercase()}") }
        }
    }

    @Test fun balancedResetsTheCurve() {
        lineage()
        show()
        tap("Balanced")
        assertEquals(FanCurveSetup(KernelFan.CURVE, 0, FanCurve.DEFAULT_SLEW), setup)
    }

    @Test fun anEditAfterAPresetEndsTheUndo() {
        show()
        tap("Cool")
        setup = setup.copy(bias = 5)
        rule.waitForIdle()
        rule.onNodeWithText("Back to my curve").assertDoesNotExist()
    }
}
