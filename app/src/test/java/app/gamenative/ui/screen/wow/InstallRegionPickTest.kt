package app.gamenative.ui.screen.wow

import org.junit.Assert.assertEquals
import org.junit.Test

/** build 1.60.1.71542 lists Wow-ARM64.exe twice (CN, and EU KR TW US): one file per path, the folder's region's */
class InstallRegionPickTest {
    private data class E(val name: String, val tags: Set<String>)

    private val cnExe = E("Wow-ARM64.exe", setOf("Windows", "arm64", "enUS", "CN"))
    private val westExe = E("Wow-ARM64.exe", setOf("Windows", "arm64", "enUS", "EU", "KR", "TW", "US"))
    private val dll = E("D3D12_ARM64/D3D12Core.dll", setOf("Windows", "arm64"))
    private val list = listOf(cnExe, dll, westExe)

    private fun pick(region: String?) = WowClientDownloader.oneForEachPath(list, { it.name }, { it.tags }, region)

    @Test fun theFoldersRegionWins() {
        assertEquals(listOf(dll, westExe), pick("us"))
        assertEquals(listOf(dll, westExe), pick("eu"))
        assertEquals(listOf(cnExe, dll), pick("cn"))
    }

    @Test fun noRegionOrAnUnknownOneNeverTakesChinas() {
        assertEquals(listOf(dll, westExe), pick(null))
        assertEquals(listOf(dll, westExe), pick("xx"))
    }

    @Test fun aPathListedOnceStaysAsItIs() {
        val one = listOf(cnExe, dll)
        assertEquals(one, WowClientDownloader.oneForEachPath(one, { it.name }, { it.tags }, "us"))
    }
}
