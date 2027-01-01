package dev.encopod

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ModelCatalogTest {
    private val catalog by lazy { File("src/main/assets/models.tsv").bufferedReader().use(::readCatalog) }

    @Test fun everyListedNameMatchesTheActualAndroidSettingsPath() {
        assertEquals(636,catalog.models.size)
        assertEquals(47,catalog.models.map { it.brand }.distinct().size)
        assertEquals(300,catalog.search("","Headphones","").size)
        for (entry in catalog.models) {
            assertEquals(entry,catalog.match(entry.name))
            val pair=PairedOutput("01:23:45:67:89:AB",entry.name,true)
            assertEquals(entry.name,entry.support,pair.controlLevel())
            assertEquals("Phone controls",pair.copy(audio=false).controlLevel())
            assertFalse(pair.copy(deviceClass=android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER).controlLevel()=="Device settings")
        }
    }

    @Test fun displayAliasesNeverGrantBluetoothAccess() {
        assertEquals("boAt Rockerz 518",catalog.match("ROCKERZ 518")?.name)
        assertEquals("Apple AirPods Max 2",catalog.match("AirPods Max 2")?.name)
        assertEquals("Sony WH-1000XM5",catalog.match("WH 1000XM5")?.name)
        assertNull(hardwareProfile("WH 1000XM5"))
        assertEquals("soundcore Space A40",catalog.match("Anker soundcore space a40")?.name)
        assertEquals("Samsung Galaxy Buds2 Pro",catalog.match("Galaxy Buds2 Pro (F13E)")?.name)
        assertNull(catalog.match("Q"))
        assertNull(catalog.match("Buds"))
        assertNull(catalog.match("Rockerz 518 Pro Max"))
        assertNull(catalog.match("Galaxy Buds2 Pro speaker"))
        assertEquals("Phone controls",PairedOutput("a","Unknown headphones",true).controlLevel())
    }

    @Test fun filtersIncludeAliasesButKeepHeadphonesAndNeckbandsSeparate() {
        assertEquals("boAt Rockerz 450 Pro",catalog.search("boat 450 pro","Headphones","Phone controls").single().name)
        assertTrue(catalog.search("Rockerz 255","Headphones","").isEmpty())
        assertTrue(catalog.search("Rockerz 255","Neckbands","Device settings").any { it.detail.contains("Spatial audio") })
        assertTrue(catalog.search("Nirvanaa 751ANC","","").isNotEmpty())
        assertTrue(catalog.search("AirPods max","","Device settings").isEmpty())
        assertEquals("Samsung Galaxy Buds+",catalog.search("galaxy buds+","","").single().name)
        assertEquals("FreeBuds SE 3",catalog.search("FreeBuds SE 3","","Battery only").single().name.removePrefix("HUAWEI "))
    }
}
