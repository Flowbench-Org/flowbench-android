package com.flowbench.companion

import android.content.pm.PackageManager
import com.flowbench.companion.data.AppIconManager
import com.flowbench.companion.data.AppIconStyle
import com.flowbench.companion.data.LauncherAlias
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
    fun aliasesHaveSingleDefaultEnabledAndUniqueClassNames() {
        assertEquals(LauncherAlias.entries, AppIconManager.ALIASES)
        val defaults = AppIconManager.ALIASES.filter { it.enabledByDefault }
        assertEquals(1, defaults.size)
        assertEquals(LauncherAlias.DEFAULT, defaults.single())
        val names = AppIconManager.ALIASES.map { AppIconManager.componentClassName(it) }.toSet()
        assertEquals(LauncherAlias.entries.size, names.size)
    }

    @Test
    fun resolveTargetAliasMapsSystemToConcreteLightOrDarkAlias() {
        assertEquals(LauncherAlias.DEFAULT, AppIconManager.resolveTargetAlias(AppIconStyle.SYSTEM, isSystemDark = false))
        assertEquals(LauncherAlias.DARK, AppIconManager.resolveTargetAlias(AppIconStyle.SYSTEM, isSystemDark = true))
        assertEquals(LauncherAlias.LIGHT, AppIconManager.resolveTargetAlias(AppIconStyle.LIGHT, isSystemDark = false))
        assertEquals(LauncherAlias.LIGHT, AppIconManager.resolveTargetAlias(AppIconStyle.LIGHT, isSystemDark = true))
        assertEquals(LauncherAlias.DARK, AppIconManager.resolveTargetAlias(AppIconStyle.DARK, isSystemDark = false))
        assertEquals(LauncherAlias.DARK, AppIconManager.resolveTargetAlias(AppIconStyle.DARK, isSystemDark = true))
    }

    @Test
    fun freshInstallInLightModeIsNoOpForSystemAndDarkModeSwitchesToDarkAlias() {
        val freshStates = mapOf(
            LauncherAlias.DEFAULT to defaultState,
            LauncherAlias.LIGHT to defaultState,
            LauncherAlias.DARK to defaultState,
        )
        assertEquals(LauncherAlias.DEFAULT, AppIconManager.resolveActiveAlias(freshStates))
        assertEquals(AppIconStyle.SYSTEM, AppIconManager.resolvePreferredStyle(null, freshStates))
        assertTrue(
            AppIconManager.planComponentUpdates(AppIconStyle.SYSTEM, isSystemDark = false, freshStates).isEmpty()
        )

        val systemInDark = AppIconManager.planComponentUpdates(AppIconStyle.SYSTEM, isSystemDark = true, freshStates)
        assertEquals(
            listOf(
                LauncherAlias.DARK to enabledState,
                LauncherAlias.DEFAULT to disabledState,
            ),
            systemInDark,
        )
    }

    @Test
    fun systemStyleTracksDarkAndLightModeChangesReliably() {
        val darkActiveStates = mapOf(
            LauncherAlias.DEFAULT to disabledState,
            LauncherAlias.LIGHT to defaultState,
            LauncherAlias.DARK to enabledState,
        )
        // Saved SYSTEM preference must NOT be overwritten by active DARK alias.
        assertEquals(AppIconStyle.SYSTEM, AppIconManager.resolvePreferredStyle(AppIconStyle.SYSTEM, darkActiveStates))
        // Without a saved preference, active DARK alias infers fixed DARK.
        assertEquals(AppIconStyle.DARK, AppIconManager.resolvePreferredStyle(null, darkActiveStates))

        // Already on DARK alias while system is dark -> no-op.
        assertTrue(
            AppIconManager.planComponentUpdates(AppIconStyle.SYSTEM, isSystemDark = true, darkActiveStates).isEmpty()
        )

        // Switching phone from Dark -> Light enables DEFAULT (light) first, then disables DARK.
        val darkToLight = AppIconManager.planComponentUpdates(AppIconStyle.SYSTEM, isSystemDark = false, darkActiveStates)
        assertEquals(
            listOf(
                LauncherAlias.DEFAULT to enabledState,
                LauncherAlias.DARK to disabledState,
            ),
            darkToLight,
        )

        val defaultEnabledStates = mapOf(
            LauncherAlias.DEFAULT to enabledState,
            LauncherAlias.LIGHT to defaultState,
            LauncherAlias.DARK to disabledState,
        )
        // Switching phone back from Light -> Dark enables DARK first, then disables DEFAULT.
        val lightToDark = AppIconManager.planComponentUpdates(AppIconStyle.SYSTEM, isSystemDark = true, defaultEnabledStates)
        assertEquals(
            listOf(
                LauncherAlias.DARK to enabledState,
                LauncherAlias.DEFAULT to disabledState,
            ),
            lightToDark,
        )
    }

    @Test
    fun selectingSystemWhileInDarkModeFromLightAliasSwitchesToDarkAlias() {
        val lightActiveStates = mapOf(
            LauncherAlias.DEFAULT to disabledState,
            LauncherAlias.LIGHT to enabledState,
            LauncherAlias.DARK to disabledState,
        )
        assertEquals(LauncherAlias.LIGHT, AppIconManager.resolveActiveAlias(lightActiveStates))
        assertEquals(AppIconStyle.LIGHT, AppIconManager.resolvePreferredStyle(null, lightActiveStates))

        val toSystemInDark = AppIconManager.planComponentUpdates(AppIconStyle.SYSTEM, isSystemDark = true, lightActiveStates)
        assertEquals(
            listOf(
                LauncherAlias.DARK to enabledState,
                LauncherAlias.LIGHT to disabledState,
            ),
            toSystemInDark,
        )

        val toSystemInLight = AppIconManager.planComponentUpdates(AppIconStyle.SYSTEM, isSystemDark = false, lightActiveStates)
        assertEquals(
            listOf(
                LauncherAlias.DEFAULT to enabledState,
                LauncherAlias.LIGHT to disabledState,
            ),
            toSystemInLight,
        )
    }

    @Test
    fun fixedLightAndDarkStylesIgnoreSystemModeAndEnableTargetFirst() {
        val freshStates = mapOf(
            LauncherAlias.DEFAULT to defaultState,
            LauncherAlias.LIGHT to defaultState,
            LauncherAlias.DARK to defaultState,
        )
        val toDarkInLightMode = AppIconManager.planComponentUpdates(AppIconStyle.DARK, isSystemDark = false, freshStates)
        assertEquals(
            listOf(
                LauncherAlias.DARK to enabledState,
                LauncherAlias.DEFAULT to disabledState,
            ),
            toDarkInLightMode,
        )

        val darkActiveStates = mapOf(
            LauncherAlias.DEFAULT to disabledState,
            LauncherAlias.LIGHT to defaultState,
            LauncherAlias.DARK to enabledState,
        )
        val toLightInDarkMode = AppIconManager.planComponentUpdates(AppIconStyle.LIGHT, isSystemDark = true, darkActiveStates)
        assertEquals(
            listOf(
                LauncherAlias.LIGHT to enabledState,
                LauncherAlias.DARK to disabledState,
            ),
            toLightInDarkMode,
        )
    }
}
