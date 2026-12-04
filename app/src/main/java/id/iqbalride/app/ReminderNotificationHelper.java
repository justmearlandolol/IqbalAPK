package id.iqbalride.app;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

/**
 * Builds and posts the weekday reminder notification.
 *
 * <p>Appearance: title "Iqbal Ride", text "Take notes for today ride?",
 * actions "Yes bru" (prefill today) and "Nah" (dismiss). The small icon
 * is a monochrome white silhouette ({@code R.drawable.ic_notification});
 * the full-color launcher icon is never used as the small icon.
 */
public final class ReminderNotificationHelper {

    static final String CHANNEL_ID = "iqbal_ride_reminder";
    static final int NOTIFICATION_ID = 3001;

    private static final int REQUEST_ACTION_PREFILL = 2001;
    private static final int REQUEST_ACTION_SKIP = 2002;
    private static final int REQUEST_CONTENT_OPEN = 2003;

    private ReminderNotificationHelper() {
    }

    static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null || manager.getNotificationChannel(CHANNEL_ID) != null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.reminder_channel_desc));
        manager.createNotificationChannel(channel);
    }

    static boolean hasNotificationPermission(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        return ActivityCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Shows the reminder notification (no-op without permission). */
    static void showReminder(Context context) {
        ensureChannel(context);
        if (!hasNotificationPermission(context)) {
            return;
        }

        // Action A: "Yes bru" — open app and prefill today's Quick Record.
        Intent prefillIntent = new Intent(context, ReminderActionReceiver.class);
        prefillIntent.setAction(ReminderActionReceiver.ACTION_PREFILL_TODAY);
        PendingIntent prefillPending = PendingIntent.getBroadcast(
                context, REQUEST_ACTION_PREFILL, prefillIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // Action B: "Nah" — dismiss only, never open the app.
        Intent skipIntent = new Intent(context, ReminderActionReceiver.class);
        skipIntent.setAction(ReminderActionReceiver.ACTION_SKIP);
        PendingIntent skipPending = PendingIntent.getBroadcast(
                context, REQUEST_ACTION_SKIP, skipIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // Tapping the notification body opens the app (no prefill).
        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                context, REQUEST_CONTENT_OPEN, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF1F8FD6)
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(context.getString(R.string.reminder_text))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setShowWhen(true)
                .addAction(0, context.getString(R.string.reminder_action_yes), prefillPending)
                .addAction(0, context.getString(R.string.reminder_action_no), skipPending);

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build());
    }

    static void cancel(Context context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID);
    }
}
