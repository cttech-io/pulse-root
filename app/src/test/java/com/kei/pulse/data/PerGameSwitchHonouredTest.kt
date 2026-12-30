package com.kei.pulse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kei.pulse.model.PerAppConfig
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Use per-game profiles" decides whether saved profiles apply, without ever losing one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerGameSwitchHonouredTest {
    private val storage = PerAppConfigStorage(ApplicationProvider.getApplicationContext<Context>())
    private val game = PerAppConfig(packageName = "game", profileBinding = PerAppConfig.AUTO_BINDING)

    // The store is shared by every test in the process.
    @After fun clear() = runBlocking { storage.removeConfig("game") }

    @Test fun `off keeps the profiles but takes them out of force`() = runBlocking {
        storage.saveConfig(game)
        storage.persistEnabled(false)
        assertFalse(storage.enabled.first())
        assertEquals(emptyList<PerAppConfig>(), storage.activeConfigs.first())
        assertEquals("nothing is deleted", listOf(game), storage.configs.first())

        storage.persistEnabled(true)
        assertEquals(listOf(game), storage.activeConfigs.first())
    }

    @Test fun `profiles that applied before the update still apply`() {
        assertTrue(PerAppConfigStorage.switchedOn(saved = false, usedSinceItCounts = false) { true })
        assertFalse("nothing set up", PerAppConfigStorage.switchedOn(saved = false, usedSinceItCounts = false) { false })
    }

    @Test fun `once the switch has been used its off is final`() {
        assertFalse(PerAppConfigStorage.switchedOn(saved = false, usedSinceItCounts = true) { true })
    }
}
