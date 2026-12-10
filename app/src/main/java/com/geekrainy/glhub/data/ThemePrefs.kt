package com.geekrainy.glhub.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 深色模式偏好：跟随系统 / 浅色 / 深色 */
object ThemePrefs {

    enum class Mode(val label: String) {
        SYSTEM("跟随系统"),
        LIGHT("浅色"),
        DARK("深色"),
    }

    private var prefs: SharedPreferences? = null

    private val _mode = MutableStateFlow(Mode.SYSTEM)
    val mode: StateFlow<Mode> = _mode.asStateFlow()

    /**
     * 高亮主题色（ARGB）。null 表示默认蓝色。
     * 存的是用户选中的色种子，浅色/深色两套配色由 Theme 现场推导。
     */
    private val _accent = MutableStateFlow<Long?>(null)
    val accent: StateFlow<Long?> = _accent.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("glhub_ui", Context.MODE_PRIVATE)
        prefs = p
        val saved = p.getString("mode", null)
            ?.let { name -> Mode.entries.firstOrNull { it.name == name } }
        // 旧版本只有一个「深色开关」，迁移成对应的固定模式
        val legacy = if (p.contains("dark")) p.getBoolean("dark", false) else null
        _mode.value = saved ?: legacy?.let { if (it) Mode.DARK else Mode.LIGHT } ?: Mode.SYSTEM
        _accent.value = if (p.contains("accent")) p.getLong("accent", 0L) else null
    }

    fun set(mode: Mode) {
        prefs?.edit()?.putString("mode", mode.name)?.apply()
        _mode.value = mode
    }

    /** [argb] 为 null 时恢复默认蓝色 */
    fun setAccent(argb: Long?) {
        prefs?.edit()?.let { e ->
            if (argb == null) e.remove("accent") else e.putLong("accent", argb)
            e.apply()
        }
        _accent.value = argb
    }

    fun isDark(mode: Mode, systemDark: Boolean): Boolean = when (mode) {
        Mode.SYSTEM -> systemDark
        Mode.LIGHT -> false
        Mode.DARK -> true
    }

    /** 「跟随系统」时用于说明当前系统状态 */
    fun followsSystem(mode: Mode, systemDark: Boolean): String =
        if (systemDark) "系统当前为深色" else "系统当前为浅色"
}
