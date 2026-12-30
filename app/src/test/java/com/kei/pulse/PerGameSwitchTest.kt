package com.kei.pulse

import android.os.Looper
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerGameSwitchTest {

    /** The watcher also drives the Custom fan, RGB, AutoTDP and the overlay; it stops itself when nothing needs it. */
    @Test fun `turning per-game profiles off never stops the watcher`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).get()
        MainActivity::class.java.getDeclaredMethod("setPerAppProfilesEnabled", Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .invoke(activity, false)
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50) // the switch is saved on DataStore's own thread
        }
        assertNull(shadowOf(activity).nextStoppedService)
    }
}
