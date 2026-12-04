package id.iqbalride.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

/**
 * Schedules the recurring weekday reminder (Mon–Fri, 15:00 Asia/Jakarta)
 * using one-shot AlarmManager alarms.
 *
 * <p>Design notes:
 * <ul>
 *   <li>One-shot scheduling: after each reminder fires, the next weekday
 *       occurrence is computed and armed. This survives timezone changes
 *       because the trigger is always computed in Asia/Jakarta.</li>
 *   <li>Exact alarms are used when allowed (pre-Android 12 always;
 *       Android 12+ requires SCHEDULE_EXACT_ALARM). When exact alarms are
 *       unavailable, an inexact {@code setAndAllowWhileIdle} fallback is
 *       used instead of silently assuming permission.</li>
 *   <li>Duplicate alarms are avoided via a persisted trigger timestamp:
 *       if an alarm is already armed for a future time, scheduling is a
 *       no-op unless forced (boot / package-replaced / time-change).</li>
 *   <li>Force-stop limitation: if the user force-stops the app
 *       (Settings → Apps → Force stop), Android cancels all alarms and
 *       the reminder will not fire until the app is opened again. This is
 *       an Android platform restriction that cannot be worked around
 *       without additional permissions; opening the app reschedules.</li>
 * </ul>
 */
public final class ReminderScheduler {

    static final String PREFS_NAME = "iqbal_ride_reminder";
    static final String KEY_SCHEDULED_TRIGGER = "scheduled_trigger";
    static final String KEY_LAST_REMINDER_DATE = "last_reminder_date";
    static final String KEY_SKIPPED_DATE = "skipped_date";
    static final String KEY_EXACT_ALARM_ASKED = "exact_alarm_asked";

    static final int REQUEST_ALARM = 1001;

    private static final int REMINDER_HOUR = 15; // 15:00
    private static final TimeZone JAKARTA = TimeZone.getTimeZone("Asia/Jakarta");

    private ReminderScheduler() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Computes the next weekday (Mon–Fri) at 15:00 Asia/Jakarta strictly
     * after {@code nowMillis}. Saturday and Sunday are always skipped.
     */
    static long nextTriggerMillis(long nowMillis) {
        Calendar cal = Calendar.getInstance(JAKARTA);
        cal.setTimeInMillis(nowMillis);
        cal.set(Calendar.HOUR_OF_DAY, REMINDER_HOUR);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        while (isWeekend(cal)) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return cal.getTimeInMillis();
    }

    private static boolean isWeekend(Calendar cal) {
        int day = cal.get(Calendar.DAY_OF_WEEK);
        return day == Calendar.SATURDAY || day == Calendar.SUNDAY;
    }

    /** Today's date key (yyyy-MM-dd) in Asia/Jakarta. */
    static String todayKeyJakarta() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd");
        fmt.setTimeZone(JAKARTA);
        return fmt.format(new Date());
    }

    static boolean canScheduleExact(AlarmManager alarmManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        return alarmManager.canScheduleExactAlarms();
    }

    /**
     * Arms the next reminder alarm. Safe to call on every app start:
     * if an alarm is already armed for a future time it is left untouched.
     */
    static void scheduleNext(Context context) {
        scheduleNext(context, false);
    }

    /**
     * Arms the next reminder alarm.
     *
     * @param force when true, any existing alarm is cancelled and re-armed
     *              (used after reboot / package replace / time changes,
     *              where the system may have dropped the alarm).
     */
    static void scheduleNext(Context context, boolean force) {
        long now = System.currentTimeMillis();
        SharedPreferences prefs = prefs(context);
        long scheduled = prefs.getLong(KEY_SCHEDULED_TRIGGER, 0L);
        if (!force && scheduled > now) {
            return; // already armed for a future trigger — avoid duplicates
        }

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }

        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_SHOW_REMINDER);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, REQUEST_ALARM, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        long triggerAt = nextTriggerMillis(now);
        try {
            if (canScheduleExact(alarmManager)) {
                alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
            } else {
                // Exact alarms not granted (Android 12+): inexact fallback.
                alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
            }
        } catch (SecurityException e) {
            // Defensive: exact alarm permission revoked between check and call.
            alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
        }

        prefs.edit().putLong(KEY_SCHEDULED_TRIGGER, triggerAt).apply();
    }

    /** Cancels any armed reminder alarm. */
    static void cancel(Context context) {
        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_SHOW_REMINDER);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, REQUEST_ALARM, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarmManager.cancel(pendingIntent);
        prefs(context).edit().remove(KEY_SCHEDULED_TRIGGER).apply();
    }
}
