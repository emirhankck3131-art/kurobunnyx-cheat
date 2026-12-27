package ai.venice.bsmenu

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlin.math.abs

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private var fab: View? = null
    private var panel: View? = null
    private var calib: View? = null
    private var fps: FpsMeter? = null

    private val tag = "OverlayService"
    private val ACC = Color.parseColor("#00FFA0")
    private val DIM = Color.parseColor("#8FA3B0")
    private val CARD = Color.parseColor("#F20B1016")
    private val EDGE = Color.parseColor("#2A3A46")
    private val RED = Color.parseColor("#FF5252")

    private val STEPS = listOf(
        "atk" to "SALDIRI butonu",
        "sup" to "SUPER butonu",
        "joy" to "JOYSTICK merkezi",
        "farmA" to "Sonuc ekrani: Play Again",
        "farmB" to "Ana ekran: Play / Savas"
    )

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        Macros.init(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startFg()
        addFab()
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (fab == null) {
            runCatching { addFab() }
        }
        return START_STICKY
    }

    private fun startFg() {
        val ch = "${packageName}.fg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(ch, "Menu", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val n = NotificationCompat.Builder(this, ch)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("KURO MENU calisiyor")
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1, n)
            }
        } catch (e: Exception) {
            Log.e(tag, "Foreground servis baslatilamadi", e)
            startForeground(1, n)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    private fun lp(w: Int, h: Int, flags: Int): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(w, h, type, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
        }
    }

    private fun screen(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val m = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }
    }

    private fun rounded(fill: Int, edge: Int, radius: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke > 0) setStroke(dp(stroke), edge)
        }

    private fun btnBg() = rounded(Color.parseColor("#14242E"), ACC, 8, 1)

    private fun fabBg() = rounded(Color.parseColor("#E60B1016"), ACC, 28, 2)

    private fun safeRemoveView(view: View?) {
        if (view == null) return
        try {
            if (view.isAttachedToWindow || view.parent != null) {
                wm.removeViewImmediate(view)
            }
        } catch (e: Exception) {
            try {
                wm.removeView(view)
            } catch (_: Exception) {
            }
        }
    }

    private fun addFab() {
        safeRemoveView(fab)
        val v = TextView(this).apply {
            text = "K"
            setTextColor(ACC)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = fabBg()
        }
        val p = lp(dp(56), dp(56), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        p.x = dp(20)
        p.y = dp(120)

        var startX = 0f
        var startY = 0f
        var offsetX = 0
        var offsetY = 0
        var moved = false

        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.rawX
                    startY = e.rawY
                    offsetX = p.x - e.rawX.toInt()
                    offsetY = p.y - e.rawY.toInt()
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - startX) > dp(6) || abs(e.rawY - startY) > dp(6)) {
                        moved = true
                    }
                    val (sw, sh) = screen()
                    p.x = (e.rawX.toInt() + offsetX).coerceIn(0, maxOf(0, sw - dp(56)))
                    p.y = (e.rawY.toInt() + offsetY).coerceIn(0, maxOf(0, sh - dp(56)))
                    runCatching { wm.updateViewLayout(view, p) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        view.performClick()
                    }
                    true
                }
                else -> false
            }
        }
        v.setOnClickListener { togglePanel() }
        fab = v
        wm.addView(v, p)
    }

    private fun togglePanel() {
        val ex = panel
        if (ex != null) {
            safeRemoveView(ex)
            panel = null
            return
        }
        try {
            buildPanel()
        } catch (e: Exception) {
            Log.e(tag, "Panel acilirken hata olustu", e)
            safeRemoveView(panel)
            panel = null
            Toast.makeText(this, "Panel hatasi: ${e.localizedMessage ?: e.javaClass.simpleName}", Toast.LENGTH_LONG).show()
        }
    }

    private fun label(parent: LinearLayout, text: String, color: Int, size: Float, bold: Boolean) {
        val t = TextView(this).apply {
            this.text = text
            setTextColor(color)
            textSize = size
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(8), 0, dp(2))
        }
        parent.addView(
            t,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun switchRow(parent: LinearLayout, text: String, key: String, change: (Boolean) -> Unit) {
        val s = Switch(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(Color.WHITE)
            isChecked = runCatching { Macros.isOn(key) }.getOrDefault(false)
            setOnCheckedChangeListener { _, b -> runCatching { change(b) } }
        }
        parent.addView(
            s,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(2)
            }
        )
    }

    private fun seekRow(parent: LinearLayout, name: String, key: String, def: Float, max: Int) {
        val lab = TextView(this).apply {
            setTextColor(DIM)
            textSize = 11f
        }
        parent.addView(
            lab,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val initial = runCatching { prefs.f(key, def).toInt() }.getOrDefault(def.toInt()).coerceIn(0, max)
        lab.text = "$name: $initial"

        val sb = SeekBar(this).apply {
            this.max = max
            progress = initial
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, x: Int, fromUser: Boolean) {
                    if (fromUser) {
                        runCatching { prefs.set(key, x.toFloat()) }
                        lab.text = "$name: $x"
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        parent.addView(
            sb,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(4)
            }
        )
    }

    private fun smallButton(parent: LinearLayout, text: String, onClick: () -> Unit): Button {
        val b = Button(this).apply {
            this.text = text
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = btnBg()
            setPadding(dp(4), 0, dp(4), 0)
            setOnClickListener { runCatching { onClick() } }
        }
        parent.addView(
            b,
            LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
        )
        return b
    }

    private fun wideButton(parent: LinearLayout, text: String, color: Int, onClick: () -> Unit) {
        val b = Button(this).apply {
            this.text = text
            textSize = 12f
            isAllCaps = false
            setTextColor(color)
            background = btnBg()
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { runCatching { onClick() } }
        }
        parent.addView(
            b,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
        )
    }

    private fun buildPanel() {
        safeRemoveView(panel)
        panel = null

        val (sw, sh) = screen()
        val width = minOf(dp(268), maxOf(dp(200), sw - dp(32)))
        val maxHeight = maxOf(dp(240), sh - dp(150))
        val height = minOf(maxHeight, dp(430))

        val scroller = ScrollView(this).apply {
            background = rounded(CARD, EDGE, 16, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroller.addView(
            root,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = TextView(this).apply {
            text = "K"
            setTextColor(ACC)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
        }
        val title = TextView(this).apply {
            text = "KURO MENU"
            setTextColor(ACC)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, 0, 0)
        }
        val close = Button(this).apply {
            text = "X"
            textSize = 12f
            isAllCaps = false
            setTextColor(ACC)
            background = btnBg()
            setPadding(0, 0, 0, 0)
            setOnClickListener { togglePanel() }
        }
        header.addView(logo)
        header.addView(
            title,
            LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        )
        header.addView(close, LinearLayout.LayoutParams(dp(44), dp(34)))
        root.addView(
            header,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        label(root, "PERFORMANS", ACC, 11f, true)
        val fpsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val fpsTv = TextView(this).apply {
            text = "-- fps"
            setTextColor(ACC)
            textSize = 13f
        }
        val meter = FpsMeter(fpsTv)
        fps = meter
        val fpsSw = Switch(this).apply {
            text = "FPS sayaci"
            textSize = 13f
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, on ->
                runCatching { if (on) meter.start() else meter.stop() }
            }
        }
        fpsRow.addView(
            fpsSw,
            LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        )
        fpsRow.addView(fpsTv)
        root.addView(
            fpsRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        label(root, "AIMBOT", ACC, 11f, true)
        switchRow(root, "Aimbot (sweep lock)", "aim") { on ->
            if (on) Macros.startAim() else Macros.stop("aim")
        }
        val aimPresets = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        smallButton(aimPresets, "Keskin") { Macros.preset("sniper") }
        smallButton(aimPresets, "Orta") { Macros.preset("mid") }
        smallButton(aimPresets, "Yakin") { Macros.preset("melee") }
        root.addView(
            aimPresets,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        seekRow(root, "Koni", "aimCone", 12f, 90)
        seekRow(root, "Uzunluk", "aimLen", 10f, 20)
        seekRow(root, "Atis araligi", "aimInterval", 380f, 900)
        seekRow(root, "Lead", "aimLead", 0f, 45)

        label(root, "DODGE", ACC, 11f, true)
        switchRow(root, "Dodge (juke)", "dodge") { on ->
            if (on) Macros.startDodge() else Macros.stop("dodge")
        }
        val dodgePresets = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        smallButton(dodgePresets, "Yumusak") { Macros.preset("soft") }
        smallButton(dodgePresets, "Sert") { Macros.preset("hard") }
        root.addView(
            dodgePresets,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        seekRow(root, "Genlik", "dodgeAmp", 11f, 25)
        seekRow(root, "Aralik", "dodgeInterval", 130f, 300)

        label(root, "KILL AURA", ACC, 11f, true)
        switchRow(root, "Kill aura", "aura") { on ->
            if (on) Macros.startAura() else Macros.stop("aura")
        }
        seekRow(root, "Yaricap", "auraRadius", 9f, 30)

        label(root, "ARACLAR", ACC, 11f, true)
        val calibTv = TextView(this).apply {
            text = if (runCatching { prefs.has("atk") }.getOrDefault(false)) {
                "Kalibrasyon: yapildi"
            } else {
                "Kalibrasyon: yapilmadi"
            }
            setTextColor(DIM)
            textSize = 11f
        }
        root.addView(
            calibTv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        wideButton(root, "Kalibrasyonu baslat", Color.WHITE) { startCalibration(calibTv) }

        val testRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        smallButton(testRow, "Atis") { testTap("atk") }
        smallButton(testRow, "Super") { testTap("sup") }
        smallButton(testRow, "Joystick") { testTap("joy") }
        root.addView(
            testRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        wideButton(root, "Hepsini durdur", RED) { Macros.stopAll() }
        wideButton(root, "KAPAT", ACC) { togglePanel() }

        val p = lp(width, height, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        p.x = dp(20).coerceIn(0, maxOf(0, sw - width))
        p.y = dp(80).coerceIn(0, maxOf(0, sh - height))

        var hx = 0
        var hy = 0
        header.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    hx = p.x - e.rawX.toInt()
                    hy = p.y - e.rawY.toInt()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val (curW, curH) = screen()
                    p.x = (e.rawX.toInt() + hx).coerceIn(0, maxOf(0, curW - width))
                    p.y = (e.rawY.toInt() + hy).coerceIn(0, maxOf(0, curH - height))
                    runCatching { wm.updateViewLayout(scroller, p) }
                    true
                }
                else -> false
            }
        }

        panel = scroller
        wm.addView(scroller, p)
    }

    private fun testTap(key: String) {
        val svc = AutoTapService.instance
        if (svc == null) {
            Toast.makeText(this, "Erisilebilirlik servisi kapali", Toast.LENGTH_SHORT).show()
            return
        }
        if (!prefs.has(key)) {
            Toast.makeText(this, "Once kalibrasyon yap", Toast.LENGTH_SHORT).show()
            return
        }
        val (w, h) = screen()
        val pt = prefs.point(key, 0.5f, 0.5f, w, h)
        svc.tap(pt.x.toFloat(), pt.y.toFloat())
    }

    private fun startCalibration(tvStatus: TextView) {
        val old = calib
        if (old != null) {
            safeRemoveView(old)
            calib = null
            return
        }
        var i = 0
        val labelTv = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(dp(40), dp(40), dp(40), dp(40))
            text = "1/${STEPS.size} - ${STEPS[0].second} uzerine dokun"
        }
        val catcher = object : View(this) {
            override fun onTouchEvent(e: MotionEvent): Boolean {
                if (e.actionMasked != MotionEvent.ACTION_UP) return true
                val (w, h) = screen()
                if (w > 0 && h > 0 && i < STEPS.size) {
                    prefs.save(STEPS[i].first, e.rawX / w, e.rawY / h)
            