package nz.oi.listen;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.text.format.DateFormat;
import java.util.Date;

final class Notices {
    static final String EVENTS = "speech";
    static final int STATUS = 10, EVENT = 11;
    private final Context context;
    private final NotificationManager manager;

    Notices(Context context) {
        this.context = context;
        manager = context.getSystemService(NotificationManager.class);
        var status = new NotificationChannel("listening", "Listening status", NotificationManager.IMPORTANCE_LOW);
        status.setSound(null, null);
        var speech = new NotificationChannel(EVENTS, "Speech alerts", NotificationManager.IMPORTANCE_DEFAULT);
        speech.setDescription("Nearby voices and optional English transcripts");
        speech.setSound(null, null);
        speech.enableVibration(false);
        manager.createNotificationChannel(status);
        manager.createNotificationChannel(speech);
    }

    boolean allowed() {
        return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                && manager.areNotificationsEnabled()
                && manager.getNotificationChannel(EVENTS).getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    private Notification.Builder base(String channel) {
        return new Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.signal).setColor(0xff5944cc)
                .setContentIntent(PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE));
    }

    private Notification.Action button(String name, String action) {
        Intent intent = new Intent(context, ListenService.class).setAction(action);
        return new Notification.Action.Builder(null, name,
                PendingIntent.getService(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)).build();
    }

    Notification status(boolean snoozed) {
        return base("listening").setOngoing(true).setShowWhen(false).setLocalOnly(true)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentTitle(snoozed ? "Oi is snoozed" : "Oi is listening")
                .setContentText(snoozed ? "Microphone is off" : "Phone microphone · on-device detection")
                .addAction(snoozed ? button("Resume", "resume") : button("Snooze 5 min", "5"))
                .addAction(button("Stop", "stop")).build();
    }

    void speech(long time, String words, boolean test, boolean listening) {
        if (!allowed()) return;
        if (words != null && java.util.Arrays.stream(manager.getActiveNotifications())
                .noneMatch(n -> n.getId() == EVENT && n.getNotification().when == time)) return;
        String message = words != null ? words : test ? "This is how a speech alert looks." : "Someone may be calling you.";
        var alert = base(EVENTS).setContentTitle((test ? "Test alert" : "Speech detected") + " · " +
                DateFormat.getTimeFormat(context).format(new Date(time)))
                .setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message))
                .setVisibility(Notification.VISIBILITY_PRIVATE).setShowWhen(true).setWhen(time)
                .setOnlyAlertOnce(words != null).setAutoCancel(true).setLocalOnly(false)
                .setCategory(Notification.CATEGORY_EVENT);
        if (listening) alert.addAction(button("Snooze 5 min", "5")).addAction(button("15 min", "15"));
        manager.notify(EVENT, alert.build());
    }

    void dismiss() { manager.cancel(EVENT); }

    void interrupted(String problem) {
        if (allowed()) manager.notify(12, base("listening").setLocalOnly(true)
                .setContentTitle("Oi stopped listening").setContentText(problem)
                .setStyle(new Notification.BigTextStyle().bigText(problem)).setAutoCancel(true).build());
    }

    void clearIssue() { manager.cancel(12); }

    static void buzz(Context context, int style) {
        Vibrator motor = context.getSystemService(VibratorManager.class).getDefaultVibrator();
        long[] timing = switch (style) {
            case 1 -> new long[]{0, 350};
            case 2 -> new long[]{0, 75, 80, 75, 80, 135};
            default -> new long[]{0, 115, 120, 155};
        };
        motor.vibrate(VibrationEffect.createWaveform(timing, -1),
                new VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_NOTIFICATION).build());
    }
}
