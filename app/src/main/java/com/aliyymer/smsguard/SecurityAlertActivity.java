package com.aliyymer.smsguard;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

public class SecurityAlertActivity extends Activity {
    public static final String EXTRA_TYPE = "type";
    public static final String EXTRA_MESSAGE = "message";

    private static final String ALERT_CHANNEL = "sms_guard_antitheft";
    private static final String ALARM_CHANNEL = "sms_guard_alarm";
    private static final int ALERT_NOTIFICATION_ID = 2001;
    private static final int ALARM_NOTIFICATION_ID = 2002;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                            | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.activity_security_alert);

        String type = getIntent().getStringExtra(EXTRA_TYPE);
        String message = getIntent().getStringExtra(EXTRA_MESSAGE);
        if (message == null || message.trim().isEmpty()) {
            message = "This phone is protected by SMS Guard.";
        }

        TextView title = findViewById(R.id.security_alert_title);
        TextView body = findViewById(R.id.security_alert_message);
        Button close = findViewById(R.id.security_alert_close);

        boolean alarm = "ALARM".equals(type);
        title.setText(alarm ? "🚨 REMOTE ALARM" : "🛡 PHONE PROTECTED");
        body.setText(message);

        close.setText(alarm ? "STOP ALARM" : "CLOSE");
        close.setOnClickListener(v -> {
            NotificationManager nm =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(alarm ? ALARM_NOTIFICATION_ID : ALERT_NOTIFICATION_ID);
            }
            finish();
        });
    }

    public static void showAntiTheftNotification(Context context, String message) {
        postNotification(
                context,
                ALERT_CHANNEL,
                ALERT_NOTIFICATION_ID,
                "SMS Guard • Anti-Theft Alert",
                message,
                false
        );
    }

    public static void showSimRemovalNotification(Context context, String message) {
        postNotification(
                context,
                ALERT_CHANNEL,
                2003,
                "SMS Guard • SIM Removed",
                message,
                false
        );
    }

    public static void showAlarmNotification(Context context, String message) {
        postNotification(
                context,
                ALARM_CHANNEL,
                ALARM_NOTIFICATION_ID,
                "SMS Guard • Remote Alarm",
                message,
                true
        );
    }

    private static void postNotification(
            Context context,
            String channelId,
            int notificationId,
            String title,
            String message,
            boolean alarm) {

        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        createChannel(context, channelId, alarm);

        Intent open = new Intent(context, SecurityAlertActivity.class);
        open.putExtra(EXTRA_TYPE, alarm ? "ALARM" : "ALERT");
        open.putExtra(EXTRA_MESSAGE, message);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                open,
                flags
        );

        Notification.Builder builder =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? new Notification.Builder(context, channelId)
                        : new Notification.Builder(context);

        builder.setSmallIcon(R.drawable.ic_sms_guard)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setContentIntent(pendingIntent)
                .setAutoCancel(!alarm)
                .setOngoing(alarm)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setPriority(alarm
                        ? Notification.PRIORITY_HIGH
                        : Notification.PRIORITY_DEFAULT);

        manager.notify(notificationId, builder.build());
    }

    private static void createChannel(
            Context context, String channelId, boolean alarm) {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;

        NotificationManager manager =
                context.getSystemService(NotificationManager.class);
        if (manager == null) return;

        NotificationChannel channel = new NotificationChannel(
                channelId,
                alarm ? "SMS Guard Remote Alarm" : "SMS Guard Anti-Theft",
                alarm
                        ? NotificationManager.IMPORTANCE_HIGH
                        : NotificationManager.IMPORTANCE_HIGH
        );

        channel.setDescription(
                alarm
                        ? "Urgent remote alarm notifications."
                        : "Anti-theft security alerts."
        );

        if (alarm) {
            Uri sound = RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_ALARM);
            android.media.AudioAttributes attributes =
                    new android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                            .setContentType(
                                    android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build();
            channel.setSound(sound, attributes);
            channel.enableVibration(true);
        }

        manager.createNotificationChannel(channel);
    }
}
