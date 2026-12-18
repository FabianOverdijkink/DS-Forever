package com.jrees.wowcompanion.stream

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.jrees.wowcompanion.ChatKeyboard
import com.jrees.wowcompanion.GameTyping
import com.jrees.wowcompanion.InputSink
import com.jrees.wowcompanion.TapSink
import com.jrees.wowcompanion.TrackpadView
import com.jrees.wowcompanion.Theme
import com.jrees.wowcompanion.UiKit

/** Battle.net's sign-in form on the PC's screen (Desktop's BnetForm): [email] null = the account is remembered; points are shares (x, y) */
data class BnetFormAt(val email: Pair<Float, Float>?, val password: Pair<Float, Float>, val button: Pair<Float, Float>)

/**
 * SIGNING IN TO THE PC'S BATTLE.NET WITH THE SAVED LOGIN (the user's ruling 2026-10-30: "why on earth cant we just use the encrypted
 * credentials that the user saves?"; replaces 2026-10-28). ONE attempt: nothing saved -> the bottom screen's form once; Desktop asked
 * whether its sign-in window is in front and where the form is; the login typed into it through the stream. An old Desktop, a form it
 * does not know, a Thor that cannot type the login, or no sign-in after [TYPED_MS]: MANUAL, Battle.net's window and the keyboard. So a
 * wrong password is tried once, and a verify step or an authenticator code lands with the player. Pure: StreamTop gives it the world.
 */
class StreamSignIn(
    private val hasLogin: () -> Boolean,
    private val formOpen: () -> Boolean,
    private val openForm: () -> Unit,
    private val ask: () -> Unit,
    private val type: (BnetFormAt) -> Unit,
    private val now: () -> Long,
) {
    enum class Phase { IDLE, FORM, ASKING, TYPED, MANUAL }

    var phase = Phase.IDLE; private set
    private var since = 0L

    /** the curtain stays down over Battle.net: this is doing the sign-in (or the bottom's form asks for the login) */
    val working get() = phase == Phase.FORM || phase == Phase.ASKING || phase == Phase.TYPED

    private fun go(p: Phase) { phase = p; since = now() }

    /** on every word from Desktop and each second while [working]; [needed] = the stream is up and Battle.net is signed out */
    fun tick(needed: Boolean) {
        if (!needed) { phase = Phase.IDLE; return }
        val waited = now() - since
        when (phase) {
            Phase.IDLE -> if (hasLogin()) { go(Phase.ASKING); ask() } else { go(Phase.FORM); openForm() }
            Phase.FORM -> if (hasLogin()) { go(Phase.ASKING); ask() } else if (waited > FORM_GRACE_MS && !formOpen()) go(Phase.MANUAL)
            Phase.ASKING -> if (waited > ASK_MS) go(Phase.MANUAL)
            Phase.TYPED -> if (waited > TYPED_MS) go(Phase.MANUAL)
            Phase.MANUAL -> {}
        }
    }

    /** Desktop's answer: [form] null = not safe to type */
    fun answer(form: BnetFormAt?) {
        if (phase != Phase.ASKING) return
        if (form == null) { go(Phase.MANUAL); return }
        go(Phase.TYPED); type(form)
    }

    /** the typing could not start */
    fun failed() { if (phase == Phase.TYPED) go(Phase.MANUAL) }

    companion object {
        const val FORM_GRACE_MS = 3_000L
        const val ASK_MS = 5_000L
        const val TYPED_MS = 20_000L
    }
}

/** the controller over the sign-in keyboard: Android's keys and hat / trigger edges -> the keyboard's button names */
class SignInPad {
    private var hat = ""; private var lt = false; private var rt = false

    fun name(code: Int): String? = when (code) {
        KeyEvent.KEYCODE_DPAD_UP -> "PADDUP"; KeyEvent.KEYCODE_DPAD_DOWN -> "PADDDOWN"
        KeyEvent.KEYCODE_DPAD_LEFT -> "PADDLEFT"; KeyEvent.KEYCODE_DPAD_RIGHT -> "PADDRIGHT"
        KeyEvent.KEYCODE_BUTTON_A -> "PAD1"; KeyEvent.KEYCODE_BUTTON_B -> "PAD2"
        KeyEvent.KEYCODE_BUTTON_X -> "PAD3"; KeyEvent.KEYCODE_BUTTON_Y -> "PAD4"
        KeyEvent.KEYCODE_BUTTON_L1 -> "PADLSHOULDER"; KeyEvent.KEYCODE_BUTTON_R1 -> "PADRSHOULDER"
        KeyEvent.KEYCODE_BUTTON_L2 -> "PADLTRIGGER"; KeyEvent.KEYCODE_BUTTON_R2 -> "PADRTRIGGER"
        KeyEvent.KEYCODE_BUTTON_START -> "PADFORWARD"
        else -> null
    }

    /** what newly went down */
    fun axes(hx: Float, hy: Float, l: Float, r: Float): List<String> {
        val out = ArrayList<String>()
        val h = when { hx < -0.5f -> "PADDLEFT"; hx > 0.5f -> "PADDRIGHT"; hy < -0.5f -> "PADDUP"; hy > 0.5f -> "PADDDOWN"; else -> "" }
        if (h != hat && h.isNotEmpty()) out += h
        hat = h
        val nl = if (lt) l > 0.30f else l > 0.35f
        val nr = if (rt) r > 0.30f else r > 0.35f
        if (nl && !lt) out += "PADLTRIGGER"
        if (nr && !rt) out += "PADRTRIGGER"
        lt = nl; rt = nr
        return out
    }
}

/**
 * THE BOTTOM SCREEN WHILE BATTLE.NET NEEDS THE PLAYER (the user, 2026-10-30: "I need the keyboard on the bottom screen to sign in to
 * Battle.net"): Chat's keyboard, every key straight to the focused box on the PC. What is typed may be a password: NOTHING of it is kept
 * here, the keyboard writes onto a one-character stand-in ([HELD]) and each change goes out as one key; only a count of dots shows.
 * X / the Tab key = next box, Start / the Enter key = Enter. It goes by itself when Battle.net is done.
 *
 * Tabs at the top (the user, 2026-10-30: "when the keyboard is open give me a toggle at the top to like swap to track pad mode"): Keyboard
 * and Trackpad, a finger or LB / RB. Close or B = [onClose]. The waiting screen's Keyboard button opens it too.
 */
class SignInBoard(c: Context, private val onClose: () -> Unit) : FrameLayout(c) {
    private var count = 0
    private var tab = 0                       // 0 KEYBOARD, 1 TRACKPAD
    private val dots = Dots(c)
    private val head = Head(c)
    private val pad = TrackpadView(c)
    private val kb = ChatKeyboard(c, signIn = true).apply {
        sendWord = "Enter"; swapWord = "Tab"; fillHeight = BOARD_H
        text = { HELD }
        onText = { new ->
            // issues #160 / #180 / #174 / #190: a local game took only letters, digits and space here (GameTyping.allowed), so an
            // email's '@' and '.' never reached it. Now a local game takes printable ASCII (GameTyping.signInSends); the stream any character
            when (val op = GameTyping.signInOp(HELD, new, toPc())) {
                GameTyping.SignInOp.Back -> { InputSink.signInBack(); count = (count - 1).coerceAtLeast(0) }
                is GameTyping.SignInOp.Send -> { InputSink.signInChar(op.c); count++; if (InputSink.charKey(op.c)?.second == true) shifted = true }
                GameTyping.SignInOp.Drop -> dropped++
            }
            dots.invalidate()
        }
        onSend = { InputSink.gameEnter(); clear() }
        onSwap = { tab() }
    }

    init {
        setBackgroundColor(Theme.ink)
        isClickable = true
        addView(dots, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(kb, LayoutParams(LayoutParams.MATCH_PARENT, BOARD_H, Gravity.BOTTOM))
        addView(pad, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { topMargin = HEAD_H })
        addView(head, LayoutParams(LayoutParams.MATCH_PARENT, HEAD_H))
        kb.open()
        show(0)
    }

    /** the board's height now: the Thor's 780 where it fits, else what the screen leaves under the head and the dots' line ([boardFor]) */
    private var boardH = BOARD_H

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val h = MeasureSpec.getSize(hSpec)
        val want = boardFor(h)
        if (h > 0 && want != boardH) {
            boardH = want
            kb.fillHeight = want
            (kb.layoutParams as LayoutParams).height = want
        }
        super.onMeasure(wSpec, hSpec)
    }

    private fun show(t: Int) {
        tab = t
        dots.visibility = if (t == 0) View.VISIBLE else View.GONE
        kb.visibility = if (t == 0) View.VISIBLE else View.GONE
        pad.visibility = if (t == 1) View.VISIBLE else View.GONE
        InputSink.gamePointer(t == 1)                  // a local game hides its cursor in gamepad mode
        head.invalidate()
    }

    /** for the problem report (issue #189 "cant log in": nothing said whether this keyboard was used): never a typed character */
    private var shifted = false
    private var dropped = 0

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        com.jrees.wowcompanion.NativeLogin.logEvent("sign-in: keyboard (bottom) opened, ${if (toPc()) "stream" else "local game"}")
    }

    override fun onDetachedFromWindow() {
        InputSink.gamePointer(false)
        com.jrees.wowcompanion.NativeLogin.logEvent(GameTyping.boardClosedLine(shifted, dropped))
        super.onDetachedFromWindow()
    }

    /** Tab goes only to the stream, never a local game (the key-safety ruling) */
    private fun toPc() = (InputSink.sink as? TapSink)?.route == "stream"
    private fun clear() { count = 0; dots.invalidate() }
    private fun tab() { if (toPc()) { InputSink.signInTab(); clear() } }

    /** one controller press */
    fun press(button: String) {
        when {
            button == "PAD2" -> onClose()
            button == "PADLSHOULDER" -> show(0)
            button == "PADRSHOULDER" -> show(1)
            tab == 1 -> pad.press(button)
            button == "PAD3" -> tab()
            else -> kb.press(button)
        }
    }

    private inner class Head(c: Context) : View(c) {
        private fun tabRect(i: Int): RectF { val (x, w) = tabsFor(width.toFloat()); return RectF(x + i * (w + 20f), 18f, x + i * (w + 20f) + w, 98f) }
        private fun close() = RectF(width - 40f - CLOSE_W, 18f, width - 40f, 98f)
        override fun onDraw(g: Canvas) {
            UiKit.tab(g, tabRect(0), "Keyboard", tab == 0)
            UiKit.tab(g, tabRect(1), "Trackpad", tab == 1)
            UiKit.pad(g, "${TrackpadView.glyphSet()}_lshoulder", tabRect(0).left + 40f, tabRect(0).centerY(), 44f)
            UiKit.pad(g, "${TrackpadView.glyphSet()}_rshoulder", tabRect(1).right - 40f, tabRect(1).centerY(), 44f)
            UiKit.button(g, close(), "Close")
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_UP) when {
                close().contains(e.x, e.y) -> onClose()
                tabRect(0).contains(e.x, e.y) -> show(0)
                tabRect(1).contains(e.x, e.y) -> show(1)
            }
            return true
        }
    }

    private inner class Dots(c: Context) : View(c) {
        override fun onDraw(g: Canvas) {
            if (count == 0) return
            val p = UiKit.bodyPaint(44f, Theme.gold).apply { textAlign = Paint.Align.CENTER }
            g.drawText("•".repeat(count.coerceAtMost(32)), width / 2f, (height - boardH + HEAD_H) / 2f + 16f, p)
        }
    }

    companion object {
        private const val HELD = "x"
        private const val BOARD_H = 780
        private const val HEAD_H = 116
        private const val CLOSE_W = 160f
        /** the line the dots of what was typed take between the head and the board, at the least */
        private const val DOTS_MIN = 64

        /**
         * pure (the Anbernic RG DDS, 2026-12-18: its 960 x 720 bottom screen showed the 780 px board over the head, the number row
         * cut by the tabs): the board's height on a screen [h] tall: the Thor's 780 where it fits under the head and the dots' line,
         * else what is left there (720 -> 540). Unknown (0) = 780
         */
        internal fun boardFor(h: Int): Int = if (h <= 0) BOARD_H else minOf(BOARD_H, h - HEAD_H - DOTS_MIN).coerceAtLeast(240)

        /**
         * pure: the two tabs' left and width on a screen [w] wide: the Thor's (350 wide, centred) where they clear Close, else moved
         * left and narrowed to end 20 px before it (RG DDS 960: 40 and 340, where the centred pair ran under Close)
         */
        internal fun tabsFor(w: Float): Pair<Float, Float> {
            val closeLeft = w - 40f - CLOSE_W
            val tabW = minOf(350f, (closeLeft - 20f - 40f - 20f) / 2f).coerceAtLeast(120f)
            val x = minOf(w / 2f - 360f, closeLeft - 20f - (tabW * 2f + 20f)).coerceAtLeast(40f)
            return x to tabW
        }
    }
}
