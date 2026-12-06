package com.example.DNSadvanced;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import java.io.IOException;
import java.util.ArrayList;

public class LocalDnsVpnService extends VpnService {
    public static boolean isRunning = false;
    private static final String CHANNEL_ID = "DNS_VPN_CHANNEL";
    private ParcelFileDescriptor vpnInterface;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopVpn();
            return START_NOT_STICKY;
        }

        startForegroundNotification();
        ArrayList<String> dnsList = intent != null ? intent.getStringArrayListExtra("dnsList") : null;
        startVpn(dnsList);
        return START_STICKY;
    }

    private void startForegroundNotification() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "DNS Manager Service", NotificationManager.IMPORTANCE_LOW);
                NotificationManager manager = getSystemService(NotificationManager.class);
                if (manager != null) manager.createNotificationChannel(channel);
            }

            Intent openIntent = new Intent(this, MainActivity.class);
            PendingIntent pendingIntent = PendingIntent.getActivity(
                    this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE);

            Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    ? new Notification.Builder(this, CHANNEL_ID)
                    : new Notification.Builder(this);

            Notification notification = builder
                    .setContentTitle("DNS Manager Active")
                    .setContentText("Custom DNS protection is running")
                    .setSmallIcon(android.R.drawable.ic_lock_lock)
                    .setContentIntent(pendingIntent)
                    .build();

            startForeground(1, notification);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void startVpn(ArrayList<String> dnsList) {
        closeInterface();
        try {
            Builder builder = new Builder();
            builder.setSession("DNS Manager");
            builder.addAddress("10.0.0.2", 32);

            if (dnsList != null && !dnsList.isEmpty()) {
                for (String dns : dnsList) {
                    if (dns != null && !dns.trim().isEmpty()) {
                        String cleanDns = dns.trim();
                        builder.addDnsServer(cleanDns);
                        if (!cleanDns.contains(":")) {
                            builder.addRoute(cleanDns, 32);
                        }
                    }
                }
            } else {
                builder.addDnsServer("1.1.1.1");
                builder.addRoute("1.1.1.1", 32);
            }

            vpnInterface = builder.establish();
            isRunning = (vpnInterface != null);
        } catch (Exception e) {
            e.printStackTrace();
            isRunning = false;
        }
    }

    private void closeInterface() {
        if (vpnInterface != null) {
            try {
                vpnInterface.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
            vpnInterface = null;
        }
    }

    private void stopVpn() {
        isRunning = false;
        closeInterface();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }
}
