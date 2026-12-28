@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.time.ExperimentalTime::class)
package kit.app

import kit.core.Backup
import kit.core.Content
import kit.core.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.create
import platform.Foundation.writeToFile

/** The iPhone versions of Kit's saving and settings. Same file format as Android, so a backup moves between them. */
class Repo {
    private val file = NSHomeDirectory() + "/Documents/kit.json"
    val recoveredFromBackup = false
    private val _store = MutableStateFlow(load())
    val store: StateFlow<Store> = _store

    private fun load(): Store {
        val text = NSString.stringWithContentsOfFile(file, NSUTF8StringEncoding, null) ?: return Content.starter()
        return Backup.decode(text)
    }

    fun update(change: (Store) -> Store): Store {
        val after = change(_store.value)
        if (after != _store.value) {
            // atomically = true writes a temporary file first, then swaps it in (rule K2).
            @Suppress("CAST_NEVER_SUCCEEDS")
            check((Backup.encode(after) as NSString).writeToFile(file, true, NSUTF8StringEncoding, null)) { "Could not save" }
            _store.value = after
        }
        return after
    }

    fun replace(s: Store) = update { s }

    companion object {
        private fun local() = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        fun today(): Long = local().date.toEpochDays()
        fun nowMinute(): Int = local().let { it.hour * 60 + it.minute }
        fun nowEpochMinute(): Long = today() * 1440 + nowMinute()
    }
}

class Settings {
    private val d = NSUserDefaults.standardUserDefaults
    private fun bool(k: String, def: Boolean) = if (d.objectForKey(k) == null) def else d.boolForKey(k)

    var reminders: Boolean get() = bool("reminders", true); set(v) = d.setBool(v, "reminders")
    var packView: String get() = d.stringForKey("pack_view") ?: "LIST"; set(v) = d.setObject(v, "pack_view")
    var stepByStep: Boolean get() = bool("step_by_step", false); set(v) = d.setBool(v, "step_by_step")
    var welcomed: Boolean get() = bool("welcomed", false); set(v) = d.setBool(v, "welcomed")
    var lastBackup: Long get() = d.integerForKey("last_backup"); set(v) = d.setInteger(v, "last_backup")
    var backupFolder: String? = null
    var donated = false
    var daysUsed = 0
    var donationPromptAt = 0
    var donationPromptOff = true
    var tips = kit.core.Tips.State()
    var confirmDoorChecks: Set<String> = emptySet()
}

/** Donations aren't in the trial: the real port uses Apple's in-app purchase here. */
class Billing

class KitApp { val settings = Settings(); val repo = Repo() }
