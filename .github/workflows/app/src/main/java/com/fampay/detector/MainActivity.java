package com.fampay.detector;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

public class MainActivity extends Activity {

    private LinearLayout linearRoot;
    private BroadcastReceiver uiReceiver;
    private TextView logFeedTv;
    private TextView[] statValues;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(0xFF090D16);
            getWindow().setNavigationBarColor(0xFF090D16);
        }

        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 101);
            }
        }

        final SharedPreferences prefs = getSharedPreferences(FamPayListener.PREFS_NAME, MODE_PRIVATE);
        final float dp = getResources().getDisplayMetrics().density;

        linearRoot = new LinearLayout(this);
        linearRoot.setOrientation(LinearLayout.VERTICAL);
        linearRoot.setBackgroundColor(0xFF090D16);
        setContentView(linearRoot);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));
        scrollView.setFillViewport(true);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * dp);
        container.setPadding(pad, (int) (22 * dp), pad, (int) (28 * dp));
        scrollView.addView(container);
        linearRoot.addView(scrollView);

        final int bgCard = 0xFF131B2E;
        final int strokeCard = 0xFF23304D;

        // HEADER
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(-1, -2);
        headerLp.bottomMargin = (int) (16 * dp);
        headerRow.setLayoutParams(headerLp);

        TextView titleTv = new TextView(this);
        titleTv.setText("UPI Multi-Detector");
        titleTv.setTextColor(0xFFF8FAFC);
        titleTv.setTextSize(21);
        titleTv.setTypeface(null, Typeface.BOLD);
        titleTv.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        headerRow.addView(titleTv);

        TextView statusBadge = new TextView(this);
        statusBadge.setTag("status_badge");
        statusBadge.setText("CHECKING");
        statusBadge.setTextSize(11);
        statusBadge.setTypeface(null, Typeface.BOLD);
        statusBadge.setPadding((int) (12 * dp), (int) (6 * dp), (int) (12 * dp), (int) (6 * dp));
        headerRow.addView(statusBadge);
        container.addView(headerRow);

        // STATS ROW
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(-1, -2);
        statsLp.bottomMargin = (int) (14 * dp);
        statsRow.setLayoutParams(statsLp);

        statValues = new TextView[3];
        String[] statLabels = {"CAUGHT", "SYNCED", "QUEUE"};
        int[] statColors = {0xFFFACC15, 0xFF22C55E, 0xFF38BDF8};

        for (int i = 0; i < 3; i++) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setPadding((int) (8 * dp), (int) (14 * dp), (int) (8 * dp), (int) (14 * dp));

            GradientDrawable boxBg = new GradientDrawable();
            boxBg.setColor(bgCard);
            boxBg.setCornerRadius(14 * dp);
            boxBg.setStroke((int) (1 * dp), strokeCard);
            box.setBackground(boxBg);

            LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i < 2) boxLp.rightMargin = (int) (8 * dp);
            box.setLayoutParams(boxLp);

            TextView valTv = new TextView(this);
            valTv.setText("0");
            valTv.setTextColor(statColors[i]);
            valTv.setTextSize(20);
            valTv.setTypeface(null, Typeface.BOLD);
            statValues[i] = valTv;

            TextView lblTv = new TextView(this);
            lblTv.setText(statLabels[i]);
            lblTv.setTextColor(0xFF94A3B8);
            lblTv.setTextSize(10);
            lblTv.setTypeface(null, Typeface.BOLD);

            box.addView(valTv);
            box.addView(lblTv);
            statsRow.addView(box);
        }
        container.addView(statsRow);

        // ACTIVE APPS TOGGLE CARD (FamApp + super.money)
        LinearLayout appsCard = new LinearLayout(this);
        appsCard.setOrientation(LinearLayout.VERTICAL);
        appsCard.setPadding((int) (16 * dp), (int) (14 * dp), (int) (16 * dp), (int) (14 * dp));
        GradientDrawable appsBg = new GradientDrawable();
        appsBg.setColor(bgCard);
        appsBg.setCornerRadius(16 * dp);
        appsBg.setStroke((int) (1 * dp), strokeCard);
        appsCard.setBackground(appsBg);
        LinearLayout.LayoutParams appsLp = new LinearLayout.LayoutParams(-1, -2);
        appsLp.bottomMargin = (int) (14 * dp);
        appsCard.setLayoutParams(appsLp);

        TextView appsTitle = new TextView(this);
        appsTitle.setText("MONITORED UPI APPS (2 ACTIVE)");
        appsTitle.setTextColor(0xFF94A3B8);
        appsTitle.setTextSize(11);
        appsTitle.setTypeface(null, Typeface.BOLD);
        appsTitle.setPadding(0, 0, 0, (int) (10 * dp));
        appsCard.addView(appsTitle);

        // Row 1: FamApp Switch
        LinearLayout famRow = new LinearLayout(this);
        famRow.setOrientation(LinearLayout.HORIZONTAL);
        famRow.setGravity(Gravity.CENTER_VERTICAL);
        famRow.setPadding(0, (int) (4 * dp), 0, (int) (8 * dp));

        TextView famLbl = new TextView(this);
        famLbl.setText("1. FamApp / FamPay (@fam)");
        famLbl.setTextColor(0xFFF8FAFC);
        famLbl.setTextSize(14);
        famLbl.setTypeface(null, Typeface.BOLD);
        famLbl.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

        Switch famSwitch = new Switch(this);
        famSwitch.setChecked(prefs.getBoolean("enable_fampay", true));
        famSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean("enable_fampay", isChecked).apply();
                Toast.makeText(getApplicationContext(), "FamApp Detector: " + (isChecked ? "ON" : "OFF"), Toast.LENGTH_SHORT).show();
            }
        });
        famRow.addView(famLbl);
        famRow.addView(famSwitch);
        appsCard.addView(famRow);

        // Row 2: super.money Switch
        LinearLayout superRow = new LinearLayout(this);
        superRow.setOrientation(LinearLayout.HORIZONTAL);
        superRow.setGravity(Gravity.CENTER_VERTICAL);
        superRow.setPadding(0, (int) (6 * dp), 0, (int) (2 * dp));

        TextView superLbl = new TextView(this);
        superLbl.setText("2. super.money (Direct Bank)");
        superLbl.setTextColor(0xFF38BDF8);
        superLbl.setTextSize(14);
        superLbl.setTypeface(null, Typeface.BOLD);
        superLbl.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

        Switch superSwitch = new Switch(this);
        superSwitch.setChecked(prefs.getBoolean("enable_supermoney", true));
        superSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean("enable_supermoney", isChecked).apply();
                Toast.makeText(getApplicationContext(), "super.money Detector: " + (isChecked ? "ON" : "OFF"), Toast.LENGTH_SHORT).show();
            }
        });
        superRow.addView(superLbl);
        superRow.addView(superSwitch);
        appsCard.addView(superRow);

        container.addView(appsCard);

        // WEBHOOK CONFIG CARD
        LinearLayout configCard = new LinearLayout(this);
        configCard.setOrientation(LinearLayout.VERTICAL);
        configCard.setPadding((int) (16 * dp), (int) (16 * dp), (int) (16 * dp), (int) (16 * dp));
        GradientDrawable cfgBg = new GradientDrawable();
        cfgBg.setColor(bgCard);
        cfgBg.setCornerRadius(16 * dp);
        cfgBg.setStroke((int) (1 * dp), strokeCard);
        configCard.setBackground(cfgBg);
        LinearLayout.LayoutParams cfgLp = new LinearLayout.LayoutParams(-1, -2);
        cfgLp.bottomMargin = (int) (14 * dp);
        configCard.setLayoutParams(cfgLp);

        TextView cfgTitle = new TextView(this);
        cfgTitle.setText("WEBHOOK CONFIGURATION");
        cfgTitle.setTextColor(0xFF94A3B8);
        cfgTitle.setTextSize(11);
        cfgTitle.setTypeface(null, Typeface.BOLD);
        cfgTitle.setPadding(0, 0, 0, (int) (10 * dp));
        configCard.addView(cfgTitle);

        GradientDrawable inputBg1 = new GradientDrawable();
        inputBg1.setColor(0xFF090D16);
        inputBg1.setCornerRadius(10 * dp);
        inputBg1.setStroke((int) (1 * dp), 0xFF334155);

        final EditText urlInput = new EditText(this);
        urlInput.setHint("https://newyonoapk.in/fampay/webhook.php");
        urlInput.setHintTextColor(0xFF64748B);
        urlInput.setTextColor(0xFFF8FAFC);
        urlInput.setTextSize(14);
        urlInput.setSingleLine(true);
        urlInput.setPadding((int) (14 * dp), (int) (12 * dp), (int) (14 * dp), (int) (12 * dp));
        urlInput.setBackground(inputBg1);
        urlInput.setText(prefs.getString("webhook_url", ""));
        LinearLayout.LayoutParams inLp1 = new LinearLayout.LayoutParams(-1, -2);
        inLp1.bottomMargin = (int) (10 * dp);
        urlInput.setLayoutParams(inLp1);
        configCard.addView(urlInput);

        GradientDrawable inputBg2 = new GradientDrawable();
        inputBg2.setColor(0xFF090D16);
        inputBg2.setCornerRadius(10 * dp);
        inputBg2.setStroke((int) (1 * dp), 0xFF334155);

        final EditText secretInput = new EditText(this);
        secretInput.setHint("Secret API Key");
        secretInput.setHintTextColor(0xFF64748B);
        secretInput.setTextColor(0xFFF8FAFC);
        secretInput.setTextSize(14);
        secretInput.setSingleLine(true);
        secretInput.setPadding((int) (14 * dp), (int) (12 * dp), (int) (14 * dp), (int) (12 * dp));
        secretInput.setBackground(inputBg2);
        secretInput.setText(prefs.getString("secret_key", ""));
        LinearLayout.LayoutParams inLp2 = new LinearLayout.LayoutParams(-1, -2);
        inLp2.bottomMargin = (int) (12 * dp);
        secretInput.setLayoutParams(inLp2);
        configCard.addView(secretInput);

        LinearLayout btnRow1 = new LinearLayout(this);
        btnRow1.setOrientation(LinearLayout.HORIZONTAL);

        Button saveBtn = new Button(this);
        saveBtn.setText("Save Config");
        saveBtn.setTextColor(0xFF090D16);
        saveBtn.setTextSize(13);
        saveBtn.setTypeface(null, Typeface.BOLD);
        saveBtn.setAllCaps(false);
        GradientDrawable saveBg = new GradientDrawable();
        saveBg.setColor(0xFFFACC15);
        saveBg.setCornerRadius(10 * dp);
        saveBtn.setBackground(saveBg);
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, (int) (44 * dp), 1f);
        saveLp.rightMargin = (int) (8 * dp);
        saveBtn.setLayoutParams(saveLp);

        Button testBtn = new Button(this);
        testBtn.setText("Test super.money");
        testBtn.setTextColor(0xFFF8FAFC);
        testBtn.setTextSize(13);
        testBtn.setTypeface(null, Typeface.BOLD);
        testBtn.setAllCaps(false);
        GradientDrawable testBg = new GradientDrawable();
        testBg.setColor(0xFF1E293B);
        testBg.setCornerRadius(10 * dp);
        testBg.setStroke((int) (1 * dp), 0xFF334155);
        testBtn.setBackground(testBg);
        testBtn.setLayoutParams(new LinearLayout.LayoutParams(0, (int) (44 * dp), 1f));

        btnRow1.addView(saveBtn);
        btnRow1.addView(testBtn);
        configCard.addView(btnRow1);
        container.addView(configCard);

        // PERMISSIONS ROW
        LinearLayout permRow = new LinearLayout(this);
        permRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams permLp = new LinearLayout.LayoutParams(-1, -2);
        permLp.bottomMargin = (int) (16 * dp);
        permRow.setLayoutParams(permLp);

        Button notifPermBtn = new Button(this);
        notifPermBtn.setText("Notification Access");
        notifPermBtn.setTextColor(0xFF38BDF8);
        notifPermBtn.setTextSize(12);
        notifPermBtn.setTypeface(null, Typeface.BOLD);
        notifPermBtn.setAllCaps(false);
        GradientDrawable npBg = new GradientDrawable();
        npBg.setColor(0xFF131B2E);
        npBg.setCornerRadius(10 * dp);
        npBg.setStroke((int) (1 * dp), 0xFF1E3A5F);
        notifPermBtn.setBackground(npBg);
        LinearLayout.LayoutParams npLp = new LinearLayout.LayoutParams(0, (int) (42 * dp), 1f);
        npLp.rightMargin = (int) (8 * dp);
        notifPermBtn.setLayoutParams(npLp);

        Button batPermBtn = new Button(this);
        batPermBtn.setText("Battery Unrestricted");
        batPermBtn.setTextColor(0xFF22C55E);
        batPermBtn.setTextSize(12);
        batPermBtn.setTypeface(null, Typeface.BOLD);
        batPermBtn.setAllCaps(false);
        GradientDrawable bpBg = new GradientDrawable();
        bpBg.setColor(0xFF131B2E);
        bpBg.setCornerRadius(10 * dp);
        bpBg.setStroke((int) (1 * dp), 0xFF14532D);
        batPermBtn.setBackground(bpBg);
        batPermBtn.setLayoutParams(new LinearLayout.LayoutParams(0, (int) (42 * dp), 1f));

        permRow.addView(notifPermBtn);
        permRow.addView(batPermBtn);
        container.addView(permRow);

        // LOGS CARD
        LinearLayout logCard = new LinearLayout(this);
        logCard.setOrientation(LinearLayout.VERTICAL);
        logCard.setPadding((int) (14 * dp), (int) (14 * dp), (int) (14 * dp), (int) (14 * dp));
        GradientDrawable logBg = new GradientDrawable();
        logBg.setColor(0xFF060911);
        logBg.setCornerRadius(14 * dp);
        logBg.setStroke((int) (1 * dp), strokeCard);
        logCard.setBackground(logBg);
        logCard.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));

        LinearLayout logHeader = new LinearLayout(this);
        logHeader.setOrientation(LinearLayout.HORIZONTAL);
        logHeader.setGravity(Gravity.CENTER_VERTICAL);
        logHeader.setPadding(0, 0, 0, (int) (8 * dp));

        TextView logTitle = new TextView(this);
        logTitle.setText("LIVE STREAM LOGS");
        logTitle.setTextColor(0xFF64748B);
        logTitle.setTextSize(11);
        logTitle.setTypeface(null, Typeface.BOLD);
        logTitle.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

        TextView clearLogTv = new TextView(this);
        clearLogTv.setText("Clear");
        clearLogTv.setTextColor(0xFFFACC15);
        clearLogTv.setTextSize(12);
        clearLogTv.setTypeface(null, Typeface.BOLD);

        logHeader.addView(logTitle);
        logHeader.addView(clearLogTv);
        logCard.addView(logHeader);

        logFeedTv = new TextView(this);
        logFeedTv.setText("Waiting for FamApp & super.money notifications...");
        logFeedTv.setTextColor(0xFFCBD5E1);
        logFeedTv.setTextSize(12);
        logFeedTv.setTypeface(Typeface.MONOSPACE);
        logFeedTv.setLineSpacing(4 * dp, 1f);
        logCard.addView(logFeedTv);
        container.addView(logCard);

        refreshDashboard(prefs);

        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.edit()
                        .putString("webhook_url", urlInput.getText().toString().trim())
                        .putString("secret_key", secretInput.getText().toString().trim())
                        .apply();
                Toast.makeText(getApplicationContext(), "Config Saved!", Toast.LENGTH_SHORT).show();
                FamPayListener.triggerQueueWorker(getApplicationContext());
            }
        });

        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.edit()
                        .putString("webhook_url", urlInput.getText().toString().trim())
                        .putString("secret_key", secretInput.getText().toString().trim())
                        .apply();
                FamPayListener.enqueuePayment(
                        getApplicationContext(),
                        "super.money",
                        "50.32",
                        "TestUser",
                        "₹50.32 received from TestUser Deposited in your Canara bank",
                        System.currentTimeMillis()
                );
            }
        });

        notifPermBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
            }
        });

        batPermBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                }
            }
        });

        clearLogTv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.edit().putString("saved_logs", "").apply();
                logFeedTv.setText("Logs cleared.");
            }
        });

        uiReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                refreshDashboard(prefs);
            }
        };

        IntentFilter filter = new IntentFilter(FamPayListener.ACTION_UI_UPDATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(uiReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(uiReceiver, filter);
        }
    }

    private void refreshDashboard(SharedPreferences prefs) {
        try {
            int caught = prefs.getInt("stat_caught", 0);
            int synced = prefs.getInt("stat_synced", 0);
            JSONArray q = new JSONArray(prefs.getString("pending_queue", "[]"));
            if (statValues != null) {
                statValues[0].setText(String.valueOf(caught));
                statValues[1].setText(String.valueOf(synced));
                statValues[2].setText(String.valueOf(q.length()));
            }
            String savedLogs = prefs.getString("saved_logs", "");
            if (logFeedTv != null) {
                logFeedTv.setText(savedLogs.isEmpty() ? "Waiting for FamApp & super.money notifications..." : savedLogs);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        SharedPreferences prefs = getSharedPreferences(FamPayListener.PREFS_NAME, MODE_PRIVATE);
        refreshDashboard(prefs);

        String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        boolean granted = enabled != null && enabled.contains(getPackageName());

        TextView badge = linearRoot.findViewWithTag("status_badge");
        if (badge != null) {
            float dp = getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(20 * dp);

            if (granted) {
                badge.setText("● ACTIVE");
                badge.setTextColor(0xFF22C55E);
                bg.setColor(0x2622C55E);
                try {
                    if (Build.VERSION.SDK_INT >= 24) {
                        NotificationListenerService.requestRebind(
                                new ComponentName(this, FamPayListener.class)
                        );
                    }
                    Intent srv = new Intent(this, FamPayListener.class);
                    if (Build.VERSION.SDK_INT >= 26) {
                        startForegroundService(srv);
                    } else {
                        startService(srv);
                    }
                    FamPayListener.triggerQueueWorker(getApplicationContext());
                } catch (Exception ignored) {
                }
            } else {
                badge.setText("● GRANT PERMISSION");
                badge.setTextColor(0xFFEF4444);
                bg.setColor(0x26EF4444);
            }
            badge.setBackground(bg);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (uiReceiver != null) {
            try {
                unregisterReceiver(uiReceiver);
            } catch (Exception ignored) {
            }
        }
    }
}
