package com.flowbench.companion

import android.content.pm.PackageManager
import com.flowbench.companion.data.AppIconManager
import com.flowbench.companion.data.AppIconStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconManagerTest {
    private val defaultState = PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    private val enabledState = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    private val disabledState = PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    @Test
    fun appIconStyleRoundTripsAndDefaultsToSystem() {
        AppIconStyle.entries.forEach { assertEquals(it, AppIconStyle.fromKey(it.key)) }
        assertEquals(AppIconStyle.SYSTEM, AppIconStyle.fromKey(null))
        assertEquals(AppIconStyle.SYSTEM, AppIconStyle.fromKey("unknown"))
    }

    @Test
    fun aliasesCoverAllStylesWithSingleDefaultEnabled() {
        val styles = AppIconManager.ALIASES.map { it.style }.toSet()
        assertEquals(AppIconStyle.entries.toSet(), styles)
        val defaults = AppIconManager.ALIASES.filter { it.enabledByDefault }
        assertEquals(1, defaults.size)
        assertEquals(AppIconStyle.SYSTEM, defaults.single().style)
        val names = AppIconManager.ALIASES.map { AppIconManager.componentClassName(it.style) }.toSet()
        assertEquals(AppIconStyle.entries.size, names.size)
    }

    @Test
    fun freshInstallResolvesSystemAndSwitchingToSystemIsNoOp() {
        val freshStates = mapOf(
            AppIconStyle.SYSTEM to defaultState,
            AppIconStyle.LIGHT to defaultState,
            AppIconStyle.DARK to defaultState,
        )
        assertEquals(AppIconStyle.SYSTEM, AppIconManager.resolveActiveStyle(freshStates))
        assertTrue(AppIconManager.planComponentUpdates(AppIconStyle.SYSTEM, freshStates).isEmpty())
    }

    @Test
    fun switchingEnablesTargetFirstBeforeDisablingPrevious() {
        val freshStates = mapOf(
            AppIconStyle.SYSTEM to defaultState,
            AppIconStyle.LIGHT to defaultState,
            AppIconStyle.DARK to defaultState,
        )
        val toDark = AppIconManager.planComponentUpdates(AppIconStyle.DARK, freshStates)
        assertEquals(
            listOf(
                AppIconStyle.DARK to enabledState,
                AppIconStyle.SYSTEM to disabledState,
            ),
            toDark,
        )

        val darkActiveStates = mapOf(
            AppIconStyle.SYSTEM to disabledState,
            AppIconStyle.LIGHT to defaultState,
            AppIconStyle.DARK to enabledState,
        )
        assertEquals(AppIconStyle.DARK, AppIconManager.resolveActiveStyle(darkActiveStates))
        assertTrue(AppIconManager.planComponentUpdates(AppIconStyle.DARK, darkActiveStates).isEmpty())

        val toLight = AppIconManager.planComponentUpdates(AppIconStyle.LIGHT, darkActiveStates)
        assertEquals(
            listOf(
                AppIconStyle.LIGHT to enabledState,
                AppIconStyle.DARK to disabledState,
            ),
            toLight,
        )

        val lightActiveStates = mapOf(
            AppIconStyle.SYSTEM to disabledState,
            AppIconStyle.LIGHT to enabledState,
            AppIconStyle.DARK to disabledState,
        )
        assertEquals(AppIconStyle.LIGHT, AppIconManager.resolveActiveStyle(lightActiveStates))

        val backToSystem = AppIconManager.planComponentUpdates(AppIconStyle.SYSTEM, lightActiveStates)
        assertEquals(
            listOf(
                AppIconStyle.SYSTEM to enabledState,
                AppIconStyle.LIGHT to disabledState,
            ),
            backToSystem,
        )
    }
}
