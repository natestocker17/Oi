package nz.oi.listen;

import android.service.notification.NotificationListenerService;

// Enables MediaSessionManager access. Oi never reads posted notifications.
public final class PlaybackAccess extends NotificationListenerService { }
