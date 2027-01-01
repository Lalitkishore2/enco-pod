package dev.encopod

import android.bluetooth.BluetoothDevice
import android.media.AudioDeviceInfo
import org.junit.Assert.*
import org.junit.Test

class PairedOutputsTest {
    private data class Output(val type: Int, val address: String)
    private val selected = "AA:BB:CC:DD:EE:10"
    private val other = "AA:BB:CC:DE:EE:10"
    private val classic = Output(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, selected.lowercase())
    private val le = Output(AudioDeviceInfo.TYPE_BLE_HEADSET, selected)
    private val speaker = Output(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "")
    private fun route(vararg outputs: Output, legacy: Boolean = false, pair: String? = selected) =
        mediaRoute(pair, outputs.asList(), legacy, Output::type, Output::address)

    @Test fun mediaRequiresOneMatchingActiveRouteEvenWhenAnotherOutputHasTheSameName() {
        for (sink in listOf(classic, le)) {
            assertSame(sink, route(sink))
            assertNull(route(sink, pair = null))
            assertNull(route(sink.copy(address = other)))
            assertNull(route(sink, sink.copy(address = other)))
            assertNull(route(sink, speaker))
            assertNull(route(speaker, sink))
        }
        assertNull(route(classic, le))
        assertNull(route())
    }

    @Test fun legacyConnectivityAloneDoesNotSelectBetweenCompetingOutputs() {
        val callEndpoint = Output(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, selected)
        assertSame(classic, route(speaker, callEndpoint, classic, legacy = true))
        assertNull(route(speaker, le, legacy = true))
        assertNull(route(classic, classic.copy(address = other), legacy = true))
        for (type in listOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER
        )) {
            val competing = Output(type, selected)
            assertNull("Unexpected legacy route with type $type", route(classic, competing, legacy = true))
            if (type != le.type) assertNull(route(competing))
        }
        assertNull(route(callEndpoint))
    }

    @Test fun maskedOrMissingAddressesCannotMatchEvenWhenBothSourcesAgree() {
        for (hidden in listOf("", " ", "invalid", "AA:BB:CC:DD:EE", "00:00:00:00:00:00",
            "02:00:00:00:00:00", "ff:ff:ff:ff:ff:ff")) {
            assertFalse(matchesPair(hidden, hidden, true))
            assertNull(route(le.copy(address = hidden), pair = hidden))
        }
        assertTrue(matchesPair(selected, selected, true))
        assertFalse(matchesPair(selected, selected, false))
    }

    @Test fun aTransportDisconnectKeepsOnlyAConfirmedAlternatePath() {
        val bredr = BluetoothDevice.TRANSPORT_BREDR
        val lowEnergy = BluetoothDevice.TRANSPORT_LE
        assertTrue(otherTransportRouted(bredr, le.type))
        assertTrue(otherTransportRouted(lowEnergy, classic.type))
        assertFalse(otherTransportRouted(bredr, classic.type))
        assertFalse(otherTransportRouted(lowEnergy, le.type))
        assertFalse(otherTransportRouted(BluetoothDevice.TRANSPORT_AUTO, le.type))
        assertFalse(otherTransportRouted(bredr, speaker.type))
        assertFalse(otherTransportRouted(lowEnergy, null))
    }

    @Test fun duplicateNamesAndSuffixesRemainDistinctWithoutGrantingVendorAccess() {
        for (name in listOf("TWS", "AirPods Pro", "Galaxy Buds2 Pro", "WF-1000XM5",
            "Enco Buds3 Pro", "Enco Buds3 Pro+ copy", "  ", null)) {
            val first = PairedOutput(selected, name, true)
            val second = PairedOutput(other, name, true)
            val pairs = listOf(first, second)
            assertFalse(first.enco)
            assertEquals("DD:EE:10", first.suffix(pairs))
            assertEquals("DE:EE:10", second.suffix(pairs))
            assertEquals("EE:10", first.suffix(listOf(first)))
            if (name.isNullOrBlank()) assertEquals("Bluetooth device", first.title)
        }
        assertTrue(PairedOutput(selected, "OPPO Enco Buds3 Pro+", true).enco)
    }
}
