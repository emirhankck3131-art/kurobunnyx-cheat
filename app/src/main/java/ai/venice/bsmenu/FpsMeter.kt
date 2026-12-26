package ai.venice.bsmenu

import android.view.Choreographer
import android.widget.TextView

class FpsMeter(private val tv: TextView) : Choreographer.FrameCallback {
    private var frames = 0
    private var last = 0L
    @Volatile private var on = false

    fun start() {
        if (on) return
        on = true; frames = 0; last = System.nanoTime()
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        on = false
        Choreographer.getInstance().removeFrameCallback(this)
        tv.text = "-- fps"
    }

    override fun doFrame(t: Long) {
        if (!on) return
        frames++
        if (t - last >= 500_000_000L) {
            tv.text = "${frames * 1_000_000_000L / (t - last)} fps"
            frames = 0; last = t
        }
        Choreographer.getInstance().postFrameCallback(this)
    }
}