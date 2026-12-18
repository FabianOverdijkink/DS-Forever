package app.gamenative.ui.screen.wow

import app.gamenative.ui.screen.wow.GpuProfilePick.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * THE ANBERNIC RG DDS (RgDds): found by its maker and model, the phone's own Vulkan driver, the top screen's exact 5:3 shape. Every other
 * device keeps its profile (GpuProfilePickTest pins those).
 */
class RgDdsTest {
    private val launcher by lazy { File("src/main/java/app/gamenative/ui/screen/wow/WoWForeverScreen.kt").readText().replace("\r\n", "\n") }

    @Test fun theRetailRgDdsIsFoundByItsOwnBuildWords() {
        // read over ADB from a retail unit (Android 16): the maker is Qualcomm's reference name
        assertTrue(RgDds.isRgDds("QUALCOMM", "RG DDS", device = "pineapple", product = "pineapple"))
        // and its renderer would have taken the Thor's 740 profile without the flag
        assertNull(GpuProfilePick.adrenoModel("Adreno (TM) 22"))
        assertEquals(Kind.ADRENO_740, GpuProfilePick.kind(false, false, "Adreno (TM) 22", "QUALCOMM"))
        assertEquals(Kind.RG_DDS, GpuProfilePick.kind(false, false, "Adreno (TM) 22", "QUALCOMM", rgDds = true))
        // display 0 reports its mode as 720 x 1200
        assertEquals("1200x720", RgDds.exactPanel(720, 1200))
        // other Qualcomm reference builds are not it
        assertFalse(RgDds.isRgDds("QUALCOMM", "pineapple for arm64", device = "pineapple"))
        assertFalse(RgDds.isRgDds("QUALCOMM", "RG DS"))
    }

    @Test fun theRgDdsIsFoundByMakerAndModel() {
        for (model in listOf("RG DDS", "RG-DDS", "rg_dds", "RGDDS", "Anbernic RG DDS")) {
            assertTrue(model, RgDds.isRgDds("ANBERNIC", model))
            assertTrue(model, RgDds.isRgDds("Anbernic", model))
        }
        // the firmware may name it in the device or the product instead of the model
        assertTrue(RgDds.isRgDds("anbernic", "Handheld", device = "rgdds"))
        assertTrue(RgDds.isRgDds("anbernic", null, product = "RG_DDS_EEA"))
    }

    @Test fun otherDevicesAreNotTheRgDds() {
        // other Anbernics
        for (model in listOf("RG DS", "RG557", "RG406H", "RG Cube", "RG 477M", "")) assertFalse(model, RgDds.isRgDds("ANBERNIC", model))
        // another maker's device; another maker naming RG DDS only somewhere other than the model
        assertFalse(RgDds.isRgDds("AYN", "Thor"))
        assertFalse(RgDds.isRgDds("AYN", "Thor", device = "rgdds"))
        assertFalse(RgDds.isRgDds("Retroid", "Pocket Duo"))
        assertFalse(RgDds.isRgDds(null, null))
    }

    @Test fun theRgDdsTakesItsOwnProfileBeforeTheRenderer() {
        // its renderer has no three-digit model: without the flag it fell to the Thor's 740 profile
        assertEquals(Kind.ADRENO_740, GpuProfilePick.kind(false, false, "Adreno (TM) 22", "QUALCOMM"))
        assertEquals(Kind.RG_DDS, GpuProfilePick.kind(false, false, "Adreno (TM) 22", "QUALCOMM", rgDds = true))
        // whatever the other reads say
        assertEquals(Kind.RG_DDS, GpuProfilePick.kind(true, true, null, null, rgDds = true))
        // the default is off: every call before keeps its answer
        assertEquals(Kind.ADRENO_7XX_SYSTEM, GpuProfilePick.kind(false, false, "Adreno (TM) 722", "Moorechip"))
    }

    @Test fun theLauncherGivesTheRgDdsTurnipV32AtItsOwnSize() {
        assertEquals("1200x720", RgDds.SCREEN_SIZE)
        assertTrue("GpuProfile(ADRENO_8XX_DRIVER, RgDds.TU_DEBUG, RgDds.SCREEN_SIZE, RG_DDS_LABEL, RgDds.EDITION)" in launcher)
        assertEquals("noconform,sysmem", RgDds.TU_DEBUG)
        assertTrue("private const val RG_DDS_LABEL = \"RG DDS\"" in launcher)
        // the generic profile's cautious extras (test driver row, 540p step, 30 fps default, perf lines) apply to it too
        assertTrue("val generic: Boolean get() = label == GENERIC_LABEL || label == RG_DDS_LABEL" in launcher)
        // the RG DDS is looked at first in the profile pick
        val pick = launcher.substringAfter("private fun profileFor(context: Context): GpuProfile {")
        assertTrue(pick.indexOf("RgDds.isRgDdsNow()") < pick.indexOf("isAdreno8xxDevice(context)"))
    }

    @Test fun theTopScreensExactShape() {
        assertEquals("1200x720", RgDds.exactPanel(1200, 720))
        assertEquals("1200x720", RgDds.exactPanel(720, 1200))   // portrait-reported panel
        assertEquals("1800x1080", RgDds.exactPanel(1800, 1080))
        // the 5:3 shape is off the 16:10 bucket by more than the tap tolerance: why the exact panel is needed
        assertEquals("1280x800", PanelFit.fit("1200x720", "1280x800"))
        assertEquals("1200x720", PanelFit.fit("1200x720", RgDds.exactPanel(1200, 720)))
        // not 5:3 (the 4:3 bottom screen, a 16:9 panel) or not a size: no exact panel
        assertNull(RgDds.exactPanel(960, 720))
        assertNull(RgDds.exactPanel(1920, 1080))
        assertNull(RgDds.exactPanel(0, 720))
    }

    @Test fun renderSizeFollowsTheTopScreensShapeAndNeverExceedsItsLines() {
        assertEquals("1200x720", RgDds.renderScreen(720, "1200x720"))
        assertEquals("900x540", RgDds.renderScreen(540, "1200x720"))
        // 900p / 1080p would only cost GPU time on a 720-line screen
        assertEquals("1200x720", RgDds.renderScreen(900, "1200x720"))
        assertEquals("1200x720", RgDds.renderScreen(1080, "1200x720"))
        // Swap screens: the game on the 4:3 bottom screen
        assertEquals("960x720", RgDds.renderScreen(720, "1280x960"))
        // no panel: the general rule
        assertEquals(PanelFit.renderScreen(720, null), RgDds.renderScreen(720, null))
        assertTrue("RgDds.renderScreen(lines, panel) else PanelFit.renderScreen(lines, panel)" in launcher)
    }
}
