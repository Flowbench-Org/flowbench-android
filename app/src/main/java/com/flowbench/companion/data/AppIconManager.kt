package com.flowbench.companion.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

enum class LauncherAlias(
    val classNameSuffix: String,
    val enabledByDefault: Boolean,
) {
    DEFAULT(".LauncherDefault", enabledByDefault = true),
    LIGHT(".LauncherLight", enabledByDefault = false),
    DARK(".LauncherDark", enabledByDefault = false),
}

object AppIconManager {
    private const val MANIFEST_PACKAGE = "com.flowbench.companion"

    val ALIASES: List<LauncherAlias> = LauncherAlias.entries

    fun componentClassName(alias: LauncherAlias): String = "$MANIFEST_PACKAGE${alias.classNameSuffix}"

    fun isSystemDarkMode(configuration: Configuration): Boolean =
        (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun isSystemDarkMode(context: Context): Boolean = isSystemDarkMode(context.resources.configuration)

    /**
     * Resolves the concrete launcher alias to enable for [style] under the current system night mode.
     *
     * Android home-screen launchers aggressively cache icon bitmaps per [ComponentName] and do
     * not reload `mipmap-night` resources when system dark mode toggles. To make
     * [AppIconStyle.SYSTEM] update both the desktop icon and the launch splash icon consistently,
     * we switch between `.LauncherDefault` (fixed light icon, enabled by default on install) and
     * `.LauncherDark` (fixed dark icon).
     */
    internal fun resolveTargetAlias(
        style: AppIconStyle,
        isSystemDark: Boolean,
    ): LauncherAlias = when (style) {
        AppIconStyle.LIGHT -> LauncherAlias.LIGHT
        AppIconStyle.DARK -> LauncherAlias.DARK
        AppIconStyle.SYSTEM -> if (isSystemDark) LauncherAlias.DARK else LauncherAlias.DEFAULT
    }

    /**
     * Plans the minimal list of PackageManager component state updates required to switch to
     * [target] under [isSystemDark]. The target alias is always enabled FIRST before any other
     * alias is disabled so the app never transitions through a state with zero enabled launcher
     * components.
     */
    internal fun planComponentUpdates(
        target: AppIconStyle,
        isSystemDark: Boolean,
        currentStates: Map<LauncherAlias, Int>,
    ): List<Pair<LauncherAlias, Int>> {
        val updates = mutableListOf<Pair<LauncherAlias, Int>>()
        val targetAlias = resolveTargetAlias(target, isSystemDark)
        val targetCurrent = currentStates[targetAlias] ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val targetAlreadyEffectiveEnabled =
            targetCurrent == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (targetAlias.enabledByDefault && targetCurrent == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        if (!targetAlreadyEffectiveEnabled) {
            updates += targetAlias to PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }

        ALIASES.forEach { alias ->
            if (alias == targetAlias) return@forEach
            val current = currentStates[alias] ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            val alreadyEffectiveDisabled =
                current == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                    (!alias.enabledByDefault && current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (!alreadyEffectiveDisabled) {
                updates += alias to PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
        }
        return updates
    }

    internal fun resolveActiveAlias(
        currentStates: Map<LauncherAlias, Int>,
        fallback: LauncherAlias = LauncherAlias.DEFAULT,
    ): LauncherAlias {
        ALIASES.firstOrNull {
            currentStates[it] == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }?.let { return it }

        ALIASES.firstOrNull {
            it.enabledByDefault &&
                (currentStates[it] ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) ==
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }?.let { return it }

        return fallback
    }

    internal fun resolvePreferredStyle(
        savedStyle: AppIconStyle?,
        currentStates: Map<LauncherAlias, Int>,
        fallback: AppIconStyle = AppIconStyle.SYSTEM,
    ): AppIconStyle {
        if (savedStyle != null) return savedStyle
        return when (resolveActiveAlias(currentStates)) {
            LauncherAlias.DEFAULT -> AppIconStyle.SYSTEM
            LauncherAlias.LIGHT -> AppIconStyle.LIGHT
            LauncherAlias.DARK -> AppIconStyle.DARK
        }
    }

    private fun readComponentStates(context: Context): Map<LauncherAlias, Int> {
        val pm = context.packageManager
        val pkg = context.packageName
        return ALIASES.associateWith { alias ->
            val cn = ComponentName(pkg, componentClassName(alias))
            try {
                pm.getComponentEnabledSetting(cn)
            } catch (_: Exception) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
        }
    }

    fun getPreferredIcon(
        context: Context,
        savedStyle: AppIconStyle?,
        fallback: AppIconStyle = AppIconStyle.SYSTEM,
    ): AppIconStyle {
        if (savedStyle != null) return savedStyle
        return resolvePreferredStyle(
            savedStyle = null,
            currentStates = readComponentStates(context),
            fallback = fallback,
        )
    }

    /**
     * Switches the active launcher activity-alias to match [target] and [isSystemDark].
     * Returns true if any component state changed.
     */
    fun applyIcon(
        context: Context,
        target: AppIconStyle,
        isSystemDark: Boolean = isSystemDarkMode(context),
    ): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        val currentStates = readComponentStates(context)

        val updates = planComponentUpdates(target, isSystemDark, currentStates)
        if (updates.isEmpty()) return false

        updates.forEach { (alias, desiredState) ->
            val cn = ComponentName(pkg, componentClassName(alias))
            pm.setComponentEnabledSetting(cn, desiredState, PackageManager.DONT_KILL_APP)
        }
        return true
    }

    /**
     * Re-syncs the active launcher alias when the user's icon preference is [AppIconStyle.SYSTEM]
     * so the desktop icon tracks system light/dark mode changes.
     */
    fun syncSystemIcon(
        context: Context,
        storage: CompanionStorage,
        configuration: Configuration = context.resources.configuration,
    ): Boolean {
        val saved = storage.getAppIconOrNull()
        val preferred = getPreferredIcon(context, saved)
        if (preferred != AppIconStyle.SYSTEM) return false
        val isDark = isSystemDarkMode(configuration)
        val currentStates = readComponentStates(context)
        val updates = planComponentUpdates(AppIconStyle.SYSTEM, isDark, currentStates)
        if (updates.isEmpty()) return false
        if (saved == null) {
            // Persist SYSTEM before switching away from .LauncherDefault so future launches
            // remember Follow System instead of inferring fixed Dark from .LauncherDark.
            storage.setAppIcon(AppIconStyle.SYSTEM)
        }
        val pm = context.packageManager
        val pkg = context.packageName
        updates.forEach { (alias, desiredState) ->
            val cn = ComponentName(pkg, componentClassName(alias))
            pm.setComponentEnabledSetting(cn, desiredState, PackageManager.DONT_KILL_APP)
        }
        return true
    }
}
