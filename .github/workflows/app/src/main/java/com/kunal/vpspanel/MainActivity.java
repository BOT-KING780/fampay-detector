package com.kunal.vpspanel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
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
    private static final String GEMINI_URL = "https://gemini.google.com/";
    private static final int FILE_REQ_CODE = 2001;

    private WebView panelWebView;
    private WebView aiWebView;
    private FrameLayout panelContainer;
    private LinearLayout aiContainer;
    private LinearLayout panelErrorOverlay;
    private TextView panelErrorMsgTv;
    private LinearLayout aiErrorOverlay;
    private TextView aiErrorMsgTv;
    private ProgressBar progressBar;
    private Button dashBtn;
    private Button aiBtn;

    private ValueCallback<Uri[]> fileCallback;
    private SharedPreferences prefs;
    private float dp;
    private boolean showingAi = false;
    private boolean aiLoaded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        dp = getResources().getDisplayMetrics().density;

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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF060A13);

        // Top native navigation bar: Live dot | Dashboard | AI | spacer | Battery | URL | Reload
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF080D1A);
        bar.setPadding((int) (8 * dp), (int) (6 * dp), (int) (6 * dp), (int) (6 * dp));

        View liveDot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(0xFF4ADE80);
        liveDot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams((int) (8 * dp), (int) (8 * dp));
        dotLp.rightMargin = (int) (8 * dp);
        liveDot.setLayoutParams(dotLp);
        bar.addView(liveDot);

        dashBtn = makePillBtn("Dashboard");
        LinearLayout.LayoutParams dashLp = new LinearLayout.LayoutParams(-2, (int) (29 * dp));
        dashLp.rightMargin = (int) (6 * dp);
        dashBtn.setLayoutParams(dashLp);
        bar.addView(dashBtn);

        aiBtn = makePillBtn("✦ AI");
        LinearLayout.LayoutParams aiLp = new LinearLayout.LayoutParams(-2, (int) (29 * dp));
        aiBtn.setLayoutParams(aiLp);
        bar.addView(aiBtn);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        bar.addView(spacer);

        Button batBtn = makeMiniBtn("Battery");
        Button urlBtn = makeMiniBtn("URL");
        Button relBtn = makeMiniBtn("↻");
        relBtn.setTextSize(13f);
        bar.addView(batBtn);
        bar.addView(urlBtn);
        bar.addView(relBtn);
        root.addView(bar);

        // Thin loading bar
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(-1, (int) (2.5f * dp)));
        progressBar.setMax(100);
        if (Build.VERSION.SDK_INT >= 21) {
            progressBar.setProgressTintList(ColorStateList.valueOf(0xFF38BDF8));
        }
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar);

        // Main content stack holding both Dashboard and Gemini AI containers
        FrameLayout contentStack = new FrameLayout(this);
        contentStack.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));

        // 1. Dashboard Container
        panelContainer = new FrameLayout(this);
        panelContainer.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));

        panelWebView = createConfiguredWebView(false);
        panelContainer.addView(panelWebView, new FrameLayout.LayoutParams(-1, -1));

        panelErrorOverlay = buildErrorOverlay(
                "Server Connect Nahi Hua",
                "Check karein ki PM2 mein vps-panel online hai aur internet chalu hai.",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        panelErrorOverlay.setVisibility(View.GONE);
                        panelWebView.loadUrl(getCurrentUrl());
                    }
                }
        );
        panelErrorMsgTv = (TextView) panelErrorOverlay.getChildAt(1);
        panelContainer.addView(panelErrorOverlay, new FrameLayout.LayoutParams(-1, -1));

        // 2. Gemini AI Container
        aiContainer = new LinearLayout(this);
        aiContainer.setOrientation(LinearLayout.VERTICAL);
        aiContainer.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        aiContainer.setBackgroundColor(0xFF060A13);
        aiContainer.setVisibility(View.GONE);

        LinearLayout aiStrip = new LinearLayout(this);
        aiStrip.setOrientation(LinearLayout.HORIZONTAL);
        aiStrip.setGravity(Gravity.CENTER_VERTICAL);
        aiStrip.setBackgroundColor(0xFF0E1528);
        aiStrip.setPadding((int) (10 * dp), (int) (4 * dp), (int) (8 * dp), (int) (4 * dp));

        TextView aiLabel = new TextView(this);
        aiLabel.setText("Gemini AI • Login issue ho toh Browser use karein");
        aiLabel.setTextColor(0xFF94A3B8);
        aiLabel.setTextSize(10.5f);
        aiLabel.setSingleLine(true);
        aiLabel.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        aiStrip.addView(aiLabel);

        Button openBrowserBtn = makePillBtn("Browser ↗");
        GradientDrawable brBg = new GradientDrawable();
        brBg.setColor(0xFF1E293B);
        brBg.setCornerRadius(12 * dp);
        brBg.setStroke((int) (1 * dp), 0xFF334155);
        openBrowserBtn.setBackground(brBg);
        openBrowserBtn.setTextColor(0xFF38BDF8);
        openBrowserBtn.setTextSize(10.5f);
        openBrowserBtn.setLayoutParams(new LinearLayout.LayoutParams(-2, (int) (26 * dp)));
        openBrowserBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openExternalUrl(Uri.parse(GEMINI_URL));
            }
        });
        aiStrip.addView(openBrowserBtn);
        aiContainer.addView(aiStrip);

        FrameLayout aiFrame = new FrameLayout(this);
        aiFrame.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));

        aiWebView = createConfiguredWebView(true);
        aiFrame.addView(aiWebView, new FrameLayout.LayoutParams(-1, -1));

        aiErrorOverlay = buildErrorOverlay(
                "Gemini AI Load Nahi Hua",
                "Internet check karein ya upar Browser ↗ se directly kholein.",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        aiErrorOverlay.setVisibility(View.GONE);
                        aiWebView.loadUrl(GEMINI_URL);
                        aiLoaded = true;
                    }
                }
        );
        aiErrorMsgTv = (TextView) aiErrorOverlay.getChildAt(1);
        aiFrame.addView(aiErrorOverlay, new FrameLayout.LayoutParams(-1, -1));
        aiContainer.addView(aiFrame);

        contentStack.addView(panelContainer);
        contentStack.addView(aiContainer);
        root.addView(contentStack);
        setContentView(root);

        // Button Actions
        dashBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (showingAi) {
                    showDashboardTab(false);
                } else {
                    showDashboardTab(true);
                }
            }
        });

        aiBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAiTab();
            }
        });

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
                if (showingAi) {
                    aiErrorOverlay.setVisibility(View.GONE);
                    if (aiLoaded) {
                        aiWebView.reload();
                    } else {
                        aiWebView.loadUrl(GEMINI_URL);
                        aiLoaded = true;
                    }
                } else {
                    panelErrorOverlay.setVisibility(View.GONE);
                    panelWebView.reload();
                }
            }
        });

        updateTabStyles();
        panelWebView.loadUrl(getCurrentUrl());
    }

    private WebView createConfiguredWebView(final boolean isAiView) {
        WebView wv = new WebView(this);
        wv.setBackgroundColor(0xFF060A13);
        wv.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        WebSettings s = wv.getSettings();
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
            cm.setAcceptThirdPartyCookies(wv, true);
        }

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                if (Build.VERSION.SDK_INT >= 24 && req != null && req.getUrl() != null) {
                    return handleUrlNavigation(req.getUrl(), isAiView);
                }
                return false;
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return url != null && handleUrlNavigation(Uri.parse(url), isAiView);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (isAiView == showingAi) {
                    progressBar.setVisibility(View.GONE);
                }
                if (Build.VERSION.SDK_INT >= 21) {
                    CookieManager.getInstance().flush();
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
                super.onReceivedError(view, req, err);
                if (Build.VERSION.SDK_INT >= 23 && req != null && req.isForMainFrame()) {
                    if (isAiView) {
                        aiErrorMsgTv.setText("Error: " + err.getDescription() + "\nInternet check karein ya Browser ↗ dabayein.");
                        aiErrorOverlay.setVisibility(View.VISIBLE);
                    } else {
                        panelErrorMsgTv.setText("Error: " + err.getDescription() + "\nCheck vps-panel status & internet.");
                        panelErrorOverlay.setVisibility(View.VISIBLE);
                    }
                }
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (isAiView != showingAi) return;
                if (newProgress < 100) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                } else {
                    progressBar.setVisibility(View.GONE);
                }
            }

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

        return wv;
    }

    private boolean handleUrlNavigation(Uri uri, boolean isAiView) {
        String scheme = uri.getScheme();
        if (scheme == null || scheme.equals("about") || scheme.equals("data")
                || scheme.equals("blob") || scheme.equals("javascript")) {
            return false;
        }
        if (!scheme.equals("http") && !scheme.equals("https")) {
            openExternalUrl(uri);
            return true;
        }

        String host = uri.getHost();
        if (host == null) return false;
        host = host.toLowerCase();

        if (!isAiView) {
            if (host.equals("gemini.google.com")) {
                showAiTab();
                return true;
            }
            if (!host.equals("allyonostation.com") && !host.endsWith(".allyonostation.com")) {
                openExternalUrl(uri);
                return true;
            }
            return false;
        } else {
            if (host.equals("gemini.google.com") || host.equals("google.com")
                    || host.endsWith(".google.com") || host.endsWith(".gstatic.com")
                    || host.endsWith(".googleapis.com") || host.endsWith(".googleusercontent.com")) {
                return false;
            }
            openExternalUrl(uri);
            return true;
        }
    }

    private void openExternalUrl(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (Exception e) {
            Toast.makeText(getApplicationContext(), "Browser open nahi hua", Toast.LENGTH_SHORT).show();
        }
    }

    private void showDashboardTab(boolean loadHome) {
        showingAi = false;
        aiContainer.setVisibility(View.GONE);
        panelContainer.setVisibility(View.VISIBLE);
        progressBar.setVisibility(View.GONE);
        updateTabStyles();

        if (loadHome || panelErrorOverlay.getVisibility() == View.VISIBLE) {
            panelErrorOverlay.setVisibility(View.GONE);
            panelWebView.loadUrl(getCurrentUrl());
        }
    }

    private void showAiTab() {
        showingAi = true;
        panelContainer.setVisibility(View.GONE);
        aiContainer.setVisibility(View.VISIBLE);
        progressBar.setVisibility(View.GONE);
        updateTabStyles();

        if (!aiLoaded) {
            aiErrorOverlay.setVisibility(View.GONE);
            aiWebView.loadUrl(GEMINI_URL);
            aiLoaded = true;
        }
    }

    private void updateTabStyles() {
        stylePill(dashBtn, !showingAi, 0xFF0284C7);
        stylePill(aiBtn, showingAi, 0xFF4F46E5);
    }

    private void stylePill(Button b, boolean active, int activeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(14 * dp);
        if (active) {
            bg.setColor(activeColor);
            b.setTextColor(Color.WHITE);
        } else {
            bg.setColor(0xFF172236);
            bg.setStroke((int) (1 * dp), 0xFF283652);
            b.setTextColor(0xFFCBD5E1);
        }
        b.setBackground(bg);
    }

    private LinearLayout buildErrorOverlay(String titleText, String subText, View.OnClickListener retryClick) {
        LinearLayout overlay = new LinearLayout(this);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setGravity(Gravity.CENTER);
        overlay.setBackgroundColor(0xFF060A13);
        int ep = (int) (28 * dp);
        overlay.setPadding(ep, ep, ep, ep);
        overlay.setVisibility(View.GONE);

        TextView errTitle = new TextView(this);
        errTitle.setText(titleText);
        errTitle.setTextColor(0xFFF8FAFC);
        errTitle.setTextSize(19);
        errTitle.setTypeface(null, Typeface.BOLD);
        errTitle.setGravity(Gravity.CENTER);
        overlay.addView(errTitle);

        TextView errSub = new TextView(this);
        errSub.setText(subText);
        errSub.setTextColor(0xFF94A3B8);
        errSub.setTextSize(13);
        errSub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams emp = new LinearLayout.LayoutParams(-1, -2);
        emp.topMargin = (int) (8 * dp);
        emp.bottomMargin = (int) (20 * dp);
        errSub.setLayoutParams(emp);
        overlay.addView(errSub);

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
        retryBtn.setOnClickListener(retryClick);
        overlay.addView(retryBtn);

        return overlay;
    }

    private Button makePillBtn(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(11f);
        b.setTypeface(null, Typeface.BOLD);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding((int) (10 * dp), 0, (int) (10 * dp), 0);
        if (Build.VERSION.SDK_INT >= 21) {
            b.setStateListAnimator(null);
        }
        return b;
    }

    private Button makeMiniBtn(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(10.5f);
        b.setTextColor(0xFFCBD5E1);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setBackgroundColor(0x00000000);
        b.setPadding((int) (6 * dp), 0, (int) (6 * dp), 0);
        b.setLayoutParams(new LinearLayout.LayoutParams(-2, (int) (28 * dp)));
        if (Build.VERSION.SDK_INT >= 21) {
            b.setStateListAnimator(null);
        }
        return b;
    }

    private String getCurrentUrl() {
        String saved = prefs.getString(KEY_URL, DEFAULT_URL);
        if (saved == null || saved.trim().isEmpty() || saved.contains("YOUR_VPS_IP")) {
            return DEFAULT_URL;
        }
        return saved;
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
                        showDashboardTab(true);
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
        if (showingAi) {
            if (aiWebView != null && aiWebView.canGoBack()) {
                aiWebView.goBack();
            } else {
                showDashboardTab(false);
            }
        } else {
            if (panelWebView != null && panelWebView.canGoBack()) {
                panelWebView.goBack();
            } else {
                moveTaskToBack(true);
            }
        }
    }
}
