package com.kei.pulse.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.kei.pulse.model.AppSettings
import com.kei.pulse.model.CpuPolicyInfo
import com.kei.pulse.model.TunerState
import com.kei.pulse.ui.theme.PulseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The heat limit moves the live caps all the time; that must not undo what is being edited. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class ProfileEditorLiveCapTest {
    @get:Rule val rule = createComposeRule()

    private val policy = CpuPolicyInfo(
        id = 0, policyPath = "/p0", scalingMaxPath = "/p0/scaling_max_freq", currentMaxFreq = 3_000_000,
        selectableMaxFreq = 3_000_000, observedMaxFreq = 3_000_000, minFreq = 300_000,
        supportedFrequencies = listOf(300_000, 1_000_000, 2_000_000, 3_000_000), cpuIds = listOf(0, 1),
    )
    private var state by mutableStateOf(TunerState(policies = listOf(policy), actualValues = mapOf(0 to 3_000_000)))
    private var saved: Map<Int, Int>? = null

    @Test fun `a live cap change keeps the edits`() {
        rule.setContent {
            PulseTheme(settings = AppSettings()) {
                ProfileEditorDialog(state, null, false, true, onDismiss = {}, onSave = { _, v -> saved = v }, onDelete = {})
            }
        }
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).onFirst()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        rule.waitForIdle()
        state = state.copy(actualValues = mapOf(0 to 2_000_000))
        rule.waitForIdle()
        rule.onNodeWithText("Apply custom values").performScrollTo().performClick()
        rule.waitForIdle()
        assertNotEquals("the slider moved", 3_000_000, saved?.get(0))
        assertNotEquals("the live value replaced the edit", 2_000_000, saved?.get(0))
        assertEquals(setOf(0), saved?.keys)
    }
}
