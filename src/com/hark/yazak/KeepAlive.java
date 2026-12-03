package com.hark.yazak;

import android.app.*;
import android.content.Intent;
import android.os.*;

public class KeepAlive extends Service {
    PowerManager.WakeLock wl;
    public IBinder onBind(Intent i) { return null; }
    public int onStartCommand(Intent i, int f, int id) {
        String ch = "yz";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(ch, "Yazak! connection", NotificationManager.IMPORTANCE_LOW));
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, ch) : new Notification.Builder(this);
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        b.setSmallIcon(R.drawable.ic).setContentTitle("Yazak! Messenger").setContentText("You are signed in").setContentIntent(pi).setOngoing(true);
        startForeground(1, b.build());
        if (wl == null) { wl = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yazak:keepalive"); wl.setReferenceCounted(false); wl.acquire(); }
        return START_STICKY;
    }
    public void onDestroy() { if (wl != null && wl.isHeld()) wl.release(); super.onDestroy(); }
}
