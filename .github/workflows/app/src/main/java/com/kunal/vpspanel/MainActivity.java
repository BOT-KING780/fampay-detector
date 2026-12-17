package com.kunal.vpspanel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final String PREFS = "VpsHostPrefs";
    private static final String KEY_URL = "panel_url";
    private static final String DEFAULT_URL = "https://allyonostation.com/apponly/";
    private static final int FILE_REQ_CODE = 2001;

    private WebView webView;
    private ProgressBar progressBar;
    private LinearLayout errorOverlay;
    private TextView errorMsgTv;
    private ValueCallback<Uri[]> fileCallback;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(0xFF060A13);
            getWindow().setNavigationBarColor(0xFF060A13);
        }

        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 101);
            }
        }

        startKeepAlive();

        float dp = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF060A13);

        // Slim native keep-alive strip
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF080D1A);
        bar.setPadding((int) (10 * dp), (int) (2 * dp), (int) (8 * dp), (int) (2 * dp));

        TextView badge = new TextView(this);
        badge.setText("● KEEP-ALIVE");
        badge.setTextColor(0xFF4ADE80);
        badge.setTextSize(10.5f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(badge);

        Button urlBtn = makeMiniBtn("URL", dp);
        Button batBtn = makeMiniBtn("Battery", dp);
        Button relBtn = makeMiniBtn("↻", dp);
        bar.addView(urlBtn);
        bar.addView(batBtn);
        bar.addView(relBtn);
        root.addView(bar);

        // Thin loading bar
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(-1, (int) (2.5f * dp)));
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar);

        // Frame for WebView + Error Overlay
        FrameLayout frame = new FrameLayout(this);
        frame.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));

        webView = new WebView(this);
        webView.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        webView.setBackgroundColor(0xFF060A13);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= 21) {
            cm.setAcceptThirdPartyCookies(webView, true);
        }

        // Error overlay (no ugly white error screen)
        errorOverlay = new LinearLayout(this);
        errorOverlay.setOrientation(LinearLayout.VERTICAL);
        errorOverlay.setGravity(Gravity.CENTER);
        errorOverlay.setBackgroundColor(0xFF060A13);
        int ep = (int) (28 * dp);
        errorOverlay.setPadding(ep, ep, ep, ep);
        errorOverlay.setVisibility(View.GONE);

        TextView errTitle = new TextView(this);
        errTitle.setText("Server Connect Nahi Hua");
        errTitle.setTextColor(0xFFF8FAFC);
        errTitle.setTextSize(19);
        errTitle.setTypeface(null, Typeface.BOLD);
        errTitle.setGravity(Gravity.CENTER);
        errorOverlay.addView(errTitle);

        errorMsgTv = new TextView(this);
        errorMsgTv.setText("Check karein ki PM2 mein vps-panel online hai aur internet chalu hai.");
        errorMsgTv.setTextColor(0xFF94A3B8);
        errorMsgTv.setTextSize(13);
        errorMsgTv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams emp = new LinearLayout.LayoutParams(-1, -2);
        emp.topMargin = (int) (8 * dp);
        emp.bottomMargin = (int) (20 * dp);
        errorMsgTv.setLayoutParams(emp);
        errorOverlay.addView(errorMsgTv);

        Button retryBtn = new Button(this);
        retryBtn.setText("Retry Connection");
        retryBtn.setTextColor(Color.WHITE);
        retryBtn.setTextSize(14);
        retryBtn.setTypeface(null, Typeface.BOLD);
        retryBtn.setAllCaps(false);
        GradientDrawable rBg = new GradientDrawable();
        rBg.setColor(0xFF0284C7);
        rBg.setCornerRadius(12 * dp);
        retryBtn.setBackground(rBg);
        retryBtn.setPadding((int) (26 * dp), (int) (12 * dp), (int) (26 * dp), (int) (12 * dp));
        retryBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                errorOverlay.setVisibility(View.GONE);
                webView.loadUrl(getCurrentUrl());
            }
        });
        errorOverlay.addView(retryBtn);

        frame.addView(webView);
        frame.addView(errorOverlay);
        root.addView(frame);
        setContentView(root);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                progressBar.setVisibility(View.GONE);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
                super.onReceivedError(view, req, err);
                if (Build.VERSION.SDK_INT >= 23 && req != null && req.isForMainFrame()) {
                    errorMsgTv.setText("Error: " + err.getDescription() + "\nCheck vps-panel status & internet.");
                    errorOverlay.setVisibility(View.VISIBLE);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress < 100) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                } else {
                    progressBar.setVisibility(View.GONE);
                }
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    Intent i = params.createIntent();
                    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(i, FILE_REQ_CODE);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        urlBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showUrlDialog(); }
        });

        batBtn.setOnClickListener(new View.OnClickListener() {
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

        relBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                errorOverlay.setVisibility(View.GONE);
                webView.reload();
            }
        });

        webView.loadUrl(getCurrentUrl());
    }

    private String getCurrentUrl() {
        String saved = prefs.getString(KEY_URL, DEFAULT_URL);
        if (saved == null || saved.trim().isEmpty() || saved.contains("YOUR_VPS_IP")) {
            return DEFAULT_URL;
        }
        return saved;
    }

    private Button makeMiniBtn(String text, float dp) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(10.5f);
        b.setTextColor(0xFFCBD5E1);
        b.setAllCaps(false);
        b.setBackgroundColor(0x00000000);
        b.setPadding((int) (8 * dp), (int) (2 * dp), (int) (8 * dp), (int) (2 * dp));
        b.setLayoutParams(new LinearLayout.LayoutParams(-2, (int) (28 * dp)));
        return b;
    }

    private void showUrlDialog() {
        final EditText input = new EditText(this);
        input.setHint(DEFAULT_URL);
        input.setText(getCurrentUrl());
        input.setSingleLine(true);

        new AlertDialog.Builder(this)
                .setTitle("VPS Panel URL")
                .setView(input)
                .setPositiveButton("Save & Open", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String u = input.getText().toString().trim();
                        if (!u.startsWith("http://") && !u.startsWith("https://")) {
                            Toast.makeText(getApplicationContext(), "URL http:// ya https:// se shuru karein", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!u.endsWith("/")) u += "/";
                        prefs.edit().putString(KEY_URL, u).apply();
                        errorOverlay.setVisibility(View.GONE);
                        webView.loadUrl(u);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startKeepAlive() {
        try {
            Intent srv = new Intent(this, KeepAliveService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(srv);
            else startService(srv);
        } catch (Exception ignored) {}
    }

    @Override
    protected void onResume() {
        super.onResume();
        startKeepAlive();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == FILE_REQ_CODE && fileCallback != null) {
            Uri[] results = null;
            if (res == RESULT_OK && data != null) {
                ClipData clip = data.getClipData();
                if (clip != null && clip.getItemCount() > 0) {
                    results = new Uri[clip.getItemCount()];
                    for (int i = 0; i < clip.getItemCount(); i++) {
                        results[i] = clip.getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            fileCallback.onReceiveValue(results);
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            moveTaskToBack(true);
        }
    }
}
