package id.iqbalride.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * Handles the two notification actions.
 *
 * <p>{@link #ACTION_PREFILL_TODAY} ("Yes bru"): dismisses the notification
 * and brings Iqbal Ride to the foreground with a prefill request. The
 * website's Quick Record is prefilled for review — nothing is submitted
 * automatically and no record is created by this action.
 *
 * <p>{@link #ACTION_SKIP} ("Nah"): dismisses the notification only. The
 * app is not opened, no records are touched, and no further reminder is
 * shown on the same day (the next alarm is already armed for the next
 * weekday).
 */
public class ReminderActionReceiver extends BroadcastReceiver {

    static final String ACTION_PREFILL_TODAY = "id.iqbalride.app.action.PREFILL_TODAY";
    static final String ACTION_SKIP = "id.iqbalride.app.action.SKIP";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();

        if (ACTION_PREFILL_TODAY.equals(action)) {
            ReminderNotificationHelper.cancel(context);
            Intent launch = new Intent(context, MainActivity.class);
            launch.putExtra(MainActivity.EXTRA_PREFILL_TODAY, true);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            context.startActivity(launch);
        } else if (ACTION_SKIP.equals(action)) {
            ReminderNotificationHelper.cancel(context);
            SharedPreferences prefs = ReminderScheduler.prefs(context);
            prefs.edit()
                    .putString(ReminderScheduler.KEY_SKIPPED_DATE,
                            ReminderScheduler.todayKeyJakarta())
                    .apply();
            // Intentionally: no app launch, no record changes, no new alarm.
        }
    }
}
