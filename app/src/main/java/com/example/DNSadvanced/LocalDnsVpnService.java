package com.example.DNSadvanced;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Local VPN that captures ONLY DNS queries (a /32 route to a virtual DNS address)
 * and forwards them to plain DNS servers (UDP, custom port) or to a DNS-over-HTTPS server.
 * This app's own traffic is excluded from the VPN, so DoH requests never loop back.
 *
 * Upstream list format (from MainActivity):
 *   "H|https://host/path|443"  -> DoH
 *   "U|1.1.1.1|53"             -> plain DNS (IPv4 or IPv6)
 */
public class LocalDnsVpnService extends VpnService {
    public static final String ACTION_STOP = "com.example.DNSadvanced.ACTION_STOP";
    public static final String EXTRA_DNS = "dnsList";

    public interface StateListener { void onStateChanged(boolean running); }
    public static volatile StateListener listener;
    public static volatile boolean isRunning = false;

    private static final String TAG = "DnsVpn";
    private static final String CHANNEL_ID = "dns_vpn_channel";
    private static final int NOTIF_ID = 1;
    private static final String FAKE_DNS = "10.111.222.1";
    private static final String TUN_ADDR = "10.111.222.2";

    private static class Up {
        final boolean doh;
        final String target;
        final int port;
        Up(boolean doh, String target, int port) { this.doh = doh; this.target = target; this.port = port; }
    }

    private ParcelFileDescriptor tun;
    private Thread worker;
    private ExecutorService pool;
    private volatile List<Up> upstreams = new ArrayList<>();

    private static void setRunning(boolean r) {
        isRunning = r;
        StateListener l = listener;
        if (l != null) {
            try { l.onStateChanged(r); } catch (Exception ignored) { }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // STOP must be handled first: tear everything down and finish the service.
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopVpn();
            return START_NOT_STICKY;
        }

        startForegroundSafe();

        ArrayList<String> list = intent != null ? intent.getStringArrayListExtra(EXTRA_DNS) : null;
        if (list == null || list.isEmpty()) {
            stopVpn();
            return START_NOT_STICKY;
        }
        startVpn(list);
        if (!isRunning) stopVpn();
        return START_NOT_STICKY;
    }

    private void startForegroundSafe() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "DNS Manager Service", NotificationManager.IMPORTANCE_LOW);
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm != null) nm.createNotificationChannel(ch);
            }
            PendingIntent pi = PendingIntent.getActivity(this, 0,
                    new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);

            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(this, CHANNEL_ID)
                    : new Notification.Builder(this);
            Notification n = b.setContentTitle("DNS Manager active")
                    .setContentText("Custom DNS is running")
                    .setSmallIcon(android.R.drawable.ic_lock_lock)
                    .setContentIntent(pi)
                    .setOngoing(true)
                    .build();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Exception e) {
            Log.e(TAG, "startForeground failed", e);
        }
    }

    private static List<Up> parse(List<String> raw) {
        ArrayList<Up> out = new ArrayList<>();
        for (String s : raw) {
            if (s == null || s.length() < 5 || s.charAt(1) != '|') continue;
            int last = s.lastIndexOf('|');
            if (last <= 1) continue;
            String target = s.substring(2, last).trim();
            int port;
            try { port = Integer.parseInt(s.substring(last + 1).trim()); }
            catch (Exception e) { continue; }
            if (port < 1 || port > 65535) continue;
            char kind = s.charAt(0);
            if (kind == 'H' && target.startsWith("https://")) out.add(new Up(true, target, port));
            else if (kind == 'U' && target.matches("[0-9a-fA-F:.]+")) out.add(new Up(false, target, port));
        }
        return out;
    }

    private synchronized void startVpn(List<String> raw) {
        stopTunnel();
        try {
            List<Up> parsed = parse(raw);
            if (parsed.isEmpty()) { setRunning(false); return; }
            upstreams = parsed;

            Builder b = new Builder();
            b.setSession("DNS Manager");
            b.setMtu(1500);
            b.setBlocking(true);
            b.addAddress(TUN_ADDR, 32);
            b.addDnsServer(FAKE_DNS);
            b.addRoute(FAKE_DNS, 32);                    // only DNS goes through the tunnel
            b.addDisallowedApplication(getPackageName()); // our own DoH/HTTPS traffic bypasses the VPN

            tun = b.establish();
            if (tun == null) { setRunning(false); return; }

            pool = Executors.newFixedThreadPool(16);
            final ParcelFileDescriptor fd = tun;
            worker = new Thread(() -> runLoop(fd), "dns-vpn-loop");
            worker.start();
            setRunning(true);
        } catch (Exception e) {
            Log.e(TAG, "startVpn failed", e);
            stopTunnel();
            setRunning(false);
        }
    }

    private void runLoop(ParcelFileDescriptor fd) {
        final FileInputStream in = new FileInputStream(fd.getFileDescriptor());
        final FileOutputStream out = new FileOutputStream(fd.getFileDescriptor());
        byte[] buf = new byte[32767];
        try {
            while (!Thread.currentThread().isInterrupted()) {
                int n = in.read(buf);
                if (n < 0) break;
                if (n == 0) continue;
                handlePacket(buf, n, out);
            }
        } catch (IOException ignored) {
            // tunnel closed
        }
    }

    private void handlePacket(byte[] buf, int n, final FileOutputStream out) {
        if (n < 28) return;
        if (((buf[0] >> 4) & 0xF) != 4) return;
        int ihl = (buf[0] & 0xF) * 4;
        if (ihl < 20 || n < ihl + 8) return;
        if ((buf[9] & 0xFF) != 17) return;               // UDP only
        final int srcPort = ((buf[ihl] & 0xFF) << 8) | (buf[ihl + 1] & 0xFF);
        int dstPort = ((buf[ihl + 2] & 0xFF) << 8) | (buf[ihl + 3] & 0xFF);
        if (dstPort != 53) return;
        int udpLen = ((buf[ihl + 4] & 0xFF) << 8) | (buf[ihl + 5] & 0xFF);
        int payLen = Math.min(udpLen - 8, n - ihl - 8);
        if (payLen <= 0) return;

        final byte[] query = Arrays.copyOfRange(buf, ihl + 8, ihl + 8 + payLen);
        final byte[] srcIp = Arrays.copyOfRange(buf, 12, 16);
        final byte[] dstIp = Arrays.copyOfRange(buf, 16, 20);

        ExecutorService p = pool;
        if (p == null) return;
        try {
            p.execute(() -> {
                byte[] resp = forward(query);
                if (resp != null) writeResponse(out, dstIp, srcIp, srcPort, resp);
            });
        } catch (Exception ignored) { }
    }

    private byte[] forward(byte[] query) {
        for (Up up : upstreams) {
            byte[] r = up.doh ? queryDoh(up, query) : queryUdp(up, query);
            if (r != null) return r;
        }
        return null;
    }

    private byte[] queryUdp(Up up, byte[] query) {
        DatagramSocket s = null;
        try {
            s = new DatagramSocket();
            protect(s);
            s.setSoTimeout(2000);
            s.connect(InetAddress.getByName(up.target), up.port); // literal IP, no lookup
            s.send(new DatagramPacket(query, query.length));
            byte[] rb = new byte[4096];
            DatagramPacket rp = new DatagramPacket(rb, rb.length);
            s.receive(rp);
            return Arrays.copyOf(rb, rp.getLength());
        } catch (Exception e) {
            return null;
        } finally {
            if (s != null) s.close();
        }
    }

    private byte[] queryDoh(Up up, byte[] query) {
        try {
            URL u = new URL(up.target);
            if (up.port != 443 && u.getPort() == -1) {
                u = new URL(u.getProtocol(), u.getHost(), up.port, u.getFile());
            }
            HttpURLConnection c = (HttpURLConnection) u.openConnection(Proxy.NO_PROXY);
            c.setRequestMethod("POST");
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(query.length);
            c.setRequestProperty("Content-Type", "application/dns-message");
            c.setRequestProperty("Accept", "application/dns-message");
            OutputStream os = c.getOutputStream();
            os.write(query);
            os.close();
            if (c.getResponseCode() != 200) return null;
            InputStream is = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] tmp = new byte[2048];
            int r;
            while ((r = is.read(tmp)) > 0 && bo.size() < 65535) bo.write(tmp, 0, r);
            is.close();
            byte[] res = bo.toByteArray();
            return res.length >= 12 ? res : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void writeResponse(FileOutputStream out, byte[] fromIp, byte[] toIp, int toPort, byte[] data) {
        int total = 28 + data.length;
        byte[] p = new byte[total];
        p[0] = 0x45;
        p[2] = (byte) (total >> 8);
        p[3] = (byte) total;
        p[8] = 64;
        p[9] = 17;
        System.arraycopy(fromIp, 0, p, 12, 4);
        System.arraycopy(toIp, 0, p, 16, 4);
        int sum = 0;
        for (int i = 0; i < 20; i += 2) sum += ((p[i] & 0xFF) << 8) | (p[i + 1] & 0xFF);
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        sum = ~sum & 0xFFFF;
        p[10] = (byte) (sum >> 8);
        p[11] = (byte) sum;
        p[20] = 0; p[21] = 53;
        p[22] = (byte) (toPort >> 8);
        p[23] = (byte) toPort;
        int ul = 8 + data.length;
        p[24] = (byte) (ul >> 8);
        p[25] = (byte) ul;
        System.arraycopy(data, 0, p, 28, data.length);
        try {
            synchronized (out) { out.write(p); }
        } catch (IOException ignored) { }
    }

    private synchronized void stopTunnel() {
        if (worker != null) { worker.interrupt(); worker = null; }
        if (pool != null) { pool.shutdownNow(); pool = null; }
        if (tun != null) {
            try { tun.close(); } catch (IOException ignored) { }
            tun = null;
        }
    }

    /** Full shutdown: close tunnel (removes the VPN key icon), remove notification, stop service. */
    private void stopVpn() {
        setRunning(false);
        stopTunnel();
        try { stopForeground(true); } catch (Exception ignored) { }
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        } catch (Exception ignored) { }
        stopSelf();
    }

    @Override
    public void onRevoke() {
        stopVpn();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        stopTunnel();
        setRunning(false);
        super.onDestroy();
    }
}
