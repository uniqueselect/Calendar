package com.uniqueselect.calendar;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

public class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL_ID = "calendar_reminders";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String title = intent.getStringExtra(ReminderHelper.EXTRA_TITLE);
        String dateYmd = intent.getStringExtra(ReminderHelper.EXTRA_DATE_YMD);
        String timeLabel = intent.getStringExtra(ReminderHelper.EXTRA_TIME_LABEL);
        String location = intent.getStringExtra(ReminderHelper.EXTRA_LOCATION);
        long eventId = intent.getLongExtra(ReminderHelper.EXTRA_EVENT_ID, 0L);

        if (title == null || title.trim().isEmpty()) title = "Calendar Event";
        StringBuilder body = new StringBuilder();
        if (timeLabel != null && !timeLabel.isEmpty()) body.append(timeLabel);
        if (dateYmd != null && !dateYmd.isEmpty()) {
            if (body.length() > 0) body.append(" · ");
            body.append(dateYmd);
        }
        if (location != null && !location.trim().isEmpty()) {
            if (body.length() > 0) body.append(" · ");
            body.append(location.trim());
        }
        if (body.length() == 0) body.append("Upcoming schedule reminder");

        showNotification(context, eventId, title, body.toString(), dateYmd);
        ReminderHelper.scheduleAll(context);
    }

    private static void showNotification(Context context, long eventId, String title, String body, String dateYmd) {
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Event Reminders", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Offline on-device calendar reminders");
            nm.createNotificationChannel(channel);
        }

        Intent open = new Intent(context, MainActivity.class);
        open.setAction(Intent.ACTION_MAIN);
        open.addCategory(Intent.CATEGORY_LAUNCHER);
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (dateYmd != null && !dateYmd.isEmpty()) {
            open.setData(Uri.parse("unique-calendar://date/" + dateYmd));
        }

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(
                context, (int) ((eventId + 9001L) & 0x7fffffff), open, flags);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.ic_menu_my_calendar)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setDefaults(Notification.DEFAULT_SOUND | Notification.DEFAULT_VIBRATE);

        nm.notify((int) ((eventId + 12000L) & 0x7fffffff), builder.build());
    }
}
