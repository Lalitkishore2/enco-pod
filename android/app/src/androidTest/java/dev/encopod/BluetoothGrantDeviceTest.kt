package dev.encopod

import android.Manifest
import android.os.Build
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in on a disposable emulator with a single active simulated A2DP media route. */
class BluetoothGrantDeviceTest {
    @Test @SdkSuppress(minSdkVersion = 33)
    fun firstGrantRefreshesMaskedAddressWithoutRestarting() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("virtualBluetooth") == "true")
        check(Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        assertFalse(app.hasBluetooth())
        val audio = app.mediaManager
        val previous = audio.attachedOutputs().filter { bluetoothMedia(it.type) }
        assertTrue("Connect the simulated A2DP route first",previous.isNotEmpty())
        // API 35 can expose a usable media address before the Bluetooth grant.
        // Preserve the masked-route regression check on the API 36 test image.
        if (Build.VERSION.SDK_INT>=36) assertTrue(previous.none { usablePairAddress(it.address) })
        instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.BLUETOOTH_CONNECT)
        assertTrue(app.hasBluetooth())
        val selected = app.bondedAudioCandidates().single { it.name == "Sesh ANC" }.address
        assertTrue(previous.all { !usablePairAddress(it.address) || it.address==selected })
        app.refreshGrantedRoute()
        assertNotNull("Active headset still masked after Nearby devices grant", audio.selectedMediaOutput(selected))
    }
}
