package com.whale.releaseboost

import android.app.Application
import android.content.Context
import android.util.Log
import com.itos.coui.material3.CouiMaterial3Style
import com.itos.coui.theme.Coui

/**
 * COUI 凝光视效的安全开关。
 *
 * COUI 的初始化与渲染都依赖设备图形栈（RuntimeShader / RenderEffect），
 * 某些机型上构造 renderer 会抛异常。任何一个入口炸了都必须自动降级到
 * 纯 Material 3，绝不能让整个 App 打不开。
 */
object CouiGate {
    private const val PREF = "coui_safety"
    private const val KEY_FORCE_OFF = "force_off"
    private const val TAG = "CouiGate"

    @Volatile
    var enabled: Boolean = true
        private set

    /** 在 Application.onCreate 里调用一次；失败即永久降级，不再触碰 COUI。 */
    fun initialize(app: Application) {
        val prefs = app.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_FORCE_OFF, false)) {
            enabled = false
            Log.w(TAG, "COUI force-disabled by previous crash")
            return
        }
        enabled = runCatching {
            Coui.initialize(defaultStyle = CouiMaterial3Style())
            true
        }.getOrDefault(false)
        if (!enabled) Log.w(TAG, "COUI initialize failed, fallback to Material 3")

        // 兜底：Composition 内部的异常外层 try-catch 抓不到，这里记录崩溃栈，
        // 若与 COUI 相关则下次启动自动降级，避免用户卡在无限闪退。
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val trace = throwable.stackTraceToString()
            if (trace.contains("com.itos.coui", ignoreCase = true) ||
                trace.contains("CouiGate", ignoreCase = true)
            ) {
                runCatching { prefs.edit().putBoolean(KEY_FORCE_OFF, true).apply() }
                Log.e(TAG, "COUI crash recorded, will disable on next launch", throwable)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /** 渲染阶段出现异常时调用，关掉后续所有 COUI 调用。 */
    fun disable(reason: String, t: Throwable? = null) {
        if (!enabled) return
        enabled = false
        Log.w(TAG, "COUI disabled: $reason", t)
    }
}

class GhApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CouiGate.initialize(this)
    }
}
