package kit.app

import android.content.Context

/** User choices, kept on the phone only. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun bool(key: String, def: Boolean) = prefs.getBoolean(key, def)
    private fun setBool(key: String, v: Boolean) = prefs.edit().putBoolean(key, v).apply()
    private fun int(key: String, def: Int) = prefs.getInt(key, def)
    private fun setInt(key: String, v: Int) = prefs.edit().putInt(key, v).apply()
    private fun str(key: String): String? = prefs.getString(key, null)
    private fun setStr(key: String, v: String?) = prefs.edit().putString(key, v).apply()

    var appLock: Boolean get() = bool("app_lock", false); set(v) = setBool("app_lock", v)

    /** Before-you-go reminders and the still-to-pack nudge as notifications. */
    var reminders: Boolean get() = bool("reminders", true); set(v) = setBool("reminders", v)

    /** Keep the screen on while packing or checking, so it doesn't lock with full hands. */
    var screenOn: Boolean get() = bool("screen_on", true); set(v) = setBool("screen_on", v)

    /** The packing view last used: LIST, BAG, ROOM or PERSON. */
    var packView: String get() = str("pack_view") ?: "LIST"; set(v) = setStr("pack_view", v)

    /** Door check style: one at a time ("look, point, say") or tick at the end. */
    var stepByStep: Boolean get() = bool("step_by_step", false); set(v) = setBool("step_by_step", v)

    /** A trip being planned and not yet made into a packing list, saved as it is typed (JSON). Null when there is none. */
    var planDraft: String? get() = str("plan_draft"); set(v) = setStr("plan_draft", v)

    var welcomed: Boolean get() = bool("welcomed", false); set(v) = setBool("welcomed", v)

    var backupFolder: String? get() = str("backup_folder"); set(v) = setStr("backup_folder", v)
    var backupFolderName: String? get() = str("backup_folder_name"); set(v) = setStr("backup_folder_name", v)
    var lastBackup: Long get() = prefs.getLong("last_backup", 0); set(v) = prefs.edit().putLong("last_backup", v).apply()
    var lastBackupError: String? get() = str("last_backup_error"); set(v) = setStr("last_backup_error", v)

    var sentReports: String? get() = str("sent_reports"); set(v) = setStr("sent_reports", v)

    var donated: Boolean get() = bool("donated", false); set(v) = setBool("donated", v)
    var daysUsed: Int get() = int("days_used", 0); set(v) = setInt("days_used", v)
    var lastUsedDay: Long get() = prefs.getLong("last_used_day", 0); set(v) = prefs.edit().putLong("last_used_day", v).apply()
    var donationPromptAt: Int get() = int("donation_prompt_at", 0); set(v) = setInt("donation_prompt_at", v)
    var donationPromptOff: Boolean get() = bool("donation_prompt_off", false); set(v) = setBool("donation_prompt_off", v)

    /** Alarm request codes set last time, so stale ones can be cancelled. */
    var alarmCodes: Set<String> get() = prefs.getStringSet("alarm_codes", emptySet()) ?: emptySet(); set(v) = prefs.edit().putStringSet("alarm_codes", v).apply()

    /** Feature tips (trial rules M16 to M21): the "Show tips" switch and what has been shown, closed or used. Phone only. */
    var showTips: Boolean get() = bool("show_tips", true); set(v) = setBool("show_tips", v)

    var tips: kit.core.Tips.State
        get() = kit.core.Tips.State(
            on = showTips,
            shownOn = (str("tips_shown") ?: "").split(";").filter { it.contains(":") }.associate { e ->
                val (k, v) = e.split(":", limit = 2); k to v.split(",").mapNotNull { it.toLongOrNull() }.toSet()
            },
            closed = prefs.getStringSet("tips_closed", emptySet()) ?: emptySet(),
            used = prefs.getStringSet("tips_used", emptySet()) ?: emptySet(),
        )
        set(v) {
            prefs.edit()
                .putBoolean("show_tips", v.on)
                .putString("tips_shown", v.shownOn.entries.joinToString(";") { (k, d) -> k + ":" + d.joinToString(",") })
                .putStringSet("tips_closed", v.closed)
                .putStringSet("tips_used", v.used)
                .apply()
        }

    /** Trips whose door check was finished with "Confirm at the end" (a sign that One at a time could help). */
    var confirmDoorChecks: Set<String> get() = prefs.getStringSet("confirm_door_checks", emptySet()) ?: emptySet(); set(v) = prefs.edit().putStringSet("confirm_door_checks", v).apply()
}
