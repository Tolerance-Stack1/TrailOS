package com.trailos.dashboard;
import android.service.notification.NotificationListenerService;
// No notification callbacks or contents are read. Solely authorizes media session access.
public class MediaAccessService extends NotificationListenerService {
    static volatile boolean connected;
    @Override public void onListenerConnected(){super.onListenerConnected();connected=true;}
    @Override public void onListenerDisconnected(){connected=false;super.onListenerDisconnected();}
    @Override public void onDestroy(){connected=false;super.onDestroy();}
}
