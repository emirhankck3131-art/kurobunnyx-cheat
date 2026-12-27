package ai.venice.bsmenu

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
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

    private fun addFab() {
        val v = LayoutInflater.from(this).inflate(R.layout.overlay_fab, null)
        val p = lp(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        )
        p.x = 30
        p.y = 160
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

    private fun buildPanel() {
        val v = LayoutInflater.from(this).inflate(R.layout.overlay_panel, null)
        val p = lp(
            WindowManager.LayoutParams.WRAP_CONTENT,
            420 * resources.displayMetrics.density.toInt(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        )
        p.x = 30
        p.y = 120

        var hx = 0
        var hy = 0
        v.findViewById<View>(R.id.header)?.setOnTouchListener { _: View, e: MotionEvent ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    hx = p.x - e.rawX.toInt()
                    hy = p.y - e.rawY.toInt()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = e.rawX.toInt() + hx
                    p.y = e.rawY.toInt() + hy
                    wm.updateViewLayout(v, p)
                    true
                }
                else -> false
            }
        }

        val meter = FpsMeter(v.findViewById(R.id.tvFps))
        fps = meter
        v.findViewById<Switch>(R.id.swFps)?.setOnCheckedChangeListener { _, on ->
            if (on) meter.start() else meter.stop()
        }

        val tvCalib = v.findViewById<TextView>(R.id.tvCalib)
        tvCalib?.text = if (prefs.has("atk")) "Kalibrasyon: yapildi" else "Kalibrasyon: yapilmadi"

        seek(v, R.id.seekCone, "aimCone", 12f, R.id.lbCone, "Koni")
        seek(v, R.id.seekLen, "aimLen", 10f, R.id.lbLen, "Uzunluk")
        seek(v, R.id.seekInt, "aimInterval", 380f, R.id.lbInt, "Atis araligi")
        seek(v, R.id.seekLead, "aimLead", 0f, R.id.lbLead, "Lead")
        seek(v, R.id.seekAmp, "dodgeAmp", 11f, R.id.lbAmp, "Genlik")
        seek(v, R.id.seekDint, "dodgeInterval", 130f, R.id.lbDint, "Aralik")
        seek(v, R.id.seekRad, "auraRadius", 9f, R.id.lbRad, "Yaricap")

        v.findViewById<Switch>(R.id.swAim)?.setOnCheckedChangeListener { _, on ->
            if (on) {
                v.findViewById<Switch>(R.id.swAura)?.isChecked = false
                Macros.startAim()
            } else Macros.stop("aim")
        }
        v.findViewById<Switch>(R.id.swAura)?.setOnCheckedChangeListener { _, on ->
            if (on) {
                v.findViewById<Switch>(R.id.swAim)?.isChecked = false
                Macros.startAura()
            } else Macros.stop("aura")
        }
        v.findViewById<Switch>(R.id.swDodge)?.setOnCheckedChangeListener { _, on ->
            if (on) Macros.startDodge() else Macros.stop("dodge")
        }

        v.findViewById<Button>(R.id.btnPreSniper)?.setOnClickListener { _: View ->
            Macros.preset("sniper"); refresh(v)
        }
        v.findViewById<Button>(R.id.btnPreMid)?.setOnClickListener { _: View ->
            Macros.preset("mid"); refresh(v)
        }
        v.findViewById<Button>(R.id.btnPreMelee)?.setOnClickListener { _: View ->
            Macros.preset("melee"); refresh(v)
        }
        v.findViewById<Button>(R.id.btnJukeSoft)?.setOnClickListener { _: View ->
            Macros.preset("soft"); refresh(v)
        }
        v.findViewById<Button>(R.id.btnJukeHard)?.setOnClickListener { _: View ->
            Macros.preset("hard"); refresh(v)
        }

        v.findViewById<Button>(R.id.btnCalib)?.setOnClickListener { _: View ->
            if (tvCalib != null) startCalibration(tvCalib)
        }
        v.findViewById<Button>(R.id.btnTAtk)?.setOnClickListener { _: View -> testTap("atk") }
        v.findViewById<Button>(R.id.btnTSup)?.setOnClickListener { _: View -> testTap("sup") }
        v.findViewById<Button>(R.id.btnTJoy)?.setOnClickListener { _: View -> testTap("joy") }
        v.findViewById<Button>(R.id.btnStop)?.setOnClickListener { _: View -> Macros.stopAll() }
        v.findViewById<Button>(R.id.btnClose)?.setOnClickListener { _: View -> togglePanel() }

        panel = v
        wm.addView(v, p)
    }

    private fun seek(v: View, id: Int, key: String, def: Float, labelId: Int, name: String) {
        val sb = v.findViewById<SeekBar>(id) ?: return
        val tv = v.findViewById<TextView>(labelId)
        fun show(x: Int) { tv?.text = "$name: $x" }
        sb.progress = prefs.f(key, def).toInt()
        show(sb.progress)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, x: Int, fromUser: Boolean) {
                if (fromUser) { prefs.set(key, x.toFloat()); show(x) }
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }

    private fun refresh(v: View) {
        val map = listOf(
            Triple(R.id.seekCone, "aimCone", 12f),
            Triple(R.id.seekLen, "aimLen", 10f),
            Triple(R.id.seekInt, "aimInterval", 380f),
            Triple(R.id.seekLead, "aimLead", 0f),
            Triple(R.id.seekAmp, "dodgeAmp", 11f),
            Triple(R.id.seekDint, "dodgeInterval", 130f),
            Triple(R.id.seekRad, "auraRadius", 9f)
        )
        for (t in map) {
            v.findViewById<SeekBar>(t.first)?.progress = prefs.f(t.second, t.third).toInt()
        }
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
        val label = TextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 20f
            setPadding(48, 48, 48, 48)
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
                    label.text = "${i + 1}/${STEPS.size} - ${STEPS[i].second} uzerine dokun"
                }
                return true
            }
        }
        val frame = FrameLayout(this).apply {
            setBackgroundColor(0x77000000)
            addView(catcher, FrameLayout.LayoutParams(-1, -1))
            addView(label)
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