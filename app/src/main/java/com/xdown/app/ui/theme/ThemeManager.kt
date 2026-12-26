package com.xdown.app.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppTheme { DARK, LIGHT }

interface ThemeStore {
    fun read(): String?
    fun write(value: String)
}

class SharedPrefsThemeStore(context: Context) : ThemeStore {
    private val prefs = context.getSharedPreferences("xdown_prefs", Context.MODE_PRIVATE)
    override fun read(): String? = prefs.getString("theme", null)
    override fun write(value: String) {
        prefs.edit().putString("theme", value).apply()
    }
}

object ThemeManager {
    private val current = MutableStateFlow(AppTheme.DARK)
    val theme = current.asStateFlow()
    private lateinit var store: ThemeStore

    fun init(store: ThemeStore) {
        this.store = store
        current.value = if (store.read() == AppTheme.LIGHT.name) AppTheme.LIGHT else AppTheme.DARK
    }

    fun toggle() {
        val next = if (current.value == AppTheme.DARK) AppTheme.LIGHT else AppTheme.DARK
        store.write(next.name)
        current.value = next
    }
}
