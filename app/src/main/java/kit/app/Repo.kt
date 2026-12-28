package kit.app

import android.content.Context
import kit.core.Backup
import kit.core.Content
import kit.core.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalTime

/**
 * All Kit data, in one JSON file in the app's private storage (reliability rules K1, K2):
 * every change is saved straight away, written to a temporary file first and then swapped in,
 * and the last good copy is kept as a .bak, so a crash or a full disk never loses a list.
 * On first run the ready-made lists are loaded, ready to change.
 */
class Repo(private val context: Context) {
    private val dir = context.filesDir
    private val file = File(dir, "kit.json")
    private val backup = File(dir, "kit.json.bak")
    private val lock = Any()

    /** Set if the data file was damaged and the last good copy was used instead. */
    var recoveredFromBackup = false
        private set

    /** Set if saved data was there but neither copy could be read, so the app started again with the ready-made lists. */
    var startedFresh = false
        private set

    private val _store = MutableStateFlow(load())
    val store: StateFlow<Store> = _store

    private fun load(): Store {
        var unreadable = false
        for (f in listOf(file, backup)) {
            if (!f.exists()) continue
            try {
                val s = Backup.decode(f.readText())
                if (f == backup) recoveredFromBackup = true
                return s
            } catch (e: Exception) {
                // Keep the file that couldn't be read (the next save would overwrite it), then try the next copy.
                unreadable = true
                setAside(f)
            }
        }
        startedFresh = unreadable
        return Content.starter()
    }

    /** Copies an unreadable data file to one side so it is never overwritten and could still be recovered. The newest 4 are kept. */
    private fun setAside(f: File) {
        runCatching {
            f.copyTo(File(dir, "$UNREADABLE${System.currentTimeMillis()}-${f.name}"), overwrite = true)
            dir.listFiles { x -> x.name.startsWith(UNREADABLE) }?.sortedByDescending { it.name }?.drop(4)?.forEach { it.delete() }
        }
    }

    /** Changes the data, saves it, and sets the reminders again. */
    fun update(change: (Store) -> Store): Store = synchronized(lock) {
        val before = _store.value
        val after = change(before)
        if (after != before) {
            save(after)
            _store.value = after
            Alarms.rescheduleAll(context, after)
        }
        after
    }

    /** Replaces everything (restore from a backup, or Undo). */
    fun replace(s: Store) = update { s }

    private fun save(s: Store) {
        val tmp = File(dir, "kit.json.tmp")
        // Written right through to storage before it replaces the good copy, so a power cut can't leave an empty file.
        FileOutputStream(tmp).use { out -> out.write(Backup.encode(s).toByteArray()); out.fd.sync() }
        if (file.exists()) file.copyTo(backup, overwrite = true)
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "Could not save" }
        }
    }

    companion object {
        private const val UNREADABLE = "unreadable-"

        fun today(): Long = LocalDate.now().toEpochDay()
        fun nowMinute(): Int = LocalTime.now().let { it.hour * 60 + it.minute }
        /** Minutes since the epoch, in local time (the unit trip jobs use). */
        fun nowEpochMinute(): Long = today() * 1440 + nowMinute()
    }
}
