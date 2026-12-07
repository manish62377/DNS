package com.example.DNSadvanced;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URL;
import java.util.ArrayList;

public class MainActivity extends Activity {

    private static final int REQ_VPN = 100;
    private static final int REQ_NOTIF = 101;
    private static final String PREFS = "dns_prefs";
    private static final String KEY_DARK = "dark_mode";
    private static final String KEY_PROFILES = "profiles";
    private static final String KEY_DEFAULTS_V2 = "defaults_v2_added";
    private static final String ALIAS_PREFIX = "com.example.DNSadvanced.";
    private static final String IPV4_RE =
            "^(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}$";

    static class DnsProfile {
        String name, v4p, v4s, v6p, v6s, doh, port;
        boolean enabled;
        DnsProfile(String name, String v4p, String v4s, String v6p, String v6s,
                   String doh, String port, boolean enabled) {
            this.name = name; this.v4p = v4p; this.v4s = v4s; this.v6p = v6p; this.v6s = v6s;
            this.doh = doh; this.port = port; this.enabled = enabled;
        }
    }

    static class IconOpt {
        final String alias, label;
        final int res;
        final boolean isManifestDefault;
        IconOpt(String alias, String label, int res, boolean def) {
            this.alias = alias; this.label = label; this.res = res; this.isManifestDefault = def;
        }
    }

    private final IconOpt[] icons = {
            new IconOpt("IconBlue", "Blue Shield", R.mipmap.ic_launcher, true),
            new IconOpt("IconCyber", "Cyber Dark", R.mipmap.ic_icon_cyber, false),
            new IconOpt("IconGreen", "Green Guard", R.mipmap.ic_icon_green, false),
            new IconOpt("IconSunset", "Sunset Orange", R.mipmap.ic_icon_sunset, false)
    };

    private SharedPreferences prefs;
    private final ArrayList<DnsProfile> profiles = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean dark;
    private Button masterBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        dark = prefs.getBoolean(KEY_DARK, true);
        loadProfiles();
        buildUi();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        LocalDnsVpnService.listener = running -> handler.post(this::updateMasterButton);
        updateMasterButton();
    }

    @Override
    protected void onPause() {
        LocalDnsVpnService.listener = null;
        super.onPause();
    }

    // ---------- Colors / helpers ----------
    private int cBg()   { return dark ? 0xFF0F172A : 0xFFF1F5F9; }
    private int cCard() { return dark ? 0xFF1E293B : 0xFFFFFFFF; }
    private int cText() { return dark ? 0xFFF8FAFC : 0xFF0F172A; }
    private int cSub()  { return dark ? 0xFF94A3B8 : 0xFF64748B; }
    private static final int ACCENT = 0xFF3B82F6, GREEN = 0xFF22C55E, RED = 0xFFEF4444;

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private Button makeButton(String text, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(rounded(color, 12));
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ---------- UI ----------
    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(cBg());
        scroll.setFitsSystemWindows(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("DNS Manager");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(cText());
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Only DNS traffic goes through the VPN. Your internet stays normal.");
        sub.setTextSize(13);
        sub.setTextColor(cSub());
        root.addView(sub, lp(-1, -2, 0, 4, 0, 12));

        masterBtn = makeButton("", ACCENT, v -> toggleVpn());
        masterBtn.setTextSize(18);
        root.addView(masterBtn, lp(-1, dp(60), 0, 4, 0, 8));
        updateMasterButton();

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button themeBtn = makeButton(dark ? "Day Mode" : "Dark Mode", 0xFF64748B, v -> {
            dark = !dark;
            prefs.edit().putBoolean(KEY_DARK, dark).apply();
            buildUi();
        });
        Button iconBtn = makeButton("App Icon", 0xFF8B5CF6, v -> showIconPicker());
        LinearLayout.LayoutParams half1 = new LinearLayout.LayoutParams(0, -2, 1f);
        half1.setMargins(0, 0, dp(4), 0);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, -2, 1f);
        half2.setMargins(dp(4), 0, 0, 0);
        row.addView(themeBtn, half1);
        row.addView(iconBtn, half2);
        root.addView(row, lp(-1, -2, 0, 0, 0, 8));

        root.addView(makeButton("+ Add DNS Profile", GREEN, v -> showAddDialog()),
                lp(-1, -2, 0, 0, 0, 16));

        TextView label = new TextView(this);
        label.setText("DNS Profiles");
        label.setTextSize(16);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextColor(cText());
        root.addView(label, lp(-1, -2, 0, 0, 0, 8));

        for (int i = 0; i < profiles.size(); i++) root.addView(profileCard(profiles.get(i)));

        setContentView(scroll);

        getWindow().setStatusBarColor(cBg());
        getWindow().setNavigationBarColor(cBg());
        if (Build.VERSION.SDK_INT >= 23) {
            int flags = dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26 && !dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    private View profileCard(final DnsProfile p) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(12), dp(8), dp(12));
        card.setBackground(rounded(cCard(), 14));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);

        TextView name = new TextView(this);
        name.setText(p.name);
        name.setTextSize(16);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(cText());
        info.addView(name);

        StringBuilder sb = new StringBuilder();
        append(sb, "IPv4", p.v4p, p.v4s);
        append(sb, "IPv6", p.v6p, p.v6s);
        if (!p.doh.isEmpty()) sb.append("DoH: ").append(p.doh).append("\n");
        if (!p.port.isEmpty()) sb.append("Port: ").append(p.port).append("\n");
        TextView ips = new TextView(this);
        ips.setText(sb.toString().trim());
        ips.setTextSize(12);
        ips.setTextColor(cSub());
        info.addView(ips);

        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(p.enabled);
        sw.setOnCheckedChangeListener((b, checked) -> {
            p.enabled = checked;
            saveProfiles();
            applyProfileChangeWhileRunning();
        });
        card.addView(sw);

        Button del = new Button(this);
        del.setText("✕");
        del.setTextColor(RED);
        del.setBackgroundColor(Color.TRANSPARENT);
        del.setMinWidth(0);
        del.setMinimumWidth(dp(44));
        del.setOnClickListener(v -> confirmDelete(p));
        card.addView(del);

        card.setLayoutParams(lp(-1, -2, 0, 0, 0, 10));
        return card;
    }

    private void append(StringBuilder sb, String tag, String a, String b) {
        if (!a.isEmpty() || !b.isEmpty()) {
            sb.append(tag).append(": ").append(a);
            if (!b.isEmpty()) sb.append(a.isEmpty() ? "" : ", ").append(b);
            sb.append("\n");
        }
    }

    private void updateMasterButton() {
        if (masterBtn == null) return;
        boolean on = LocalDnsVpnService.isRunning;
        masterBtn.setText(on ? "STOP DNS" : "START DNS");
        masterBtn.setBackground(rounded(on ? RED : ACCENT, 14));
    }

    private void refreshSoon() {
        handler.postDelayed(this::updateMasterButton, 300);
        handler.postDelayed(this::updateMasterButton, 1200);
    }

    // ---------- VPN control ----------
    /** Encoded upstream list for the service: "H|url|port" (DoH) and "U|ip|port" (plain DNS). */
    private ArrayList<String> collectDns() {
        ArrayList<String> out = new ArrayList<>();
        for (DnsProfile p : profiles) if (p.enabled && !p.doh.isEmpty()) {
            out.add("H|" + p.doh + "|" + (p.port.isEmpty() ? "443" : p.port));
        }
        for (DnsProfile p : profiles) if (p.enabled) {
            String port = (p.doh.isEmpty() && !p.port.isEmpty()) ? p.port : "53";
            if (!p.v4p.isEmpty()) out.add("U|" + p.v4p + "|" + port);
            if (!p.v4s.isEmpty()) out.add("U|" + p.v4s + "|" + port);
        }
        for (DnsProfile p : profiles) if (p.enabled) {
            String port = (p.doh.isEmpty() && !p.port.isEmpty()) ? p.port : "53";
            if (!p.v6p.isEmpty()) out.add("U|" + p.v6p + "|" + port);
            if (!p.v6s.isEmpty()) out.add("U|" + p.v6s + "|" + port);
        }
        return out;
    }

    private void toggleVpn() {
        if (LocalDnsVpnService.isRunning) {
            stopVpnService();
            return;
        }
        if (collectDns().isEmpty()) {
            toast("Turn on at least one DNS profile first");
            return;
        }
        Intent prep = VpnService.prepare(this);
        if (prep != null) startActivityForResult(prep, REQ_VPN);
        else startVpnService();
    }

    private void startVpnService() {
        Intent s = new Intent(this, LocalDnsVpnService.class);
        s.putStringArrayListExtra(LocalDnsVpnService.EXTRA_DNS, collectDns());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(s);
        else startService(s);
        refreshSoon();
    }

    /**
     * stopService() is not enough for a VpnService (the system keeps it bound),
     * so we send an explicit STOP command; the service closes the tunnel and calls stopSelf().
     */
    private void stopVpnService() {
        Intent s = new Intent(this, LocalDnsVpnService.class);
        s.setAction(LocalDnsVpnService.ACTION_STOP);
        startService(s);
        refreshSoon();
    }

    private void applyProfileChangeWhileRunning() {
        if (!LocalDnsVpnService.isRunning) return;
        if (collectDns().isEmpty()) stopVpnService();
        else startVpnService();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN && resultCode == RESULT_OK) startVpnService();
    }

    // ---------- Profiles ----------
    private void loadProfiles() {
        profiles.clear();
        String json = prefs.getString(KEY_PROFILES, null);
        if (json == null) {
            profiles.add(new DnsProfile("Cloudflare", "1.1.1.1", "1.0.0.1",
                    "2606:4700:4700::1111", "2606:4700:4700::1001", "", "", true));
            profiles.add(new DnsProfile("Google", "8.8.8.8", "8.8.4.4",
                    "2001:4860:4860::8888", "2001:4860:4860::8844", "", "", false));
            profiles.add(new DnsProfile("Quad9", "9.9.9.9", "149.112.112.112",
                    "2620:fe::fe", "2620:fe::9", "", "", false));
        } else {
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    profiles.add(new DnsProfile(o.optString("name"), o.optString("v4p"),
                            o.optString("v4s"), o.optString("v6p"), o.optString("v6s"),
                            o.optString("doh"), o.optString("port"), o.optBoolean("enabled")));
                }
            } catch (Exception e) {
                profiles.clear();
            }
        }
        ensureDefaultsV2();
    }

    private void ensureDefaultsV2() {
        if (prefs.getBoolean(KEY_DEFAULTS_V2, false)) return;
        for (DnsProfile p : profiles) {
            if (p.name.equals("AdGuard") && p.doh.isEmpty()) {
                p.name = "AdGuard AdBlock";
                p.doh = "https://dns.adguard-dns.com/dns-query";
            }
        }
        addIfMissing(new DnsProfile("AdGuard AdBlock", "94.140.14.14", "94.140.15.15",
                "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff",
                "https://dns.adguard-dns.com/dns-query", "", false));
        addIfMissing(new DnsProfile("CleanBrowsing Family", "185.228.168.168", "185.228.169.168",
                "2a0d:2a00:1::", "2a0d:2a00:2::",
                "https://doh.cleanbrowsing.org/doh/family-filter/", "", false));
        addIfMissing(new DnsProfile("Cloudflare Family", "1.1.1.3", "1.0.0.3",
                "2606:4700:4700::1113", "2606:4700:4700::1003",
                "https://family.cloudflare-dns.com/dns-query", "", false));
        saveProfiles();
        prefs.edit().putBoolean(KEY_DEFAULTS_V2, true).apply();
    }

    private void addIfMissing(DnsProfile np) {
        for (DnsProfile p : profiles) if (p.name.equalsIgnoreCase(np.name)) return;
        profiles.add(np);
    }

    private void saveProfiles() {
        try {
            JSONArray arr = new JSONArray();
            for (DnsProfile p : profiles) {
                JSONObject o = new JSONObject();
                o.put("name", p.name); o.put("v4p", p.v4p); o.put("v4s", p.v4s);
                o.put("v6p", p.v6p); o.put("v6s", p.v6s);
                o.put("doh", p.doh); o.put("port", p.port);
                o.put("enabled", p.enabled);
                arr.put(o);
            }
            prefs.edit().putString(KEY_PROFILES, arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    private AlertDialog.Builder dialogBuilder() {
        return new AlertDialog.Builder(this, dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    private void confirmDelete(final DnsProfile p) {
        dialogBuilder().setTitle("Delete \"" + p.name + "\"?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    boolean wasActive = p.enabled;
                    profiles.remove(p);
                    saveProfiles();
                    buildUi();
                    if (wasActive) applyProfileChangeWhileRunning();
                }).show();
    }

    private EditText field(LinearLayout parent, String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(inputType);
        parent.addView(e);
        return e;
    }

    private void showAddDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final int text = InputType.TYPE_CLASS_TEXT;
        final EditText name = field(box, "Profile name", text);
        final EditText v4p = field(box, "IPv4 primary (e.g. 1.1.1.1)", text);
        final EditText v4s = field(box, "IPv4 secondary (optional)", text);
        final EditText v6p = field(box, "IPv6 primary (e.g. 2606:4700:4700::1111)", text);
        final EditText v6s = field(box, "IPv6 secondary (optional)", text);
        final EditText doh = field(box, "DoH URL (https://..., optional)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        final EditText port = field(box, "Port (blank = 53, DoH = 443)", InputType.TYPE_CLASS_NUMBER);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);

        final AlertDialog dlg = dialogBuilder().setTitle("Add DNS profile").setView(sv)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null).create();
        dlg.show();
        // Custom click so the dialog stays open on validation errors
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            String a = v4p.getText().toString().trim(), b = v4s.getText().toString().trim();
            String c = v6p.getText().toString().trim(), d = v6s.getText().toString().trim();
            String h = doh.getText().toString().trim();
            String pt = port.getText().toString().trim();
            if (n.isEmpty()) { toast("Enter a name"); return; }
            if (a.isEmpty() && b.isEmpty() && c.isEmpty() && d.isEmpty() && h.isEmpty()) {
                toast("Enter at least one address or a DoH URL"); return;
            }
            if ((!a.isEmpty() && !isV4(a)) || (!b.isEmpty() && !isV4(b))) { toast("Invalid IPv4 address"); return; }
            if ((!c.isEmpty() && !isV6(c)) || (!d.isEmpty() && !isV6(d))) { toast("Invalid IPv6 address"); return; }
            if (!h.isEmpty() && !isHttpsUrl(h)) { toast("DoH URL must be a valid https:// link"); return; }
            if (!pt.isEmpty()) {
                int pv;
                try { pv = Integer.parseInt(pt); } catch (Exception e) { pv = -1; }
                if (pv < 1 || pv > 65535) { toast("Port must be 1-65535"); return; }
                pt = String.valueOf(pv);
            }
            profiles.add(new DnsProfile(n, a, b, c, d, h, pt, false));
            saveProfiles();
            buildUi();
            dlg.dismiss();
        });
    }

    private boolean isV4(String s) { return s.matches(IPV4_RE); }

    private boolean isV6(String s) {
        if (!s.contains(":") || !s.matches("[0-9a-fA-F:.]+")) return false;
        try {
            return InetAddress.getByName(s) instanceof Inet6Address; // literal: no network lookup
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isHttpsUrl(String s) {
        if (!s.startsWith("https://")) return false;
        try {
            String host = new URL(s).getHost();
            return host != null && !host.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- Real launcher-icon changer (activity-alias) ----------
    private ComponentName aliasComponent(int i) {
        return new ComponentName(getPackageName(), ALIAS_PREFIX + icons[i].alias);
    }

    private boolean isAliasActive(int i) {
        int st = getPackageManager().getComponentEnabledSetting(aliasComponent(i));
        return st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                || (st == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icons[i].isManifestDefault);
    }

    private void showIconPicker() {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(8), dp(16), dp(8));

        final AlertDialog[] holder = new AlertDialog[1];
        for (int i = 0; i < icons.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(rounded(dark ? 0xFF334155 : 0xFFE2E8F0, 12));

            ImageView img = new ImageView(this);
            img.setImageResource(icons[i].res);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            row.addView(img, new LinearLayout.LayoutParams(dp(60), dp(60)));

            TextView t = new TextView(this);
            t.setText(icons[i].label + (isAliasActive(i) ? "  ✓ Current" : ""));
            t.setTextSize(16);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setTextColor(cText());
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
            tp.setMargins(dp(14), 0, 0, 0);
            row.addView(t, tp);

            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                applyIcon(idx);
            });
            list.addView(row, lp(-1, -2, 0, 4, 0, 4));
        }

        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        holder[0] = dialogBuilder().setTitle("Choose app icon").setView(sv)
                .setNegativeButton("Cancel", null).show();
    }

    private void applyIcon(int idx) {
        if (isAliasActive(idx)) { toast("This icon is already active"); return; }
        try {
            PackageManager pm = getPackageManager();
            final ComponentName target = aliasComponent(idx);
            // Enable the new alias FIRST so the app always has a launcher entry.
            pm.setComponentEnabledSetting(target,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
            for (int i = 0; i < icons.length; i++) {
                if (i != idx) {
                    pm.setComponentEnabledSetting(aliasComponent(i),
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
                }
            }
            toast("Icon changed. Restarting app...");
            handler.postDelayed(() -> {
                Intent relaunch = new Intent(Intent.ACTION_MAIN);
                relaunch.addCategory(Intent.CATEGORY_LAUNCHER);
                relaunch.setComponent(target);
                relaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(relaunch);
                finishAffinity();
            }, 800);
        } catch (Exception e) {
            toast("Could not change icon on this device");
        }
    }
}
