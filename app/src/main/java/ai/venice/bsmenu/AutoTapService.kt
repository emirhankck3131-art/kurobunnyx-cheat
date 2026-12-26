package ai.venice.bsmenu

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

class AutoTapService : AccessibilityService() {

    companion object { @Volatile var instance: AutoTapService? = null }

    private val ui = Handler(Looper.getMainLooper())
    private class Job(val path: Path, val ms: Long) { var tries = 0 }

    private val queue = ArrayDeque<Job>()
    private var inFlight = false
    private var lastEnd = 0L

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { instance = null; super.onDestroy() }

    fun tap(x: Float, y: Float, ms: Long = 35L) {
        enqueue(Path().apply { moveTo(x, y) }, ms)
    }

    fun swipe(points: List<Pair<Float, Float>>, ms: Long) {
        if (points.size < 2) return
        val p = Path().apply { moveTo(points[0].first, points[0].second) }
        for (i in 1 until points.size) p.lineTo(points[i].first, points[i].second)
        enqueue(p, ms)
    }

    private fun enqueue(path: Path, ms: Long) {
        if (queue.size >= 6) queue.removeFirst()
        queue.addLast(Job(path, ms.coerceIn(20, 2000)))
        pump()
    }

    private fun pump() {
        if (inFlight || queue.isEmpty()) return
        val gap = lastEnd + 28 - SystemClock.uptimeMillis()
        if (gap > 0) { ui.postDelayed({ pump() }, gap); return }
        val job = queue.removeFirst()
        inFlight = true
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(job.path, 0, job.ms))
            .build()
        val sent = runCatching {
            dispatchGesture(g, object : GestureResultCallback() {
                override fun onCompleted(d: GestureDescription?) = finish()
                override fun onCancelled(d: GestureDescription?) {
                    if (job.tries++ < 3) queue.addFirst(job)
                    finish()
                }
            }, null)
        }.getOrDefault(false)
        if (!sent) {
            if (job.tries++ < 3) queue.addFirst(job)
            inFlight = false
            ui.postDelayed({ pump() }, 50)
        }
    }

    private fun finish() {
        inFlight = false
        lastEnd = SystemClock.uptimeMillis()
        pump()
    }
}