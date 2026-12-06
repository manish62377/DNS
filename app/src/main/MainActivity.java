package com.example.DNSadvanced;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.VpnService;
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
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {

    private static final int VPN_REQUEST_CODE = 100;
    private LinearLayout listContainer;
    private Button masterToggleBtn;
    private SharedPreferences prefs;
    private ArrayList<DnsProfile> dnsProfiles = new ArrayList<>();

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
        prefs = getSharedPreferences("DNS_PREFS", MODE_PRIVATE);

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        masterToggleBtn = new Button(this);
        masterToggleBtn.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 150));
        updateMasterButtonUI();
        masterToggleBtn.setOnClickListener(v -> toggleMasterVpn());
        rootLayout.addView(masterToggleBtn);

        TextView subtitle = new TextView(this);
        subtitle.setText("Select Active DNS Profiles:");
        subtitle.setTextSize(18);
        subtitle.setTextColor(Color.DKGRAY);
        subtitle.setPadding(40, 30, 40, 10);
        rootLayout.addView(subtitle);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(listContainer);
        rootLayout.addView(scrollView);

        FloatingActionButton fab = new FloatingActionButton(this);
        fab.setImageResource(android.R.drawable.ic_input_add);
        LinearLayout.LayoutParams fabParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fabParams.gravity = Gravity.END | Gravity.BOTTOM;
        fabParams.setMargins(0, 0, 40, 40);
        fab.setLayoutParams(fabParams);
        fab.setOnClickListener(v -> showAddDnsDialog());
        rootLayout.addView(fab);

        setContentView(rootLayout);
        loadProfiles();
        renderList();
    }

    private void loadProfiles() {
        dnsProfiles.clear();
        String savedJson = prefs.getString("profiles_list", null);
        if (savedJson == null) {
            dnsProfiles.add(new DnsProfile("AdGuard DNS", "https://dns.adguard.com/dns-query", "94.140.14.14", "94.140.14.15", "2a00:5881::8081", "2a00:5881::8082", false));
            dnsProfiles.add(new DnsProfile("Cloudflare", "https://cloudflare-dns.com/dns-query", "1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001", true));
            dnsProfiles.add(new DnsProfile("Google DNS", "https://dns.google/dns-query", "8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844", false));
            saveProfiles();
        } else {
            try {
                JSONArray arr = new JSONArray(savedJson);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    dnsProfiles.add(new DnsProfile(o.getString("name"), o.getString("url"), o.getString("v4p"), o.getString("v4s"), o.getString("v6p"), o.getString("v6s"), o.getBoolean("enabled")));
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
        for (int i = 0; i < dnsProfiles.size(); i++) {
            DnsProfile p = dnsProfiles.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setPadding(30, 30, 30, 30);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(20, 10, 20, 10);
            card.setLayoutParams(lp);
            card.setBackgroundColor(Color.LTGRAY);

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

            TextView title = new TextView(this);
            title.setText(p.name);
            title.setTextSize(18);
            title.setTextColor(Color.BLACK);

            TextView details = new TextView(this);
            details.setText("IPv4: " + p.ipv4Primary + "\nIPv6: " + p.ipv6Primary);
            details.setTextColor(Color.DKGRAY);

            textCol.addView(title);
            textCol.addView(details);

            Switch toggle = new Switch(this);
            toggle.setChecked(p.enabled);
            final int index = i;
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
        layout.setPadding(40, 20, 40, 20);

        final EditText etName = new EditText(this);
        etName.setHint("Profile Name");
        layout.addView(etName);

        final EditText etUrl = new EditText(this);
        etUrl.setHint("Server URL (HTTPS)");
        layout.addView(etUrl);

        final EditText etV4P = new EditText(this);
        etV4P.setHint("IPv4 Primary");
        layout.addView(etV4P);

        final EditText etV4S = new EditText(this);
        etV4S.setHint("IPv4 Secondary");
        layout.addView(etV4S);

        final EditText etV6P = new EditText(this);
        etV6P.setHint("IPv6 Primary (Optional)");
        layout.addView(etV6P);

        final EditText etV6S = new EditText(this);
        etV6S.setHint("IPv6 Secondary (Optional)");
        layout.addView(etV6S);

        new AlertDialog.Builder(this)
                .setTitle("Add Custom DNS")
                .setView(layout)
                .setPositiveButton("Add", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String url = etUrl.getText().toString().trim();
                    String v4p = etV4P.getText().toString().trim();
                    String v4s = etV4S.getText().toString().trim();
                    String v6p = etV6P.getText().toString().trim();
                    String v6s = etV6S.getText().toString().trim();
                    if (!name.isEmpty() && !url.isEmpty() && !v4p.isEmpty()) {
                        dnsProfiles.add(new DnsProfile(name, url, v4p, v4s, v6p.isEmpty() ? "::1" : v6p, v6s.isEmpty() ? "::1" : v6s, false));
                        saveProfiles();
                        renderList();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void toggleMasterVpn() {
        if (LocalDnsVpnService.isRunning) {
            Intent intent = new Intent(this, LocalDnsVpnService.class);
            intent.setAction("STOP");
            startService(intent);
            LocalDnsVpnService.isRunning = false;
            updateMasterButtonUI();
            Toast.makeText(this, "DNS Service Stopped", Toast.LENGTH_SHORT).show();
        } else {
            ArrayList<String> activeDnsServers = new ArrayList<>();
            for (DnsProfile p : dnsProfiles) {
                if (p.enabled) {
                    activeDnsServers.add(p.ipv4Primary);
                    activeDnsServers.add(p.ipv4Secondary);
                }
            }
            if (activeDnsServers.isEmpty()) {
                Toast.makeText(this, "Please enable at least one DNS profile!", Toast.LENGTH_LONG).show();
                return;
            }
            Intent vpnIntent = VpnService.prepare(this);
            if (vpnIntent != null) {
                startActivityForResult(vpnIntent, VPN_REQUEST_CODE);
            } else {
                onActivityResult(VPN_REQUEST_CODE, RESULT_OK, null);
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VPN_REQUEST_CODE && resultCode == RESULT_OK) {
            startDnsVpnService();
        }
    }

    private void startDnsVpnService() {
        ArrayList<String> activeDnsServers = new ArrayList<>();
        for (DnsProfile p : dnsProfiles) {
            if (p.enabled) {
                activeDnsServers.add(p.ipv4Primary);
                activeDnsServers.add(p.ipv4Secondary);
            }
        }
        if (activeDnsServers.isEmpty()) return;

        Intent intent = new Intent(this, LocalDnsVpnService.class);
        intent.putStringArrayListExtra("dnsList", activeDnsServers);
        startService(intent);
        LocalDnsVpnService.isRunning = true;
        updateMasterButtonUI();
        Toast.makeText(this, "DNS is now Active via VPN", Toast.LENGTH_LONG).show();
    }

    private void updateMasterButtonUI() {
        if (LocalDnsVpnService.isRunning) {
            masterToggleBtn.setText("• DNS ACTIVE (Tap to STOP) •");
            masterToggleBtn.setBackgroundColor(Color.RED);
            masterToggleBtn.setTextColor(Color.WHITE);
        } else {
            masterToggleBtn.setText("○ DNS OFFLINE (Tap to START) ○");
            masterToggleBtn.setBackgroundColor(Color.GREEN);
            masterToggleBtn.setTextColor(Color.BLACK);
        }
    }
}
