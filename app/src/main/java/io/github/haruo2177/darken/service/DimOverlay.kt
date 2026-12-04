package io.github.haruo2177.darken.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

/**
 * 画面全体に重ねる半透明の黒い膜。
 * [context] には必ずユーザー補助サービス自身を渡す（TYPE_ACCESSIBILITY_OVERLAY はサービスのウィンドウトークンが必要）。
 */
class DimOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: View? = null

    /** 膜を表示する。表示済みなら暗さだけを更新する。[level] は 0f（膜なし）〜1f（真っ黒）。 */
    fun show(level: Float) {
        val color = Color.argb((level.coerceIn(0f, 1f) * 255).roundToInt(), 0, 0, 0)
        val current = view
        if (current != null) {
            current.setBackgroundColor(color)
            return
        }
        val added = View(context).apply { setBackgroundColor(color) }
        windowManager.addView(added, createLayoutParams())
        view = added
    }

    /** 膜を消す。何度呼んでもよい。 */
    fun hide() {
        val current = view ?: return
        view = null
        windowManager.removeView(current)
    }

    private fun createLayoutParams(): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // タッチを下の画面へ通し、システムバーやカメラ穴の周りまで覆う
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            setFitInsetsTypes(0)
            title = "Darken"
        }
}
