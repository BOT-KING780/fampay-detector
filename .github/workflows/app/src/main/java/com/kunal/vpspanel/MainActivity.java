package com.kunal.vpspanel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final String PREFS = "VpsHostPrefs";
    private static final String KEY_URL = "panel_url";
    private static final String DEFAULT_URL = "http://YOUR_VPS_IP:8088/";
    private static final int FILE_REQ_CODE = 2001;

    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(0xFF090D16);
            getWindow().setNavigationBarColor(0xFF090D16);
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
        root.setBackgroundColor(0xFF090D16);

        // Slim control bar (URL, Battery, Reload)
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF0F172A);
        bar.setPadding((int) (10 * dp), (int) (4 * dp), (int) (10 * dp), (int) (4 * dp));

        TextView title = new TextView(this);
        title.setText("● VPS Panel");
        title.setTextColor(0xFF22C55E);
        title.setTextSize(12);
        title.setTypeface(null, Typeface.BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(title);

        Button urlBtn = makeMiniBtn("URL", dp);
        Button batBtn = makeMiniBtn("Battery", dp);
        Button relBtn = makeMiniBtn("↻", dp);
        bar.addView(urlBtn);
        bar.addView(batBtn);
        bar.addView(relBtn);
        root.addView(bar);

        // Fullscreen WebView
        webView = new WebView(this);
        webView.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        webView.setBackgroundColor(0xFF090D16);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= 21) {
            cm.setAcceptThirdPartyCookies(webView, true);
        }

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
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

        root.addView(webView);
        setContentView(root);

        urlBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showUrlDialog();
            }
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
                webView.reload();
            }
        });

        String savedUrl = prefs.getString(KEY_URL, DEFAULT_URL);
        if (savedUrl.contains("YOUR_VPS_IP")) {
            showUrlDialog();
        } else {
            webView.loadUrl(savedUrl);
        }
    }

    private Button makeMiniBtn(String text, float dp) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(11);
        b.setTextColor(0xFFCBD5E1);
        b.setAllCaps(false);
        b.setBackgroundColor(0x00000000);
        b.setPadding((int) (8 * dp), (int) (2 * dp), (int) (8 * dp), (int) (2 * dp));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, (int) (32 * dp));
        b.setLayoutParams(lp);
        return b;
    }

    private void showUrlDialog() {
        final EditText input = new EditText(this);
        input.setHint("https://pypanel.allyonostation.com/");
        input.setText(prefs.getString(KEY_URL, ""));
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
                        webView.loadUrl(u);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startKeepAlive() {
        try {
            Intent srv = new Intent(this, KeepAliveService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(srv);
            } else {
                startService(srv);
            }
        } catch (Exception ignored) {
        }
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
            // App band karne ki jagah background mein bhej dein
            moveTaskToBack(true);
        }
    }
}
