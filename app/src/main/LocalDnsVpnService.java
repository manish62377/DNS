package com.example.DNSadvanced;

import android.content.Intent;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import java.io.IOException;
import java.util.ArrayList;

public class LocalDnsVpnService extends VpnService {
    public static boolean isRunning = false;
    private ParcelFileDescriptor vpnInterface;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopVpn();
            return START_NOT_STICKY;
        }

        ArrayList<String> dnsList = intent != null ? intent.getStringArrayListExtra("dnsList") : null;
        startVpn(dnsList);
        return START_STICKY;
    }

    private void startVpn(ArrayList<String> dnsList) {
        if (vpnInterface != null) {
            try {
                vpnInterface.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
            vpnInterface = null;
        }

        try {
            Builder builder = new Builder();
            builder.setSession("LocalDNS");
            builder.addAddress("10.0.0.2", 32);

            if (dnsList != null && !dnsList.isEmpty()) {
                for (String dns : dnsList) {
                    if (dns != null && !dns.trim().isEmpty()) {
                        builder.addDnsServer(dns.trim());
                        builder.addRoute(dns.trim(), 32);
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

    private void stopVpn() {
        isRunning = false;
        if (vpnInterface != null) {
            try {
                vpnInterface.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
            vpnInterface = null;
        }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }
}
