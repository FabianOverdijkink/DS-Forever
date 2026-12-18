package app.gamenative.ui.screen.wow

import android.os.Build
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * THE ANBERNIC RG DDS (Snapdragon G2 Gen 2 / Adreno A22, 8 or 12 GB, a 1200 x 720 top screen and a 960 x 720 bottom screen, Android 16).
 *
 * Why it needs its own profile:
 * - its GPU is not a numbered Adreno 7xx/8xx: its renderer reads "Adreno (TM) 22", which has no three-digit model, so the pick fell
 *   through to the Thor's Adreno 740 profile ([GpuProfilePick.kind]): the Thor's own Turnip build, which is not known to drive this chip;
 * - its top screen is 5:3. The container's default shape for a panel under 1.7 is 16:10 ([PanelFit.defaultFor]), 4 % off a 5:3 panel,
 *   more than [PanelFit.TOLERANCE], so taps would be refused and the picture stretched.
 *
 * The RG DDS therefore takes the phone's own (vendor) Vulkan driver, as the generic Adreno 7xx profile does, and the top screen's exact
 * shape. The Build words, renderer and panel sizes were read off a retail unit ([isRgDds]); the game itself is not yet tested on it.
 *
 * Pure, apart from [isRgDdsNow], so a JVM test covers it.
 */
internal object RgDds {
    /** the top screen's native size */
    const val TOP_WIDTH = 1200
    const val TOP_HEIGHT = 720

    /** the container's default size: the top screen's own pixels, 1:1 */
    const val SCREEN_SIZE = "${TOP_WIDTH}x$TOP_HEIGHT"

    /** the report's words */
    const val EDITION = "Anbernic RG DDS: Snapdragon G2 Gen 2 (SG6275P) / Adreno 22, Turnip V32 (sysmem)"
    /**
     * TU_DEBUG for the RG DDS's Turnip: sysmem, as DroidDeck runs the Adreno 722 family and as the Retroid Pocket Duo's 722 needed it
     * (2026-12-18: the phone's own Vulkan driver hung the GPU at WoW's login screen, gx.log "Device Removed Reason: GPU Hung")
     */
    const val TU_DEBUG = "noconform,sysmem"

    /** "RG DDS", "RG-DDS", "rg_dds", "RGDDS" -> "RGDDS" */
    private fun squash(s: String?): String = s.orEmpty().uppercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    /**
     * the RG DDS by Build's words. Read off a retail unit over ADB (2026-12-18, Android 16): ro.product.manufacturer "QUALCOMM", brand
     * "qti", model "RG DDS", device / product "pineapple", SoC "SG6275P", GL renderer "Adreno (TM) 22", display 0 720 x 1200 (portrait
     * mode, landscape in use), display 2 720 x 960, MemTotal 11594028 kB (the 12 GB model). The maker is Qualcomm's reference name, not
     * Anbernic's, so the model alone decides: exactly "RG DDS" (spaces / dashes / underscores ignored), whatever the maker. A firmware
     * that does say Anbernic is also taken with "RG DDS" anywhere in the model, the device or the product name. Never another Anbernic
     * (the RG DS, the RG 557 ...).
     */
    fun isRgDds(manufacturer: String?, model: String?, device: String? = null, product: String? = null): Boolean {
        if (squash(model) == "RGDDS") return true
        if (!squash(manufacturer).contains("ANBERNIC")) return false
        return listOf(model, device, product).any { squash(it).contains("RGDDS") }
    }

    /** this device */
    fun isRgDdsNow(): Boolean =
        runCatching { isRgDds(Build.MANUFACTURER, Build.MODEL, Build.DEVICE, Build.PRODUCT) }.getOrDefault(false)

    /**
     * the panel the container's shape follows on the RG DDS: display 0's own physical size ([w] x [h], landscape) when it is the 5:3 top
     * screen, else null (the caller keeps [PanelFit]'s bucketed default)
     */
    fun exactPanel(w: Int, h: Int): String? {
        if (w <= 0 || h <= 0) return null
        val long = maxOf(w, h)
        val short = minOf(w, h)
        val ratio = long.toFloat() / short
        return if (abs(ratio - TOP_WIDTH.toFloat() / TOP_HEIGHT) <= PanelFit.TOLERANCE) "${long}x$short" else null
    }

    /**
     * Render size on the RG DDS (Settings > Performance): [lines] tall at the [panel]'s own shape, never taller than the panel (the top
     * screen has 720 lines: 1080p or 900p would only cost GPU time for nothing). 720 -> "1200x720", 540 -> "900x540". A [panel] that is
     * not a size: [PanelFit.renderScreen]'s answer.
     */
    fun renderScreen(lines: Int, panel: String?): String {
        val ratio = PanelFit.ratio(panel) ?: return PanelFit.renderScreen(lines, panel)
        val panelLines = panel!!.lowercase(Locale.ROOT).split("x").mapNotNull { it.trim().toIntOrNull() }.minOrNull()
            ?: return PanelFit.renderScreen(lines, panel)
        val h = lines.coerceIn(1, panelLines)
        // even width: the X surface and the video encoders want even sizes
        val w = ((h * ratio) / 2f).roundToInt() * 2
        return "${w}x$h"
    }
}
