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
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startFg()
        addFab()
        Toast.makeText(this, "BS Menu servisi calisiyor", Toast.LENGTH_SHORT).show()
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
            .setContentTitle("BS Menu calisiyor")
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
        p.x = 40
        p.y = 200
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
        val v = LayoutInflater.from(this).inflate(R.layout.overlay_panel, null)
        val p = lp(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        )
        p.x = 40
        p.y = 260

        val meter = FpsMeter(v.findViewById(R.id.tvFps))
        fps = meter
        v.findViewById<Switch>(R.id.swFps).setOnCheckedChangeListener { _: Switch, on: Boolean ->
            if (on) meter.start() else meter.stop()
        }

        val tvCalib = v.findViewById<TextView>(R.id.tvCalib)
        tvCalib.text = if (prefs.has("atk")) "Durum: kalibre edildi" else "Durum: yapilmadi"

        v.findViewById<Button>(R.id.btnCalib).setOnClickListener { _: View -> startCalibration(tvCalib) }
        v.findViewById<Button>(R.id.btnTAtk).setOnClickListener { _: View -> testTap("atk") }
        v.findViewById<Button>(R.id.btnTSup).setOnClickListener { _: View -> testTap("sup") }
        v.findViewById<Button>(R.id.btnTJoy).setOnClickListener { _: View -> testTap("joy") }
        v.findViewById<Button>(R.id.btnClose).setOnClickListener { _: View -> togglePanel() }

        panel = v
        wm.addView(v, p)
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
        Toast.makeText(this, "Dokundu: ${pt.x}, ${pt.y}", Toast.LENGTH_SHORT).show()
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
            text = "1/${STEPS.size} — ${STEPS[0].second} uzerine dokun"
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
                    tvStatus.text = "Durum: kalibre edildi"
                    Toast.makeText(this@OverlayService, "Kalibrasyon kaydedildi", Toast.LENGTH_LONG).show()
                } else {
                    label.text = "${i + 1}/${STEPS.size} — ${STEPS[i].second} uzerine dokun"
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
        val f = fab
        if (f != null) runCatching { wm.removeView(f) }
        val pn = panel
        if (pn != null) runCatching { wm.removeView(pn) }
        val c = calib
        if (c != null) runCatching { wm.removeView(c) }
        super.onDestroy()
    }
}