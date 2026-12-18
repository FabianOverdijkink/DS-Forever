package com.jrees.wowcompanion

import com.jrees.wowcompanion.fork.DesignScaleFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignScaleFrameTest {
    @Test fun theRgDdsBottomScreenGetsTheThorsHeight() {
        val (w, h, k) = DesignScaleFrame.virtualFor(960, 720)
        assertEquals(1440, w); assertEquals(1080, h); assertEquals(720f / 1080f, k, 1e-4f)
    }

    @Test fun theThorAndBiggerAreUntouched() {
        assertEquals(Triple(1240, 1080, 1f), DesignScaleFrame.virtualFor(1240, 1080))
        assertEquals(Triple(1920, 1080, 1f), DesignScaleFrame.virtualFor(1920, 1080))
        assertEquals(Triple(0, 0, 1f), DesignScaleFrame.virtualFor(0, 0))
    }

    @Test fun aNarrowScreenKeepsTheThorsWidth() {
        val (w, h, _) = DesignScaleFrame.virtualFor(720, 960)
        assertEquals(1240, w); assertTrue(h >= 1080)
    }

    @Test fun onlyTheRgDdsTakesIt() {
        assertTrue(DesignScaleFrame.isRgDds("QUALCOMM", "RG DDS"))
        assertTrue(DesignScaleFrame.isRgDds("Anbernic", "RG-DDS Pro"))
        assertFalse(DesignScaleFrame.isRgDds("AYN", "Thor"))
        assertFalse(DesignScaleFrame.isRgDds("Retroid", "Retroid Pocket Duo"))
    }
}
