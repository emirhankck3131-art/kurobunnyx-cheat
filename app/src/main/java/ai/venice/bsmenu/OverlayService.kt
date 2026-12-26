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
        if (Build.VERSION.SDK_INT >= 26)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(NotificationChannel(ch, "Menu", NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(this, ch)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("BS Menu çalışıyor")
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
    }

    private fun lp(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        flags, PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private fun addFab() {
        val v = layoutInflater.inflate(R.layout.overlay_fab, null)
        val p = lp(WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        p.x = 40; p.y = 200
        var dx = 0; var dy = 0
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    dx = p.x - e.rawX.toInt(); dy = p.y - e.rawY.toInt(); true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = e.rawX.toInt() + dx
                    p.y = e.rawY.toInt() + dy
                    wm.updateViewLayout(v, p); true
                }
                else -> false
            }
        }
        v.setOnClickListener { togglePanel() }
        fab = v
        wm.addView(v, p)
    }

    private fun togglePanel() {
        panel?.let { wm.removeView(it); panel = null; return }
        val v = layoutInflater.inflate(R.layout.overlay_panel, null)
        val p = lp(WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        p.x = 40; p.y = 260
        v.findViewById<TextView>(R.id.tvFps).also { fps = FpsMeter(it) }
        v.findViewById<Switch>(R.id.swFps).setOnCheckedChangeListener { _, on ->
            if (on) fps?.start() else fps?.stop()
        }
        v.findViewById<Button>(R.id.btnClose).setOnClickListener { togglePanel() }
        panel = v
        wm.addView(v, p)
    }

    override fun onDestroy() {
        runCatching { fab?.let { wm.removeView(it) } }
        runCatching { panel?.let { wm.removeView(it) } }
        super.onDestroy()
    }
}