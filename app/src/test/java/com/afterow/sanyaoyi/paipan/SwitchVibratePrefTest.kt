package com.afterow.sanyaoyi.paipan

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 「切页震动」开关：默认开、关掉后可读回、重置回到默认 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SwitchVibratePrefTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun defaultOn() {
        assertTrue("默认应有切页震动", PaipanPrefs.switchVibrate(context))
    }

    @Test
    fun offThenOn() {
        PaipanPrefs.setSwitchVibrate(context, false)
        assertFalse(PaipanPrefs.switchVibrate(context))
        PaipanPrefs.setSwitchVibrate(context, true)
        assertTrue(PaipanPrefs.switchVibrate(context))
    }

    @Test
    fun resetRestoresDefault() {
        PaipanPrefs.setSwitchVibrate(context, false)
        PaipanPrefs.reset(context)
        assertTrue("重置后应恢复为开", PaipanPrefs.switchVibrate(context))
    }
}
