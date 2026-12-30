package com.kei.pulse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kei.pulse.model.ProfileStateResolver
import com.kei.pulse.root.PerformanceCommandBuilder
import com.kei.pulse.root.RootCommandRunner
import com.kei.pulse.root.RootExec
import com.kei.pulse.root.SuRoot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pre-sleep clocks are the user's own: a missed wake restore must never let the sleep profile replace them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SleepRestoreStateTest {
    private val base = "/sys/devices/system/cpu/cpufreq/policy0"
    private val files = mutableMapOf(
        "$base/scaling_max_freq" to "3000000",
        "$base/cpuinfo_max_freq" to "3000000",
        "$base/cpuinfo_min_freq" to "300000",
        "$base/scaling_min_freq" to "300000",
        "$base/scaling_available_frequencies" to "300000 1000000 1500000 2000000 3000000",
        "$base/affected_cpus" to "0 1",
    )
    private val fs = object : SysfsFileSystem {
        override fun listPolicyDirectories(root: String) = listOf(base)
    }
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val storage = ProfileStorage(context)
    private val exec = RootExec()
    private val repo = PerformanceRepository(
        CpuPolicyDetector(fs, PrivilegedSysfsReader { files[it] }),
        BundledProfileProvider(readProfileJson = { null }),
        storage,
        PerformanceCommandBuilder(),
        RootCommandRunner(context, exec),
        GovernorController(),
        SettingsStorage(context),
    )
    private val suProbed = SuRoot::class.java.getDeclaredField("probed").apply { isAccessible = true }
    private var suBefore: Any? = null

    @Before fun rootLooksAvailableButNoRealSuStarts() {
        suBefore = suProbed.get(SuRoot)
        suProbed.set(SuRoot, false)
        RootExec::class.java.getDeclaredField("pServerAvailable").apply { isAccessible = true }.setBoolean(exec, true)
        assertTrue(exec.rootAvailable)
        runBlocking { storage.clearSleepRestoreState() }
    }

    @After fun reset() {
        suProbed.set(SuRoot, suBefore)
        runBlocking { storage.clearSleepRestoreState() }
    }

    private fun sleep() = runBlocking { repo.applySleepProfile(ProfileStateResolver.STOCK_PROFILE_ID) }
    private fun saved() = runBlocking { storage.sleepRestoreValues.first() }

    @Test fun `going to sleep records the current clocks`() {
        sleep()
        assertEquals(mapOf(0 to 3_000_000), saved())
        assertTrue(runBlocking { repo.hasUnrestoredSleepState() })
    }

    @Test fun `a second sleep before a restore keeps the original clocks`() {
        runBlocking { storage.persistSleepRestoreState(mapOf(0 to 2_000_000), "mine") }
        files["$base/scaling_max_freq"] = "1000000" // the sleep profile is still on the device
        sleep()
        assertEquals(mapOf(0 to 2_000_000), saved())
        assertEquals("mine", runBlocking { storage.sleepRestoreDisplayProfileId.first() })
    }

    @Test fun `a heat throttle at sleep is not recorded as the user's cap`() {
        runBlocking { storage.persistLastValues(mapOf(0 to 2_000_000)) }
        files["$base/scaling_max_freq"] = "1500000"
        sleep()
        assertEquals(mapOf(0 to 2_000_000), saved())
    }

    @Test fun `a reboot leaves nothing to restore`() {
        sleep()
        runBlocking { repo.discardSleepStateAfterReboot() }
        assertFalse(runBlocking { repo.hasUnrestoredSleepState() })
    }
}
