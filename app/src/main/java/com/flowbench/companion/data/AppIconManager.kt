package com.flowbench.companion.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

data class AppIconAliasSpec(
    val style: AppIconStyle,
    val classNameSuffix: String,
    val enabledByDefault: Boolean,
)

object AppIconManager {
    private const val MANIFEST_PACKAGE = "com.flowbench.companion"

    val ALIASES: List<AppIconAliasSpec> = listOf(
        AppIconAliasSpec(AppIconStyle.SYSTEM, ".LauncherDefault", enabledByDefault = true),
        AppIconAliasSpec(AppIconStyle.LIGHT, ".LauncherLight", enabledByDefault = false),
        AppIconAliasSpec(AppIconStyle.DARK, ".LauncherDark", enabledByDefault = false),
    )

    fun componentClassName(style: AppIconStyle): String {
        val spec = ALIASES.first { it.style == style }
        return "$MANIFEST_PACKAGE${spec.classNameSuffix}"
    }

    /**
     * Plans the minimal list of PackageManager component state updates required to switch to
     * [target]. The target alias is always enabled FIRST before any other alias is disabled so
     * the app never transitions through a state with zero enabled launcher components.
     */
    internal fun planComponentUpdates(
        target: AppIconStyle,
        currentStates: Map<AppIconStyle, Int>,
    ): List<Pair<AppIconStyle, Int>> {
        val updates = mutableListOf<Pair<AppIconStyle, Int>>()
        val targetSpec = ALIASES.first { it.style == target }
        val targetCurrent = currentStates[target] ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val targetAlreadyEffectiveEnabled =
            targetCurrent == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (targetSpec.enabledByDefault && targetCurrent == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        if (!targetAlreadyEffectiveEnabled) {
            updates += target to PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }

        ALIASES.forEach { spec ->
            if (spec.style == target) return@forEach
            val current = currentStates[spec.style] ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            val alreadyEffectiveDisabled =
                current == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                    (!spec.enabledByDefault && current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (!alreadyEffectiveDisabled) {
                updates += spec.style to PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
        }
        return updates
    }

    internal fun resolveActiveStyle(
        currentStates: Map<AppIconStyle, Int>,
        fallback: AppIconStyle = AppIconStyle.SYSTEM,
    ): AppIconStyle {
        ALIASES.firstOrNull {
            currentStates[it.style] == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }?.let { return it.style }

        ALIASES.firstOrNull {
            it.enabledByDefault &&
                (currentStates[it.style] ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) ==
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }?.let { return it.style }

        return fallback
    }

    fun getCurrentIcon(context: Context, fallback: AppIconStyle = AppIconStyle.SYSTEM): AppIconStyle {
        val pm = context.packageManager
        val pkg = context.packageName
        val states = ALIASES.associate { spec ->
            val cn = ComponentName(pkg, componentClassName(spec.style))
            val state = try {
                pm.getComponentEnabledSetting(cn)
            } catch (_: Exception) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
            spec.style to state
        }
        return resolveActiveStyle(states, fallback)
    }

    /**
     * Switches the active launcher activity-alias to [target].
     * Returns true if any component state changed.
     */
    fun applyIcon(context: Context, target: AppIconStyle): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        val currentStates = ALIASES.associate { spec ->
            val cn = ComponentName(pkg, componentClassName(spec.style))
            val state = try {
                pm.getComponentEnabledSetting(cn)
            } catch (_: Exception) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
            spec.style to state
        }

        val updates = planComponentUpdates(target, currentStates)
        if (updates.isEmpty()) return false

        updates.forEach { (style, desiredState) ->
            val cn = ComponentName(pkg, componentClassName(style))
            pm.setComponentEnabledSetting(cn, desiredState, PackageManager.DONT_KILL_APP)
        }
        return true
    }
}
