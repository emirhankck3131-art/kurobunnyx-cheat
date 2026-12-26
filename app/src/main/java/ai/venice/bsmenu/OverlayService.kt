package ai.venice.bsmenu

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import androidx.core.app.NotificationCompat

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var fab: View? = null
    private var panel: View? = null
    private var fps: FpsMeter? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startFg()
        addFab()
    }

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

    private fun addFab() {
        val inflater = LayoutInflater.from(this)
        val v = inflater.inflate(R.layout.overlay_fab, null)
        val p = lp(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        )
        p.x = 40
        p.y = 200
        var dx = 0
        var dy = 0
        var startX = 0
        var startY = 0
        v.setOnTouchListener { view: View, e: MotionEvent ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = p.x
                    startY = p.y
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
                MotionEvent.ACTION_UP -> {
                    // Cok az hareket ettiyse tiklama say
                    if (Math.abs(p.x - startX) < 10 && Math.abs(p.y - startY) < 10) {
                        view.performClick()
                    }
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
        val existing = panel
        if (existing != null) {
            fps?.stop()
            fps = null
            wm.removeView(existing)
            panel = null
            return
        }
        val inflater = LayoutInflater.from(this)
        val v = inflater.inflate(R.layout.overlay_panel, null)
        val p = lp(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        )
        p.x = 40
        p.y = 260

        val tvFps = v.findViewById<TextView>(R.id.tvFps)
        val meter = FpsMeter(tvFps)
        fps = meter

        v.findViewById<Switch>(R.id.swFps).setOnCheckedChangeListener { _, on ->
            if (on) meter.start() else meter.stop()
        }
        v.findViewById<Button>(R.id.btnClose).setOnClickListener { _: View -> togglePanel() }

        panel = v
        wm.addView(v, p)
    }

    override fun onDestroy() {
        fps?.stop()
        val f = fab
        if (f != null) runCatching { wm.removeView(f) }
        val pn = panel
        if (pn != null) runCatching { wm.removeView(pn) }
        super.onDestroy()
    }
}
