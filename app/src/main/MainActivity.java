package com.example.DNSadvanced;

import android.Manifest;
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
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {

    private static final int VPN_REQUEST_CODE = 100;
    private LinearLayout rootLayout, listContainer;
    private TextView headerTitle, subtitleText;
    private Button masterToggleBtn, themeToggleBtn, iconPickerBtn, addDnsBtn;
    private SharedPreferences prefs;
    private ArrayList<DnsProfile> dnsProfiles = new ArrayList<>();
    private boolean isDarkMode = true;

    static class DnsProfile {
        String name, url, ipv4Primary, ipv4Secondary, ipv6Primary, ipv6Secondary;
        boolean enabled;

        DnsProfile(String name, String url, String v4P, String v4S, String v6P, String v6S, boolean enabled) {
            this.name = name;
            this.url = url;
            this.ipv4Primary = v4P;
            this.ipv4Secondary = v4S;
            this.ipv6Primary = v6P;
            this.ipv6Secondary = v6S;
            this.enabled = enabled;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            prefs = getSharedPreferences("DNS_PREFS", MODE_PRIVATE);
            isDarkMode = prefs.getBoolean("dark_mode", true);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this,
                            new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
                }
            }

            buildUI();
            loadProfiles();
            applyTheme();
        } catch (Exception e) {
            TextView errorView = new TextView(this);
            errorView.setText("Startup Error: " + e.toString());
            errorView.setTextColor(Color.RED);
            errorView.setPadding(40, 40, 40, 40);
            setContentView(errorView);
        }
    }

    private void buildUI() {
        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setPadding(32, 40, 32, 32);
        rootLayout.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Top Header Row (Title + Theme + Icon)
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(0, 0, 0, 24);

        headerTitle = new TextView(this);
        headerTitle.setText("DNS Manager");
        headerTitle.setTextSize(22);
        headerTitle.setTypeface(null, Typeface.BOLD);
        headerTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        topBar.addView(headerTitle);

        iconPickerBtn = new Button(this);
        iconPickerBtn.setText("🎨 Icon");
        iconPickerBtn.setTextSize(12);
        LinearLayout.LayoutParams iconBtnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, 100);
        iconBtnLp.setMargins(0, 0, 12, 0);
        iconPickerBtn.setLayoutParams(iconBtnLp);
        iconPickerBtn.setOnClickListener(v -> showIconPickerDialog());
        topBar.addView(iconPickerBtn);

        themeToggleBtn = new Button(this);
        themeToggleBtn.setTextSize(12);
        themeToggleBtn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, 100));
        themeToggleBtn.setOnClickListener(v -> {
            isDarkMode = !isDarkMode;
            prefs.edit().putBoolean("dark_mode", isDarkMode).apply();
            applyTheme();
        });
        topBar.addView(themeToggleBtn);

        rootLayout.addView(topBar);

        // Master Start/Stop Button
        masterToggleBtn = new Button(this);
        masterToggleBtn.setTextSize(16);
        masterToggleBtn.setTypeface(null, Typeface.BOLD);
        masterToggleBtn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 150));
        masterToggleBtn.setOnClickListener(v -> toggleMasterVpn());
        rootLayout.addView(masterToggleBtn);

        // Subtitle
        subtitleText = new TextView(this);
        subtitleText.setText("DNS Profiles (Tap card to delete):");
        subtitleText.setTextSize(15);
        subtitleText.setTypeface(null, Typeface.BOLD);
        subtitleText.setPadding(8, 32, 8, 16);
        rootLayout.addView(subtitleText);

        // Scrollable List
        ScrollView scrollView = new ScrollView(this);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(listContainer);
        rootLayout.addView(scrollView);

        // Add Custom DNS Button
        addDnsBtn = new Button(this);
        addDnsBtn.setText("+ Add Custom DNS");
        addDnsBtn.setTextSize(15);
        addDnsBtn.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams addBtnParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 130);
        addBtnParams.setMargins(0, 20, 0, 0);
        addDnsBtn.setLayoutParams(addBtnParams);
        addDnsBtn.setOnClickListener(v -> showAddDnsDialog());
        rootLayout.addView(addDnsBtn);

        setContentView(rootLayout);
    }

    private GradientDrawable makeRoundedBg(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusDp * getResources().getDisplayMetrics().density);
        if (strokeColor != 0) {
            gd.setStroke(2, strokeColor);
        }
        return gd;
    }

    private void applyTheme() {
        int bgColor = isDarkMode ? Color.parseColor("#121212") : Color.parseColor("#F5F7FA");
        int textColor = isDarkMode ? Color.parseColor("#FFFFFF") : Color.parseColor("#111827");
        int subColor = isDarkMode ? Color.parseColor("#9CA3AF") : Color.parseColor("#4B5563");
        int chipBg = isDarkMode ? Color.parseColor("#262626") : Color.parseColor("#E5E7EB");

        rootLayout.setBackgroundColor(bgColor);
        headerTitle.setTextColor(textColor);
        subtitleText.setTextColor(subColor);

        themeToggleBtn.setText(isDarkMode ? "☀️ Day" : "🌙 Dark");
        themeToggleBtn.setTextColor(textColor);
        themeToggleBtn.setBackground(makeRoundedBg(chipBg, 0, 10));

        iconPickerBtn.setTextColor(textColor);
        iconPickerBtn.setBackground(makeRoundedBg(chipBg, 0, 10));

        addDnsBtn.setBackground(makeRoundedBg(Color.parseColor("#2563EB"), 0, 12));
        addDnsBtn.setTextColor(Color.WHITE);

        updateMasterButtonUI();
        renderList();
    }

    private void showIconPickerDialog() {
        String[] icons = {
                "🔵 Blue Shield (Default)",
                "⚫ Cyber Dark & Neon",
                "🟢 Emerald Green Shield"
        };
        String[] aliases = {
                "com.example.DNSadvanced.IconBlue",
                "com.example.DNSadvanced.IconDark",
                "com.example.DNSadvanced.IconGreen"
        };

        new AlertDialog.Builder(this)
                .setTitle("Choose Home Screen Icon")
                .setItems(icons, (dialog, which) -> {
                    switchAppIcon(aliases[which], aliases);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void switchAppIcon(String activeAlias, String[] allAliases) {
        try {
            PackageManager pm = getPackageManager();
            for (String alias : allAliases) {
                int state = alias.equals(activeAlias)
                        ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
                pm.setComponentEnabledSetting(
                        new ComponentName(this, alias),
                        state,
                        PackageManager.DONT_KILL_APP);
            }
            Toast.makeText(this, "App icon updated! It will appear on home screen shortly.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Icon Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void loadProfiles() {
        dnsProfiles.clear();
        String savedJson = prefs.getString("profiles_list", null);
        if (savedJson == null) {
            dnsProfiles.add(new DnsProfile("Cloudflare DNS", "https://cloudflare-dns.com/dns-query", "1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001", true));
            dnsProfiles.add(new DnsProfile("AdGuard AdBlock DNS", "https://dns.adguard.com/dns-query", "94.140.14.14", "94.140.14.15", "2a00:5881::8081", "2a00:5881::8082", false));
            dnsProfiles.add(new DnsProfile("Google Public DNS", "https://dns.google/dns-query", "8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844", false));
            dnsProfiles.add(new DnsProfile("Quad9 Security", "https://dns.quad9.net/dns-query", "9.9.9.9", "149.112.112.112", "2620:fe::fe", "2620:fe::9", false));
            saveProfiles();
        } else {
            try {
                JSONArray arr = new JSONArray(savedJson);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    dnsProfiles.add(new DnsProfile(
                            o.getString("name"), o.getString("url"),
                            o.getString("v4p"), o.getString("v4s"),
                            o.getString("v6p"), o.getString("v6s"),
                            o.getBoolean("enabled")));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void saveProfiles() {
        try {
            JSONArray arr = new JSONArray();
            for (DnsProfile p : dnsProfiles) {
                JSONObject o = new JSONObject();
                o.put("name", p.name);
                o.put("url", p.url);
                o.put("v4p", p.ipv4Primary);
                o.put("v4s", p.ipv4Secondary);
                o.put("v6p", p.ipv6Primary);
                o.put("v6s", p.ipv6Secondary);
                o.put("enabled", p.enabled);
                arr.put(o);
            }
            prefs.edit().putString("profiles_list", arr.toString()).apply();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void renderList() {
        listContainer.removeAllViews();
        int cardBg = isDarkMode ? Color.parseColor("#1E1E1E") : Color.parseColor("#FFFFFF");
        int borderCol = isDarkMode ? Color.parseColor("#333333") : Color.parseColor("#E5E7EB");
        int titleCol = isDarkMode ? Color.parseColor("#F9FAFB") : Color.parseColor("#111827");
        int subCol = isDarkMode ? Color.parseColor("#9CA3AF") : Color.parseColor("#6B7280");

        for (int i = 0; i < dnsProfiles.size(); i++) {
            DnsProfile p = dnsProfiles.get(i);
            final int index = i;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(32, 28, 32, 28);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 10, 0, 10);
            card.setLayoutParams(lp);
            card.setBackground(makeRoundedBg(cardBg, borderCol, 14));

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

            TextView title = new TextView(this);
            title.setText(p.name);
            title.setTextSize(17);
            title.setTypeface(null, Typeface.BOLD);
            title.setTextColor(titleCol);

            TextView details = new TextView(this);
            details.setText("Primary: " + p.ipv4Primary + "  •  Secondary: " + p.ipv4Secondary);
            details.setTextSize(13);
            details.setTextColor(subCol);
            details.setPadding(0, 6, 0, 0);

            textCol.addView(title);
            textCol.addView(details);

            textCol.setOnClickListener(v -> {
                new AlertDialog.Builder(this)
                        .setTitle("Delete " + p.name + "?")
                        .setMessage("Do you want to remove this DNS profile?")
                        .setPositiveButton("Delete", (d, w) -> {
                            dnsProfiles.remove(index);
                            saveProfiles();
                            renderList();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });

            Switch toggle = new Switch(this);
            toggle.setChecked(p.enabled);
            toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                dnsProfiles.get(index).enabled = isChecked;
                saveProfiles();
            });

            card.addView(textCol);
            card.addView(toggle);
            listContainer.addView(card);
        }
    }

    private void showAddDnsDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 24, 48, 24);

        final EditText etName = new EditText(this);
        etName.setHint("Profile Name (e.g. NextDNS)");
        layout.addView(etName);

        final EditText etV4P = new EditText(this);
        etV4P.setHint("Primary DNS IPv4 (e.g. 45.90.28.0)");
        layout.addView(etV4P);

        final EditText etV4S = new EditText(this);
        etV4S.setHint("Secondary DNS IPv4 (Optional)");
        layout.addView(etV4S);

        new AlertDialog.Builder(this)
                .setTitle("Add Custom DNS")
                .setView(layout)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String v4p = etV4P.getText().toString().trim();
                    String v4s = etV4S.getText().toString().trim();
                    if (!name.isEmpty() && !v4p.isEmpty()) {
                        dnsProfiles.add(new DnsProfile(name, "", v4p, v4s.isEmpty() ? v4p : v4s, "::1", "::1", true));
                        saveProfiles();
                        renderList();
                    } else {
                        Toast.makeText(this, "Name and Primary IP are required", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void toggleMasterVpn() {
        try {
            if (LocalDnsVpnService.isRunning) {
                Intent intent = new Intent(this, LocalDnsVpnService.class);
                intent.setAction("STOP");
                startService(intent);
                LocalDnsVpnService.isRunning = false;
                updateMasterButtonUI();
                Toast.makeText(this, "DNS Disconnected", Toast.LENGTH_SHORT).show();
            } else {
                ArrayList<String> activeDnsServers = getSelectedDnsList();
                if (activeDnsServers.isEmpty()) {
                    Toast.makeText(this, "Turn ON at least one DNS switch first!", Toast.LENGTH_LONG).show();
                    return;
                }
                Intent vpnIntent = VpnService.prepare(this);
                if (vpnIntent != null) {
                    startActivityForResult(vpnIntent, VPN_REQUEST_CODE);
                } else {
                    onActivityResult(VPN_REQUEST_CODE, RESULT_OK, null);
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "VPN Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private ArrayList<String> getSelectedDnsList() {
        ArrayList<String> list = new ArrayList<>();
        for (DnsProfile p : dnsProfiles) {
            if (p.enabled) {
                list.add(p.ipv4Primary);
                if (p.ipv4Secondary != null && !p.ipv4Secondary.isEmpty()) {
                    list.add(p.ipv4Secondary);
                }
            }
        }
        return list;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VPN_REQUEST_CODE && resultCode == RESULT_OK) {
            startDnsVpnService();
        }
    }

    private void startDnsVpnService() {
        ArrayList<String> activeDnsServers = getSelectedDnsList();
        if (activeDnsServers.isEmpty()) return;

        Intent intent = new Intent(this, LocalDnsVpnService.class);
        intent.putStringArrayListExtra("dnsList", activeDnsServers);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        LocalDnsVpnService.isRunning = true;
        updateMasterButtonUI();
        Toast.makeText(this, "DNS Active & Protected!", Toast.LENGTH_SHORT).show();
    }

    private void updateMasterButtonUI() {
        if (LocalDnsVpnService.isRunning) {
            masterToggleBtn.setText("● DNS CONNECTED (Tap to STOP)");
            masterToggleBtn.setBackground(makeRoundedBg(Color.parseColor("#DC2626"), 0, 14));
            masterToggleBtn.setTextColor(Color.WHITE);
        } else {
            masterToggleBtn.setText("○ DNS DISCONNECTED (Tap to START)");
            masterToggleBtn.setBackground(makeRoundedBg(Color.parseColor("#16A34A"), 0, 14));
            masterToggleBtn.setTextColor(Color.WHITE);
        }
    }
}
