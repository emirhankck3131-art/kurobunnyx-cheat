package ai.venice.bsmenu

import android.content.Context
import android.graphics.Point

class Prefs(c: Context) {
    private val sp = c.getSharedPreferences("bsmenu", Context.MODE_PRIVATE)

    fun f(k: String, d: Float) = sp.getFloat(k, d)
    fun set(k: String, v: Float) { sp.edit().putFloat(k, v).apply() }

    fun has(k: String) = sp.contains("${k}X")

    fun point(k: String, dx: Float, dy: Float, w: Int, h: Int): Point =
        Point((f("${k}X", dx) * w).toInt(), (f("${k}Y", dy) * h).toInt())

    fun save(k: String, x: Float, y: Float) {
        sp.edit().putFloat("${k}X", x).putFloat("${k}Y", y).apply()
    }

    fun radius() = f("radius", 0.09f)
}