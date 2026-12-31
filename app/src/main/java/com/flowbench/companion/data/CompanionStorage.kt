package com.flowbench.companion.data

import android.content.Context
import kotlinx.serialization.encodeToString
import java.util.UUID

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class ThemeColor(val key: String) {
    BLUE("blue"),
    TEAL("teal"),
    PURPLE("purple"),
    ROSE("rose"),
    ORANGE("orange");

    companion object {
        fun fromKey(key: String?): ThemeColor = entries.firstOrNull { it.key == key } ?: BLUE
    }
}

enum class AppLanguage(val key: String) {
    AUTO("auto"),
    ZH("zh"),
    EN("en");

    companion object {
        fun fromKey(key: String?): AppLanguage = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class AppIconStyle(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): AppIconStyle = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

class CompanionStorage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "flowbench_companion_prefs",
        Context.MODE_PRIVATE,
    )

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "android-" + UUID.randomUUID().toString().replace("-", "").take(12)
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun loadComputers(): List<PairedComputer> {
        val raw = prefs.getString(KEY_COMPUTERS, null) ?: return emptyList()
        return try {
            CompanionJson.decodeFromString<List<PairedComputer>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveComputers(list: List<PairedComputer>) {
        prefs.edit().putString(KEY_COMPUTERS, CompanionJson.encodeToString(list)).apply()
    }

    fun getActiveComputerId(): String? = prefs.getString(KEY_ACTIVE_PC, null)

    fun setActiveComputerId(id: String?) {
        prefs.edit().putString(KEY_ACTIVE_PC, id).apply()
    }

    fun getThemeMode(): ThemeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null))

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.key).apply()
    }

    fun getThemeColor(): ThemeColor = ThemeColor.fromKey(prefs.getString(KEY_THEME_COLOR, null))

    fun setThemeColor(color: ThemeColor) {
        prefs.edit()
            .putString(KEY_THEME_COLOR, color.key)
            .putBoolean(KEY_DYNAMIC_COLOR, false)
            .apply()
    }

    fun isDynamicColorEnabled(): Boolean = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)

    fun setDynamicColorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun getLanguage(): AppLanguage = AppLanguage.fromKey(prefs.getString(KEY_LANGUAGE, null))

    fun setLanguage(lang: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, lang.key).apply()
    }

    fun getAppIconOrNull(): AppIconStyle? {
        val raw = prefs.getString(KEY_APP_ICON, null) ?: return null
        return AppIconStyle.fromKey(raw)
    }

    fun getAppIcon(): AppIconStyle = AppIconStyle.fromKey(prefs.getString(KEY_APP_ICON, null))

    fun setAppIcon(style: AppIconStyle) {
        prefs.edit().putString(KEY_APP_ICON, style.key).commit()
    }

    fun clearAppIcon() {
        prefs.edit().remove(KEY_APP_ICON).commit()
    }

    fun getPollIntervalMs(): Long = prefs.getLong(KEY_POLL_INTERVAL_MS, 1500L).coerceIn(1000L, 10000L)

    fun setPollIntervalMs(ms: Long) {
        prefs.edit().putLong(KEY_POLL_INTERVAL_MS, ms.coerceIn(1000L, 10000L)).apply()
    }

    fun isAutoCheckUpdatesEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)

    fun setAutoCheckUpdatesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
    }

    fun isChinaMirrorEnabled(): Boolean = prefs.getBoolean(KEY_CHINA_MIRROR, false)

    fun setChinaMirrorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHINA_MIRROR, enabled).apply()
    }

    fun getIgnoredUpdateTag(): String? = prefs.getString(KEY_IGNORED_UPDATE_TAG, null)

    fun setIgnoredUpdateTag(tag: String?) {
        prefs.edit().apply {
            if (tag.isNullOrBlank()) remove(KEY_IGNORED_UPDATE_TAG)
            else putString(KEY_IGNORED_UPDATE_TAG, tag)
        }.apply()
    }

    fun isNotificationsEnabled(): Boolean = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun isLiveStatusNotificationEnabled(): Boolean = prefs.getBoolean(KEY_LIVE_STATUS_NOTIFICATION, true)

    fun setLiveStatusNotificationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIVE_STATUS_NOTIFICATION, enabled).apply()
    }

    fun isTaskAlertsEnabled(): Boolean = prefs.getBoolean(KEY_TASK_ALERTS_ENABLED, true)

    fun setTaskAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TASK_ALERTS_ENABLED, enabled).apply()
    }

    fun isConnectionAlertsEnabled(): Boolean = prefs.getBoolean(KEY_CONNECTION_ALERTS_ENABLED, true)

    fun setConnectionAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONNECTION_ALERTS_ENABLED, enabled).apply()
    }

    fun hasAskedNotificationPermission(): Boolean = prefs.getBoolean(KEY_ASKED_NOTIFICATION_PERM, false)

    fun setAskedNotificationPermission(asked: Boolean) {
        prefs.edit().putBoolean(KEY_ASKED_NOTIFICATION_PERM, asked).apply()
    }

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_COMPUTERS = "paired_computers"
        private const val KEY_ACTIVE_PC = "active_pc_id"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_THEME_COLOR = "theme_color"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_APP_ICON = "app_icon"
        private const val KEY_POLL_INTERVAL_MS = "poll_interval_ms"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_CHINA_MIRROR = "china_mirror"
        private const val KEY_IGNORED_UPDATE_TAG = "ignored_update_tag"
        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_LIVE_STATUS_NOTIFICATION = "live_status_notification"
        private const val KEY_TASK_ALERTS_ENABLED = "task_alerts_enabled"
        private const val KEY_CONNECTION_ALERTS_ENABLED = "connection_alerts_enabled"
        private const val KEY_ASKED_NOTIFICATION_PERM = "asked_notification_permission"
    }
}
