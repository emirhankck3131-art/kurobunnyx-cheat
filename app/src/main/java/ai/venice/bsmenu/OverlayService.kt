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

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private var fab: View? = null
    private var panel: View? = null
    private var calib: View? = null
    private var fps: FpsMeter? = null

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

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int = START_STICKY

    private fun startFg() {
        val ch = "${packageName}.fg"
        if (Build.VERSION.SDK_INT >= 26) {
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
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else
            startForeground(1, n)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun lp(w: Int, h: Int, flags: Int): WindowManager.LayoutParams {
        val p = WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags, PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START
        return p
    }

    private fun screen(): Pair<Int, Int> {
        val m = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(m)
        return m.widthPixels to m.heightPixels
    }

    private fun rounded(fill: Int, edge: Int, radius: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke > 0) setStroke(dp(stroke), edge)
        }

    private fun btnBg() = rounded(Color.parseColor("#14242E"), ACC, 8, 1)

    private fun fabBg() = rounded(Color.parseColor("#E60B1016"), ACC, 28, 2)

    private fun addFab() {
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
        var dx = 0
        var dy = 0
        v.setOnTouchListener { _: View, e: MotionEvent ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    dx = p.x - e.rawX.toInt()
                    dy = p.y - e.rawY.toInt()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = e.rawX.toInt() + dx
                    p.y = e.rawY.toInt() + dy
                    wm.updateViewLayout(v, p)
                    true
                }
                else -> false
            }
        }
        v.setOnClickListener { _: View -> togglePanel() }
        fab = v
        wm.addView(v, p)
    }

    private fun togglePanel() {
        val ex = panel
        if (ex != null) {
            wm.removeView(ex)
            panel = null
            return
        }
        runCatching { buildPanel() }
            .onFailure { Toast.makeText(this, "Panel hatasi: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    private fun label(parent: LinearLayout, text: String, color: Int, size: Float, bold: Boolean) {
        val t = TextView(this)
        t.text = text
        t.setTextColor(color)
        t.textSize = size
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        t.setPadding(0, dp(8), 0, dp(2))
        parent.addView(t)
    }

    private fun switchRow(parent: LinearLayout, text: String, key: String, change: (Boolean) -> Unit) {
        val s = Switch(this)
        s.text = text
        s.textSize = 13f
        s.setTextColor(Color.WHITE)
        s.isChecked = Macros.isOn(key)
        s.setOnCheckedChangeListener { _, b -> change(b) }
        parent.addView(s)
    }

    private fun seekRow(parent: LinearLayout, name: String, key: String, def: Float, max: Int) {
        val lab = TextView(this)
        lab.setTextColor(DIM)
        lab.textSize = 11f
        parent.addView(lab)
        val sb = SeekBar(this)
        sb.max = max
        sb.progress = prefs.f(key, def).toInt().coerceIn(0, max)
        lab.text = "$name: ${sb.progress}"
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, x: Int, fromUser: Boolean) {
                if (fromUser) {
                    prefs.set(key, x.toFloat())
                    lab.text = "$name: $x"
                }
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        parent.addView(sb)
    }

    private fun smallButton(parent: LinearLayout, text: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.textSize = 10f
        b.isAllCaps = false
        b.setTextColor(Color.WHITE)
        b.background = btnBg()
        b.setPadding(0, 0, 0, 0)
        b.setOnClickListener { onClick() }
        parent.addView(b, LinearLayout.LayoutParams(0, dp(34), 1f).apply {
            leftMargin = dp(2); rightMargin = dp(2)
        })
        return b
    }

    private fun wideButton(parent: LinearLayout, text: String, color: Int, onClick: () -> Unit) {
        val b = Button(this)
        b.text = text
        b.textSize = 12f
        b.isAllCaps = false
        b.setTextColor(color)
        b.background = btnBg()
        b.setPadding(0, 0, 0, 0)
        b.setOnClickListener { onClick() }
        parent.addView(b, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(38)
        ).apply { topMargin = dp(4); bottomMargin = dp(4) })
    }

    private fun buildPanel() {
        val (sw, sh) = screen()
        val width = dp(268)
        val height = minOf(sh - dp(150), dp(430))

        val scroller = ScrollView(this)
        scroller.background = rounded(CARD, EDGE, 16, 1)
        scroller.setPadding(dp(12), dp(12), dp(12), dp(12))

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        scroller.addView(root)

        // header
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val logo = TextView(this).apply {
            text = "K"; setTextColor(ACC); textSize = 18f; typeface = Typeface.DEFAULT_BOLD
        }
        val title = TextView(this).apply {
            text = "KURO MENU"; setTextColor(ACC); textSize = 14f
            typeface = Typeface.DEFAULT_BOLD; setPadding(dp(8), 0, 0, 0)
        }
        val close = Button(this).apply {
            text = "X"; textSize = 12f; isAllCaps = false; setTextColor(ACC)
            background = btnBg(); setPadding(0, 0, 0, 0)
            setOnClickListener { _: View -> togglePanel() }
        }
        header.addView(logo)
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(close, LinearLayout.LayoutParams(dp(44), dp(34)))
        root.addView(header)

        label(root, "PERFORMANS", ACC, 11f, true)
        val fpsRow = LinearLayout(this)
        fpsRow.orientation = LinearLayout.HORIZONTAL
        fpsRow.gravity = Gravity.CENTER_VERTICAL
        val fpsTv = TextView(this).apply {
            text = "-- fps"; setTextColor(ACC); textSize = 13f
        }
        val meter = FpsMeter(fpsTv)
        fps = meter
        val fpsSw = Switch(this).apply {
            text = "FPS sayaci"; textSize = 13f; setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, on -> if (on) meter.start() else meter.stop() }
        }
        fpsRow.addView(fpsSw, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        fpsRow.addView(fpsTv)
        root.addView(fpsRow)

        label(root, "AIMBOT", ACC, 11f, true)
        switchRow(root, "Aimbot (sweep lock)", "aim") { on ->
            if (on) { Macros.startAim() } else Macros.stop("aim")
        }
        val aimPresets = LinearLayout(this)
        aimPresets.orientation = LinearLayout.HORIZONTAL
        smallButton(aimPresets, "Keskin") { Macros.preset("sniper") }
        smallButton(aimPresets, "Orta") { Macros.preset("mid") }
        smallButton(aimPresets, "Yakin") { Macros.preset("melee") }
        root.addView(aimPresets)
        seekRow(root, "Koni", "aimCone", 12f, 90)
        seekRow(root, "Uzunluk", "aimLen", 10f, 20)
        seekRow(root, "Atis araligi", "aimInterval", 380f, 900)
        seekRow(root, "Lead", "aimLead", 0f, 45)

        label(root, "DODGE", ACC, 11f, true)
        switchRow(root, "Dodge (juke)", "dodge") { on ->
            if (on) Macros.startDodge() else Macros.stop("dodge")
        }
        val dodgePresets = LinearLayout(this)
        dodgePresets.orientation = LinearLayout.HORIZONTAL
        smallButton(dodgePresets, "Yumusak") { Macros.preset("soft") }
        smallButton(dodgePresets, "Sert") { Macros.preset("hard") }
        root.addView(dodgePresets)
        seekRow(root, "Genlik", "dodgeAmp", 11f, 25)
        seekRow(root, "Aralik", "dodgeInterval", 130f, 300)

        label(root, "KILL AURA", ACC, 11f, true)
        switchRow(root, "Kill aura", "aura") { on ->
            if (on) Macros.startAura() else Macros.stop("aura")
        }
        seekRow(root, "Yaricap", "auraRadius", 9f, 30)

        label(root, "ARACLAR", ACC, 11f, true)
        val calibTv = TextView(this).apply {
            text = if (prefs.has("atk")) "Kalibrasyon: yapildi" else "Kalibrasyon: yapilmadi"
            setTextColor(DIM); textSize = 11f
        }
        root.addView(calibTv)
        wideButton(root, "Kalibrasyonu baslat", Color.WHITE) { startCalibration(calibTv) }
        val testRow = LinearLayout(this)
        testRow.orientation = LinearLayout.HORIZONTAL
        smallButton(testRow, "Atis") { testTap("atk") }
        smallButton(testRow, "Super") { testTap("sup") }
        smallButton(testRow, "Joystick") { testTap("joy") }
        root.addView(testRow)
        wideButton(root, "Hepsini durdur", RED) { Macros.stopAll() }
        wideButton(root, "KAPAT", ACC) { togglePanel() }

        val p = lp(width, height, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        p.x = dp(20)
        p.y = dp(80)

        var hx = 0
        var hy = 0
        header.setOnTouchListener { _: View, e: MotionEvent ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    hx = p.x - e.rawX.toInt()
                    hy = p.y - e.rawY.toInt()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = (e.rawX.toInt() + hx).coerceIn(0, sw - width)
                    p.y = (e.rawY.toInt() + hy).coerceIn(0, sh - height)
                    wm.updateViewLayout(scroller, p)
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
            wm.removeView(old)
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
                if (e.action != MotionEvent.ACTION_UP) return true
                val (w, h) = screen()
                prefs.save(STEPS[i].first, e.rawX / w, e.rawY / h)
                i++
                if (i >= STEPS.size) {
                    val c = calib
                    if (c != null) wm.removeView(c)
                    calib = null
                    tvStatus.text = "Kalibrasyon: yapildi"
                    Toast.makeText(this@OverlayService, "Kalibrasyon kaydedildi", Toast.LENGTH_LONG).show()
                } else {
                    labelTv.text = "${i + 1}/${STEPS.size} - ${STEPS[i].second} uzerine dokun"
                }
                return true
            }
        }
        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#77000000"))
            addView(catcher, FrameLayout.LayoutParams(-1, -1))
            addView(labelTv)
        }
        calib = frame
        wm.addView(frame, lp(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        ))
    }

    override fun onDestroy() {
        Macros.stopAll()
        val f = fab
        if (f != null) runCatching { wm.removeView(f) }
        val pn = panel
        if (pn != null) runCatching { wm.removeView(pn) }
        val c = calib
        if (c != null) runCatching { wm.removeView(c) }
        super.onDestroy()
    }
}