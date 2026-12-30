package com.kei.pulse.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kei.pulse.model.AppSettings
import com.kei.pulse.model.PerAppConfig
import com.kei.pulse.overlay.OverlayStats
import com.kei.pulse.overlay.QuickAccessAction
import com.kei.pulse.overlay.QuickAccessContent
import com.kei.pulse.overlay.QuickAccessNavIntent
import com.kei.pulse.ui.theme.PulseTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Switching a game to Global deletes its profile, so one stray touch must not be enough. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class QuickAccessScopeTouchTest {
    @get:Rule val rule = createComposeRule()
    private val actions = mutableListOf<QuickAccessAction>()

    private fun show(config: PerAppConfig?) {
        val settings = AppSettings(quickAccessEnabled = true, quickAccessPerGameScope = true)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PulseTheme(settings = settings) {
                QuickAccessContent(
                    statsFlow = MutableStateFlow(OverlayStats()),
                    settingsFlow = MutableStateFlow(settings),
                    perAppFlow = MutableStateFlow(config),
                    expandedFlow = MutableStateFlow(true),
                    showHandleFlow = MutableStateFlow(true),
                    navIntents = MutableSharedFlow<QuickAccessNavIntent>(),
                    fpsOptions = listOf(60, 120),
                    onExpand = {},
                    onClose = {},
                    onAction = { actions += it },
                )
            }
        }
        rule.mainClock.advanceTimeBy(400)
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performClick()
        rule.mainClock.advanceTimeBy(300)
    }

    private val hint = "Ⓐ or tap again — removes this game's profile"

    @Test fun `Global needs a second tap when the game has a profile`() {
        show(PerAppConfig(packageName = "game"))
        tap("Global")
        assertEquals(emptyList<QuickAccessAction>(), actions)
        rule.onNodeWithText(hint).assertExists()
        tap("Global")
        assertEquals(listOf<QuickAccessAction>(QuickAccessAction.SetScope(false)), actions)
    }

    @Test fun `tapping Per-Game calls it off`() {
        show(PerAppConfig(packageName = "game"))
        tap("Global")
        tap("Per-Game")
        rule.onNodeWithText(hint).assertDoesNotExist()
        assertEquals(emptyList<QuickAccessAction>(), actions)
    }

    @Test fun `with no profile to lose one tap is enough`() {
        show(null)
        tap("Global")
        assertEquals(listOf<QuickAccessAction>(QuickAccessAction.SetScope(false)), actions)
    }
}
