package com.jrees.wowcompanion

import com.jrees.wowcompanion.stream.SignInBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** the bottom screen's sign-in keyboard on a smaller screen (RG DDS 960 x 720), the Thor's 1240 x 1080 unchanged */
class SignInBoardFitTest {
    @Test fun theThorKeepsItsBoardAndTabs() {
        assertEquals(780, SignInBoard.boardFor(1080))
        assertEquals(260f to 350f, SignInBoard.tabsFor(1240f))
    }

    @Test fun theRgDdsBoardFitsUnderTheHead() {
        val h = SignInBoard.boardFor(720)
        assertEquals(540, h)
        assertTrue("the board runs into the head", 720 - h >= 116)
    }

    @Test fun theRgDdsTabsClearClose() {
        val (x, w) = SignInBoard.tabsFor(960f)
        val closeLeft = 960f - 40f - 160f
        assertTrue("the second tab runs under Close", x + w * 2f + 20f <= closeLeft - 20f)
        assertTrue(x >= 40f)
    }

    @Test fun anUnknownHeightIsTheThors() = assertEquals(780, SignInBoard.boardFor(0))
}
