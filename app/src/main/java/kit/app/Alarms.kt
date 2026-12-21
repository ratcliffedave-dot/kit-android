package kit.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kit.core.Jobs
import kit.core.Store
import java.time.LocalDate
import java.time.ZoneId

/**
 * Before-you-go reminders, each at the moment you can act on it, and the "still to pack" nudge 2 days before.
 * Set again after every change, restart, update and clock change. Inexact alarms are enough here (a job
 * due "4 weeks before" doesn't need the minute), so no special permission is asked for.
 */
object Alarms {
    const val CHANNEL = "trip-reminders"
    const val ACTION_FIRE = "kit.FIRE"
    const val ACTION_DONE = "kit.DONE"
    const val EXTRA_TRIP = "trip"
    const val EXTRA_JOB = "job"
    const val EXTRA_OPEN = "open"

    fun notificationsAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun createChannel(context: Context) {
        val ch = NotificationChannel(CHANNEL, "Trip reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Before-you-go jobs and the still-to-pack reminder"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun code(tripId: String, job: String) = (tripId + "/" + job).hashCode()

    private fun pending(context: Context, action: String, tripId: String, job: String, slot: Int): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).setAction(action).putExtra(EXTRA_TRIP, tripId).putExtra(EXTRA_JOB, job)
        return PendingIntent.getBroadcast(context, code(tripId, job) * 4 + slot, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun millis(epochMinute: Long): Long =
        LocalDate.ofEpochDay(Math.floorDiv(epochMinute, 1440L)).atStartOfDay(ZoneId.systemDefault()).plusMinutes(Math.floorMod(epochMinute, 1440L)).toInstant().toEpochMilli()

    fun rescheduleAll(context: Context, store: Store) {
        val settings = Settings(context)
        val am = context.getSystemService(AlarmManager::class.java)
        val now = Repo.nowEpochMinute()
        val today = Repo.today()
        val wanted = HashMap<String, Pair<Pair<String, String>, Long>>()
        if (settings.reminders) {
            for (t in store.trips.filter { !it.reviewed && it.end >= today }) {
                for ((job, at) in Jobs.alarms(store, t, now)) wanted["${t.id}/$job"] = (t.id to job) to at
            }
        }
        // Cancel alarms that are no longer wanted (a trip deleted, a job done, reminders turned off).
        for (old in settings.alarmCodes - wanted.keys) {
            val (trip, job) = old.split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            am.cancel(pending(context, ACTION_FIRE, trip, job, 0))
        }
        for ((_, v) in wanted) {
            val (ids, at) = v
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(at), pending(context, ACTION_FIRE, ids.first, ids.second, 0))
        }
        settings.alarmCodes = wanted.keys
    }

    fun show(context: Context, store: Store, tripId: String, job: String) {
        if (!notificationsAllowed(context) || !Settings(context).reminders) return
        val t = store.trip(tripId) ?: return
        val now = Repo.nowEpochMinute()
        val (text, open) = if (job == "nudge") {
            (Jobs.nudgeText(t) ?: return) to "pack"
        } else {
            val j = Jobs.forTrip(store, t, now).firstOrNull { it.key == job } ?: return
            if (j.state == Jobs.State.DONE) return
            j.text to if (job == "door") "door" else "jobs"
        }
        val tap = PendingIntent.getActivity(
            context, code(tripId, job) * 4 + 2,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_TRIP, tripId).putExtra(EXTRA_OPEN, open)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFF1D3A6E.toInt())
            .setContentTitle(t.name)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (job != "nudge" && job != "door") b.addAction(0, "Done", pending(context, ACTION_DONE, tripId, job, 1))
        try {
            NotificationManagerCompat.from(context).notify(code(tripId, job), b.build())
        } catch (e: SecurityException) {
            // Notifications were turned off between the check and now.
        }
    }

    fun clear(context: Context, tripId: String, job: String) = NotificationManagerCompat.from(context).cancel(code(tripId, job))
}

/** Shows reminders when their alarm fires, and handles the Done button. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as KitApp
        val trip = intent.getStringExtra(Alarms.EXTRA_TRIP) ?: return
        val job = intent.getStringExtra(Alarms.EXTRA_JOB) ?: return
        when (intent.action) {
            Alarms.ACTION_FIRE -> Alarms.show(context, app.repo.store.value, trip, job)
            Alarms.ACTION_DONE -> {
                Alarms.clear(context, trip, job)
                app.repo.update { s -> s.trip(trip)?.let { t -> if (job in t.jobsDone) s else s.withTrip(Jobs.toggle(t, job)) } ?: s }
            }
        }
    }
}

/** Sets every reminder again after a restart, update or clock change. */
class RescheduleReceiver : BroadcastReceiver() {
    private val actions = setOf(
        Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in actions) return
        val app = context.applicationContext as KitApp
        Alarms.rescheduleAll(context, app.repo.store.value)
    }
}
