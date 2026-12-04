package id.iqbalride.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * Receives the one-shot reminder alarm and system events that require
 * rescheduling (reboot, package replace, time/timezone changes).
 *
 * <p>The reminder does not depend on the WebView being open: the alarm
 * fires independently and posts a native notification.
 */
public class ReminderReceiver extends BroadcastReceiver {

    static final String ACTION_SHOW_REMINDER = "id.iqbalride.app.action.SHOW_REMINDER";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();

        if (ACTION_SHOW_REMINDER.equals(action)) {
            onReminderDue(context);
        } else if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            // System may have dropped alarms — re-arm unconditionally.
            ReminderScheduler.scheduleNext(context, true);
        }
    }

    private void onReminderDue(Context context) {
        SharedPreferences prefs = ReminderScheduler.prefs(context);
        String today = ReminderScheduler.todayKeyJakarta();

        // Defensive guard: never show more than one reminder per day
        // (e.g. if a stale alarm somehow fires twice).
        String lastShown = prefs.getString(ReminderScheduler.KEY_LAST_REMINDER_DATE, "");
        if (today.equals(lastShown)) {
            ReminderScheduler.scheduleNext(context);
            return;
        }

        ReminderNotificationHelper.showReminder(context);
        prefs.edit().putString(ReminderScheduler.KEY_LAST_REMINDER_DATE, today).apply();

        // One-shot scheduling: arm the next weekday occurrence.
        ReminderScheduler.scheduleNext(context);
    }
}
