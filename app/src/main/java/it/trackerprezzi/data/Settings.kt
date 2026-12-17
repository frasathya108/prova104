package it.trackerprezzi.data

import android.content.Context

enum class NotifyMode { EVERY_DROP, TARGET_ONLY }

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var intervalHours: Int
        get() = prefs.getInt("intervalHours", 6)
        set(value) = prefs.edit().putInt("intervalHours", value).apply()

    var notifyMode: NotifyMode
        get() = runCatching { NotifyMode.valueOf(prefs.getString("notifyMode", null) ?: "") }
            .getOrDefault(NotifyMode.EVERY_DROP)
        set(value) = prefs.edit().putString("notifyMode", value.name).apply()

    var notifyRestock: Boolean
        get() = prefs.getBoolean("notifyRestock", true)
        set(value) = prefs.edit().putBoolean("notifyRestock", value).apply()

    var askedNotificationPermission: Boolean
        get() = prefs.getBoolean("askedNotif", false)
        set(value) = prefs.edit().putBoolean("askedNotif", value).apply()
}
