package ai.venice.bsmenu

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.ContextThemeWrapper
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

    /** Servis context'i tema tasimaz; Switch/Button gibi widget'lar tema ister. */
    private lateinit var ui: Context

    private var fab: View? = null
    private var panel: View? = null
    private var calib: View? = null
    private var fps: FpsMeter? = null
    private var fpsOn = false

    private val main = Handler(Looper.getMainLooper())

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

    companion object {
        private const val CHANNEL = "kuro_menu"
        private const val NOTIF_ID = 1
        private const val FAB_SIZE = 56
        private const val PANEL_W = 272
        private const val PANEL_H = 440
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        Macros.init(this)
        ui = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        if (!canOverlay()) {
            toast("Ekran ustu (overlay) izni verilmemis")
            stopSelf()
            return
        }
        startFg()
        addFab()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (fab == null && canOverlay()) addFab()
        return START_STICKY
    }

    private fun canOverlay(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)

    private fun startFg() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "KURO Menu", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                }
            )
        }
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("KURO MENU")
            .setContentText("Menu aktif")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setDefaults(0)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else
                startForeground(NOTIF_ID, n)
        } catch (t: Throwable) {
            // Manifest'te FOREGROUND_SERVICE_SPECIAL_USE yoksa burada patlar; servis yine de calissin.
            toast("Bildirim baslatilamadi: ${t.message}")
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    @Suppress("DEPRECATION")
    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            WindowManager.LayoutParams.TYPE_PHONE

    private fun lp(w: Int, h: Int, flags: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(w, h, overlayType(), flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
        }

    @Suppress("DEPRECATION")
    private fun screen(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            return b.width() to b.height()
        }
        val m = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(m)
        return m.widthPixels to m.heightPixels
    }

    private fun toast(msg: String) {
        main.post { Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun addViewSafe(v: View, p: WindowManager.LayoutParams): Boolean {
        if (v.parent != null) return false
        return try {
            wm.addView(v, p)
            true
        } catch (t: Throwable) {
            toast("Pencere eklenemedi: ${t.message}")
            false
        }
    }

    private fun removeViewSafe(v: View?) {
        if (v == null) return
        runCatching { wm.removeView(v) }
    }

    private fun rounded(fill: Int, edge: Int, radius: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke > 0) setStroke(dp(stroke), edge)
        }

    private fun btnBg() = rounded(Color.parseColor("#14242E"), ACC, 8, 1)

    private fun fabBg() = rounded(Color.parseColor("#E60B1016"), ACC, 28, 2)

    // ---------------------------------------------------------------- FAB

    private fun addFab() {
        if (fab != null) return

        val v = TextView(ui).apply {
            text = "K"
            setTextColor(ACC)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = fabBg()
        }
        val p = lp(dp(FAB_SIZE), dp(FAB_SIZE), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        p.x = dp(20)
        p.y = dp(120)

        val size = dp(FAB_SIZE)
        val slop = dp(8)
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false

        // OnTouchListener ACTION_DOWN'u yerse onClick ASLA tetiklenmez; tik/drag ayrimi elle yapilir.
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = p.x
                    startY = p.y
                    dragged = false
                    view.isPressed = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt()
                    val dy = (e.rawY - downY).toInt()
                    if (!dragged && (abs(dx) > slop || abs(dy) > slop)) dragged = true
                    if (dragged) {
                        val (sw, sh) = screen()
                        p.x = (startX + dx).coerceIn(0, (sw - size).coerceAtLeast(0))
                        p.y = (startY + dy).coerceIn(0, (sh - size).coerceAtLeast(0))
                        runCatching { wm.updateViewLayout(view, p) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.isPressed = false
                    if (!dragged) view.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    dragged = false
                    true
                }
                else -> true
            }
        }
        v.setOnClickListener { togglePanel() }

        if (addViewSafe(v, p)) fab = v
    }

    // -------------------------------------------------------------- PANEL

    private fun togglePanel() {
        if (panel != null) {
            closePanel()
            return
        }
        try {
            buildPanel()
        } catch (t: Throwable) {
            toast("Panel hatasi: ${t.message}")
        }
    }

    private fun closePanel() {
        fps?.stop()
        val v = panel
        panel = null
        removeViewSafe(v)
    }

    private fun refreshPanel() {
        if (panel == null) return
        closePanel()
        try {
            buildPanel()
        } catch (t: Throwable) {
            toast("Panel hatasi: ${t.message}")
        }
    }

    private fun label(parent: LinearLayout, text: String, color: Int, size: Float, bold: Boolean) {
        parent.addView(TextView(ui).apply {
            this.text = text
            setTextColor(color)
            textSize = size
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(10), 0, dp(2))
        })
    }

    private fun switchRow(parent: LinearLayout, text: String, key: String, change: (Boolean) -> Unit) {
        parent.addView(Switch(ui).apply {
            this.text = text
            textSize = 13f
            setTextColor(Color.WHITE)
            isChecked = Macros.isOn(key)
            setOnCheckedChangeListener { _, on -> change(on) }
        })
    }

    private fun seekRow(parent: LinearLayout, name: String, key: String, def: Float, max: Int) {
        val lab = TextView(ui).apply {
            setTextColor(DIM)
            textSize = 11f
        }
        val sb = SeekBar(ui).apply {
            this.max = max
            progress = prefs.f(key, def).toInt().coerceIn(0, max)
        }
        lab.text = "$name: ${sb.progress}"
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                if (!fromUser) return
                prefs.set(key, value.toFloat())
                lab.text = "$name: $value"
            }

            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) = Unit
        })
        parent.addView(lab)
        parent.addView(sb)
    }

    private fun smallButton(parent: LinearLayout, text: String, onClick: () -> Unit) {
        parent.addView(Button(ui).apply {
            this.text = text
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = btnBg()
            setPadding(0, 0, 0, 0)
            minimumWidth = 0
            minimumHeight = 0
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(0, dp(34), 1f).apply {
            leftMargin = dp(2)
            rightMargin = dp(2)
        })
    }

    private fun wideButton(parent: LinearLayout, text: String, color: Int, onClick: () -> Unit) {
        parent.addView(Button(ui).apply {
            this.text = text
            textSize = 12f
            isAllCaps = false
            setTextColor(color)
            background = btnBg()
            setPadding(0, 0, 0, 0)
            minimumWidth = 0
            minimumHeight = 0
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(38)
        ).apply {
            topMargin = dp(4)
            bottomMargin = dp(4)
        })
    }

    private fun buildPanel() {
        if (panel != null) return
        val (sw, sh) = screen()
        val width = dp(PANEL_W)
        val height = minOf(sh - dp(140), dp(PANEL_H)).coerceAtLeast(dp(220))

        val root = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL }
        val scroller = ScrollView(ui).apply {
            background = rounded(CARD, EDGE, 16, 1)
            isFillViewport = true
            setPadding(dp(12), dp(12), dp(12), dp(12))
            addView(root)
        }

        // header
        val header = LinearLayout(ui).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(ui).apply {
            text = "K"
            setTextColor(ACC)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
        })
        header.addView(TextView(ui).apply {
            text = "KURO MENU"
            setTextColor(ACC)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(Button(ui).apply {
            text = "X"
            textSize = 12f
            isAllCaps = false
            setTextColor(ACC)
            background = btnBg()
            setPadding(0, 0, 0, 0)
            minimumWidth = 0
            minimumHeight = 0
            setOnClickListener { closePanel() }
        }, LinearLayout.LayoutParams(dp(44), dp(34)))
        root.addView(header)

        label(root, "PERFORMANS", ACC, 11f, true)
        val fpsTv = TextView(ui).apply {
            text = "-- fps"
            setTextColor(ACC)
            textSize = 13f
        }
        val meter = FpsMeter(fpsTv)
        fps = meter
        val fpsRow = LinearLayout(ui).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fpsRow.addView(Switch(ui).apply {
            text = "FPS sayaci"
            textSize = 13f
            setTextColor(Color.WHITE)
            isChecked = fpsOn
            setOnCheckedChangeListener { _, on ->
                fpsOn = on
                if (on) meter.start() else meter.stop()
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        fpsRow.addView(fpsTv)
        root.addView(fpsRow)
        if (fpsOn) meter.start()

        label(root, "AIMBOT", ACC, 11f, true)
        switchRow(root, "Aimbot (sweep lock)", "aim") { on ->
            if (on) Macros.startAim() else Macros.stop("aim")
        }
        val aimPresets = LinearLayout(ui).apply { orientation = LinearLayout.HORIZONTAL }
        smallButton(aimPresets, "Keskin") { preset("sniper") }
        smallButton(aimPresets, "Orta") { preset("mid") }
        smallButton(aimPresets, "Yakin") { preset("melee") }
        root.addView(aimPresets)
        seekRow(root, "Koni", "aimCone", 12f, 90)
        seekRow(root, "Uzunluk", "aimLen", 10f, 20)
        seekRow(root, "Atis araligi", "aimInterval", 380f, 900)
        seekRow(root, "Lead", "aimLead", 0f, 45)

        label(root, "DODGE", ACC, 11f, true)
        switchRow(root, "Dodge (juke)", "dodge") { on ->
            if (on) Macros.startDodge() else Macros.stop("dodge")
        }
        val dodgePresets = LinearLayout(ui).apply { orientation = LinearLayout.HORIZONTAL }
        smallButton(dodgePresets, "Yumusak") { preset("soft") }
        smallButton(dodgePresets, "Sert") { preset("hard") }
        root.addView(dodgePresets)
        seekRow(root, "Genlik", "dodgeAmp", 11f, 25)
        seekRow(root, "Aralik", "dodgeInterval", 130f, 300)

        label(root, "KILL AURA", ACC, 11f, true)
        switchRow(root, "Kill aura", "aura") { on ->
            if (on) Macros.startAura() else Macros.stop("aura")
        }
        seekRow(root, "Yaricap", "auraRadius", 9f, 30)

        label(root, "ARACLAR", ACC, 11f, true)
        val calibTv = TextView(ui).apply {
            text = if (prefs.has("atk")) "Kalibrasyon: yapildi" else "Kalibrasyon: yapilmadi"
            setTextColor(DIM)
            textSize = 11f
        }
        root.addView(calibTv)
        wideButton(root, "Kalibrasyonu baslat", Color.WHITE) { startCalibration(calibTv) }

        val testRow = LinearLayout(ui).apply { orientation = LinearLayout.HORIZONTAL }
        smallButton(testRow, "Atis") { testTap("atk") }
        smallButton(testRow, "Super") { testTap("sup") }
        smallButton(testRow, "Joystick") { testTap("joy") }
        root.addView(testRow)

        wideButton(root, "Hepsini durdur", RED) { Macros.stopAll() }
        wideButton(root, "KAPAT", ACC) { closePanel() }

        val p = lp(width, height, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        p.x = dp(20).coerceIn(0, (sw - width).coerceAtLeast(0))
        p.y = dp(90).coerceIn(0, (sh - height).coerceAtLeast(0))

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        header.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = p.x
                    startY = p.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = (startX + (e.rawX - downX).toInt())
                        .coerceIn(0, (sw - width).coerceAtLeast(0))
                    p.y = (startY + (e.rawY - downY).toInt())
                        .coerceIn(0, (sh - height).coerceAtLeast(0))
                    runCatching { wm.updateViewLayout(scroller, p) }
                    true
                }
                else -> true
            }
        }

        if (!addViewSafe(scroller, p)) {
            fps?.stop()
            fps = null
            return
        }
        panel = scroller
    }

    private fun preset(name: String) {
        Macros.preset(name)
        refreshPanel()
    }

    private fun testTap(key: String) {
        val svc = AutoTapService.instance
        if (svc == null) {
            toast("Erisilebilirlik servisi kapali")
            return
        }
        if (!prefs.has(key)) {
            toast("Once kalibrasyon yap")
            return
        }
        val (w, h) = screen()
        val pt = prefs.point(key, 0.5f, 0.5f, w, h)
        svc.tap(pt.x.toFloat(), pt.y.toFloat())
    }

    // -------------------------------------------------------- KALIBRASYON

    private fun stepText(i: Int) = "${i + 1}/${STEPS.size} - ${STEPS[i].second} uzerine dokun"

    private fun startCalibration(status: TextView) {
        if (calib != null) {
            stopCalibration()
            return
        }

        var index = 0
        val hint = TextView(ui).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(dp(16), dp(12), dp(16), dp(12))
            text = stepText(0)
        }
        val cancel = Button(ui).apply {
            text = "IPTAL"
            textSize = 12f
            isAllCaps = false
            setTextColor(RED)
            background = btnBg()
            setPadding(0, 0, 0, 0)
            minimumWidth = 0
            minimumHeight = 0
            setOnClickListener { stopCalibration() }
        }
        val bar = LinearLayout(ui).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.parseColor("#E60B1016"), ACC, 12, 1)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(hint, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(cancel, LinearLayout.LayoutParams(dp(84), dp(40)))
        }
        val catcher = TapCatcher(ui) { rawX, rawY ->
            val (w, h) = screen()
            if (w <= 0 || h <= 0) return@TapCatcher
            prefs.save(
                STEPS[index].first,
                (rawX / w).coerceIn(0f, 1f),
                (rawY / h).coerceIn(0f, 1f)
  