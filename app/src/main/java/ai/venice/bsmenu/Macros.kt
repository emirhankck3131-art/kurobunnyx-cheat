package ai.venice.bsmenu

import android.content.Context
import android.graphics.Point
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

object Facing {
    @Volatile private var ax = 0.5f
    @Volatile private var ay = -0.866f
    fun set(dx: Float, dy: Float) { if (dx != 0f || dy != 0f) { ax = dx; ay = dy } }
    fun deg(): Float = Math.toDegrees(atan2(ay.toDouble(), ax.toDouble())).toFloat()
}

object Macros {

    private val hs = HashMap<String, Handler>()
    private val ids = HashMap<String, Long>()
    private var seq = 0L

    private lateinit var prefs: Prefs
    private var w = 0
    private var hgt = 0

    private val DIRS = arrayOf(
        0f to -1f, 0.707f to -0.707f, 1f to 0f, 0.707f to 0.707f,
        0f to 1f, -0.707f to 0.707f, -1f to 0f, -0.707f to -0.707f
    )

    fun init(c: Context) {
        prefs = Prefs(c)
        val m = DisplayMetrics()
        (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(m)
        w = m.widthPixels
        hgt = m.heightPixels
    }

    private fun begin(k: String): Pair<Handler, Long> {
        stop(k)
        val h = Handler(Looper.getMainLooper())
        val id = ++seq
        hs[k] = h
        ids[k] = id
        return h to id
    }

    private fun ok(k: String, id: Long) = ids[k] == id && AutoTapService.instance != null

    fun stop(k: String) {
        hs.remove(k)?.removeCallbacksAndMessages(null)
        ids.remove(k)
    }

    fun stopAll() { hs.keys.toList().forEach { stop(it) } }
    fun isOn(k: String) = hs.containsKey(k)

    private fun p(k: String, dx: Float, dy: Float): Point = prefs.point(k, dx, dy, w, hgt)

    fun startAim() {
        val (h, id) = begin("aim")
        val atk = p("atk", 0.93f, 0.87f)
        var pos = 0f
        var dir = 1

        fun tick() {
            if (!ok("aim", id)) return
            val svc = AutoTapService.instance ?: return

            val cone = prefs.f("aimCone", 12f).coerceIn(3f, 90f)
            val lenBase = prefs.f("aimLen", 10f).coerceIn(4f, 20f) / 100f * w
            val gap = prefs.f("aimInterval", 380f).coerceIn(150f, 900f).toLong()
            val lead = prefs.f("aimLead", 0f).coerceIn(0f, 45f)

            val len = lenBase * (0.75f + cone / 180f)
            val ang = Math.toRadians((Facing.deg() + lead + pos * cone).toDouble())
            val ex = atk.x + (cos(ang) * len).toFloat()
            val ey = atk.y + (sin(ang) * len).toFloat()

            svc.swipe(listOf(atk.x.toFloat() to atk.y.toFloat(), ex to ey), 55)

            val step = (5f / cone).coerceAtLeast(0.04f)
            pos += dir * step
            if (pos >= 1f) { pos = 1f; dir = -1 }
            if (pos <= -1f) { pos = -1f; dir = 1 }

            h.postDelayed({ tick() }, (gap + (-20..20).random()).coerceAtLeast(140))
        }
        tick()
    }

    fun startDodge() {
        val (h, id) = begin("dodge")
        val j = p("joy", 0.13f, 0.78f)
        var last = -1
        var same = 0
        var n = 0

        fun tick() {
            if (!ok("dodge", id)) return
            val svc = AutoTapService.instance ?: return

            val amp = prefs.f("dodgeAmp", 11f).coerceIn(4f, 25f) / 100f * w
            val base = prefs.f("dodgeInterval", 130f).coerceIn(80f, 300f).toLong()

            var idx: Int
            var guard = 0
            do { idx = (0..7).random() } while (idx == last && same < 2 && guard++ < 8)
            same = if (idx == last) same + 1 else 0
            last = idx
            n++

            val big = n % 4 == 0
            val scale = (if (big) 1.9f else 1f) * (0.75f + (0..50).random() / 100f)
            val v = DIRS[idx]
            Facing.set(v.first, v.second)

            svc.swipe(
                listOf(j.x.toFloat() to j.y.toFloat(),
                    (j.x + v.first * amp * scale) to (j.y + v.second * amp * scale)),
                if (big) 165L else 95L
            )
            h.postDelayed({ tick() },
                (base + (-35..35).random() + if (big) 120L else 0L).coerceAtLeast(70))
        }
        tick()
    }

    fun startAura() {
        val (h, id) = begin("aura")
        val atk = p("atk", 0.93f, 0.87f)
        var ang = 0.0
        fun loop() {
            if (!ok("aura", id)) return
            val svc = AutoTapService.instance ?: return
            val r = prefs.f("auraRadius", 9f).coerceIn(3f, 30f) / 100f * w
            svc.swipe(
                listOf(atk.x.toFloat() to atk.y.toFloat(),
                    (atk.x + cos(ang) * r).toFloat() to (atk.y + sin(ang) * r).toFloat()),
                60
            )
            ang += Math.PI / 3
            h.postDelayed({ loop() }, 280)
        }
        loop()
    }

    fun preset(kind: String) {
        when (kind) {
            "sniper" -> {
                prefs.set("aimCone", 6f); prefs.set("aimLen", 15f)
                prefs.set("aimInterval", 880f); prefs.set("aimLead", 0f)
            }
            "mid" -> {
                prefs.set("aimCone", 14f); prefs.set("aimLen", 10f)
                prefs.set("aimInterval", 360f); prefs.set("aimLead", 4f)
            }
            "melee" -> {
                prefs.set("aimCone", 85f); prefs.set("aimLen", 7f)
                prefs.set("aimInterval", 250f); prefs.set("aimLead", 0f)
            }
            "soft" -> {
                prefs.set("dodgeAmp", 8f); prefs.set("dodgeInterval", 175f)
            }
            "hard" -> {
                prefs.set("dodgeAmp", 17f); prefs.set("dodgeInterval", 95f)
            }
        }
    }
}