package com.jrees.wowcompanion.fork

import android.content.Context
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import java.util.Locale

/**
 * THE BOTTOM SCREEN AT THE THOR'S SIZE, SCALED (the Anbernic RG DDS, 2026-12-18: its 960 x 720 bottom screen cut DS Forever's pages,
 * the "Try the new tap-to-cast bar?" card's buttons under the screen's foot). DS Forever's bottom screen is drawn in the Thor's pixels
 * (1240 x 1080) and only some pieces scale themselves. This frame gives its one child a virtual screen of at least 1240 x 1080 at the
 * real screen's shape ([virtualFor]: 960 x 720 -> 1440 x 1080) and draws it scaled down to the real one; a finger is mapped back by
 * Android's own child transform (ViewGroup takes a child's scale into account for touch and for getLocationOnScreen).
 *
 * Only where [wanted] (the RG DDS for now): every other device keeps the window exactly as before.
 */
class DesignScaleFrame(c: Context) : FrameLayout(c) {
    private var k = 1f

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        val (vw, vh, scale) = virtualFor(w, h)
        k = scale
        val child = getChildAt(0) ?: return
        child.measure(MeasureSpec.makeMeasureSpec(vw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(vh, MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val child = getChildAt(0) ?: return
        child.layout(0, 0, child.measuredWidth, child.measuredHeight)
        child.pivotX = 0f; child.pivotY = 0f
        child.scaleX = k; child.scaleY = k
    }

    companion object {
        const val REF_W = 1240
        const val REF_H = 1080

        /**
         * pure: the child's virtual size and its scale on a real screen [w] x [h]: at least the Thor's 1240 x 1080, the real screen's
         * shape (k = min(w / 1240, h / 1080)); a screen as big as the Thor's or bigger, or one not measured yet: itself at 1
         */
        fun virtualFor(w: Int, h: Int): Triple<Int, Int, Float> {
            if (w <= 0 || h <= 0) return Triple(w, h, 1f)
            val k = minOf(w / REF_W.toFloat(), h / REF_H.toFloat())
            if (k >= 1f) return Triple(w, h, 1f)
            return Triple(Math.round(w / k), Math.round(h / k), k)
        }

        /** pure: the RG DDS by its Build words (its maker says QUALCOMM; the model is "RG DDS"), as the launcher's RgDds */
        fun isRgDds(manufacturer: String?, model: String?): Boolean {
            fun squash(s: String?) = s.orEmpty().uppercase(Locale.ROOT).filter { it.isLetterOrDigit() }
            return squash(model) == "RGDDS" || (squash(manufacturer).contains("ANBERNIC") && squash(model).contains("RGDDS"))
        }

        /** this device takes the frame */
        val wanted: Boolean by lazy { runCatching { isRgDds(Build.MANUFACTURER, Build.MODEL) }.getOrDefault(false) }

        /** [v] in the frame where [wanted], else [v] itself */
        fun wrap(c: Context, v: View): View = if (!wanted) v else DesignScaleFrame(c).apply {
            (v.parent as? android.view.ViewGroup)?.removeView(v)
            addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
    }
}
