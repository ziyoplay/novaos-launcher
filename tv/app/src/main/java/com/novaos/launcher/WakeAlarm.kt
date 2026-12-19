package com.novaos.launcher

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

/**
 * The guest's wake-up alarm: one "HH:mm" per stay, kept in [HotelSession] and reported to the panel so reception can call.
 * It rings through AlarmManager.setAlarmClock, which opens [MainActivity] with [ACTION]. One-shot: it is cleared once it rings.
 */
internal object WakeAlarm {
    const val ACTION = "com.novaos.launcher.WAKE_ALARM"

    /** The next moment the clock shows [time] ("HH:mm"): today if it is still ahead, otherwise tomorrow. */
    fun nextTrigger(now: Long, time: String): Long = Calendar.getInstance().run {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, time.substringBefore(':').toInt())
        set(Calendar.MINUTE, time.substringAfter(':').toInt())
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= now) add(Calendar.DAY_OF_MONTH, 1)
        timeInMillis
    }

    /** Schedules [time], or cancels with null. False if the TV refused the exact alarm. */
    fun schedule(context: Context, time: String?): Boolean {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return false
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (time == null) {
            alarms.cancel(open)
            return true
        }
        return try {
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(nextTrigger(System.currentTimeMillis(), time), open), open)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
