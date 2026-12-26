package com.xdown.app

import android.app.Application
import com.xdown.app.ui.theme.SharedPrefsThemeStore
import com.xdown.app.ui.theme.ThemeManager

class XDownApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemeManager.init(SharedPrefsThemeStore(this))
    }
}
