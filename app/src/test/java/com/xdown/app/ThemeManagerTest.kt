package com.xdown.app

import com.xdown.app.i18n.AppStrings
import com.xdown.app.ui.theme.AppTheme
import com.xdown.app.ui.theme.ThemeManager
import com.xdown.app.ui.theme.ThemeStore
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeManagerTest {
    private class Store(var saved: String? = null) : ThemeStore {
        override fun read() = saved
        override fun write(value: String) { saved = value }
    }

    @Test fun darkByDefaultEvenAfterPreviouslyUsingLight() {
        ThemeManager.init(Store("LIGHT"))
        ThemeManager.init(Store())
        assertEquals(AppTheme.DARK, ThemeManager.theme.value)
    }

    @Test fun unknownPreferenceFallsBackToDark() {
        ThemeManager.init(Store("system"))
        assertEquals(AppTheme.DARK, ThemeManager.theme.value)
    }

    @Test fun togglePersistsBothChoicesAcrossStarts() {
        val store = Store()
        ThemeManager.init(store)
        for (expected in listOf(AppTheme.LIGHT, AppTheme.DARK)) {
            ThemeManager.toggle()
            assertEquals(expected, ThemeManager.theme.value)
            assertEquals(expected.name, store.saved)
            ThemeManager.init(store)
            assertEquals(expected, ThemeManager.theme.value)
        }
    }

    @Test fun accessibilityLabelsDescribeTheTargetTheme() {
        assertEquals("Включить светлую тему", AppStrings.switchToLight)
        assertEquals("Включить тёмную тему", AppStrings.switchToDark)
    }
}
