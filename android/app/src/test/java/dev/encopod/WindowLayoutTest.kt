package dev.encopod

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class WindowLayoutTest {
    @Test fun selectNavigationByUsableWindowInsteadOfDeviceModel() {
        assertEquals(NavigationMode.DOCK, navigationMode(360.dp, 800.dp, 1f))
        assertEquals(NavigationMode.DOCK, navigationMode(520.dp, 720.dp, 1f))
        assertEquals(NavigationMode.ICONS, navigationMode(640.dp, 280.dp, 1f))
        assertEquals(NavigationMode.RAIL, navigationMode(800.dp, 1000.dp, 1f))
        assertEquals(NavigationMode.ICONS, navigationMode(800.dp, 1000.dp, 2f))
        assertEquals(NavigationMode.DOCK, navigationMode(640.dp, 190.dp, 1f))
    }
}
