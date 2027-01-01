package dev.encopod

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class ConnectionSafetyTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext

    private class Phone(base: Context) : ContextWrapper(base) {
        var launches = 0
        var foregroundLaunches = 0
        override fun checkSelfPermission(permission: String) = PackageManager.PERMISSION_GRANTED
        override fun startService(service: Intent): ComponentName? {
            launches++
            return service.component
        }
        override fun startForegroundService(service: Intent): ComponentName? {
            foregroundLaunches++
            return service.component
        }
        override fun getSystemService(name: String): Any? = when (name) {
            AUDIO_SERVICE, APPWIDGET_SERVICE -> throw IllegalStateException("Service restarting")
            BLUETOOTH_SERVICE -> null
            else -> super.getSystemService(name)
        }
    }

    @Test fun userSelectionCanBeCancelledBeforePromotionAndBackgroundStillUsesForegroundStart() {
        val phone = Phone(app)
        val previous = phone.selected
        try {
            phone.prefs.edit().putString("pair", "A1:23:45:67:89:10").apply()
            BudsLink.connect(phone)
            assertEquals(1, phone.launches)
            assertEquals(0, phone.foregroundLaunches)
            BudsLink.connect(phone, popup = true)
            assertEquals(1, phone.foregroundLaunches)
        } finally {
            phone.prefs.edit().putString("pair", previous).apply()
        }
    }

    @Test fun pickerSurvivesTemporaryAudioServiceFailure() {
        assertTrue(Phone(app).pairedOutputs().isEmpty())
    }

    @Test fun aPendingRecoveryBlocksBothAutomaticAndBackgroundRetries() {
        val phone = Phone(app)
        val previous = phone.selected
        val paused = phone.prefs.getBoolean(PAUSE_RECONNECT, false)
        try {
            phone.prefs.edit().putString("pair", "A1:23:45:67:89:10")
                .putBoolean(PAUSE_RECONNECT, true).apply()
            BudsLink.connect(phone)
            BudsLink.connect(phone, popup = true)
            assertEquals(0, phone.launches + phone.foregroundLaunches)
        } finally {
            phone.prefs.edit().putString("pair", previous).putBoolean(PAUSE_RECONNECT, paused).apply()
        }
    }

    @Test fun optionalWidgetFailureCannotTerminateTheBluetoothSession() {
        BudsWidget.update(Phone(app))
    }
}
