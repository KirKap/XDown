package com.xdown.app

import com.xdown.app.service.DownloadService
import com.xdown.app.ui.AppTab

import android.content.Intent
import android.content.Context
import android.content.res.Configuration
import java.util.Locale
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xdown.app.ui.theme.AppTheme
import com.xdown.app.ui.theme.ThemeManager
import com.xdown.app.ui.MainScreen
import com.xdown.app.ui.MainViewModel
import com.xdown.app.ui.theme.XDownTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var lastShareText: String? = null
    private var lastShareAt = 0L

    // Обеспечивает русские строки встроенных компонентов Compose и Android.
    override fun attachBaseContext(newBase: Context) {
        val config = Configuration(newBase.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("ru-RU"))
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) {
            ThemeManager.theme.value == AppTheme.DARK
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) {
            handleShareIntent(intent)
        }
        setContent {
            val theme by ThemeManager.theme.collectAsStateWithLifecycle()
            LaunchedEffect(theme) {
                val light = theme == AppTheme.LIGHT
                window.setBackgroundDrawableResource(if (light) R.color.paper else R.color.graphite)
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            XDownTheme(theme) {
                MainScreen(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    /** Приём ссылки из системного «Поделиться» (ACTION_SEND text/plain). */
    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == DownloadService.SHOW_DOWNLOADS) {
            viewModel.selectTab(AppTab.DOWNLOADS)
            return
        }
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type.orEmpty()
        if (!type.substringBefore(';').equals("text/plain", ignoreCase = true)) return
        setIntent(Intent(this, MainActivity::class.java))
        val text = (
            intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                ?: extractFromClipData(intent)
            )?.trim().orEmpty()
        if (text.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        if (text == lastShareText && now - lastShareAt < 4000L) return
        lastShareText = text
        lastShareAt = now
        viewModel.onShareText(text)
    }

    private fun extractFromClipData(intent: Intent): String? {
        val clip = intent.clipData ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).text?.toString()
    }
}
