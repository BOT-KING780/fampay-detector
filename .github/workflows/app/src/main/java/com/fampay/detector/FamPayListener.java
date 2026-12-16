package com.fampay.detector;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FamPayListener extends NotificationListenerService {

    public static final String PREFS_NAME = "FamPayMasterPrefs";
    public static final String ACTION_UI_UPDATE = "FAMPAY_MASTER_UI_UPDATE";
    private static final String CHANNEL_ID = "fampay_listener_channel";

    private static final Object QUEUE_LOCK = new Object();
    private static final Object LOG_LOCK = new Object();
    private static final LinkedHashSet<String> RECENT_KEYS = new LinkedHashSet<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static volatile boolean isWorkerRunning = false;

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundGuard();
        triggerQueueWorker(getApplicationContext());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundGuard();
        triggerQueueWorker(getApplicationContext());
        return Service.START_STICKY;
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        broadcastLog(getApplicationContext(), "System: Dual Listener (FamApp + super.money) Ready");
        triggerQueueWorker(getApplicationContext());
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        broadcastLog(getApplicationContext(), "System: Listener Disconnected -> Auto Rebinding...");
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                requestRebind(new ComponentName(this, FamPayListener.class));
            } catch (Exception ignored) {
            }
        }
    }

    private void startForegroundGuard() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "UPI Payment Detector",
                        NotificationManager.IMPORTANCE_LOW
                );
                channel.setShowBadge(false);
                nm.createNotificationChannel(channel);
            }

            Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    ? new Notification.Builder(this, CHANNEL_ID)
                    : new Notification.Builder(this);

            Notification notif = builder
                    .setContentTitle("UPI Auto-Detector Active")
                    .setContentText("Monitoring FamApp & super.money payments 24/7")
                    .setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setOngoing(true)
                    .build();

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(1001, notif);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;

        String pkg = sbn.getPackageName();
        if (pkg == null) return;

        if (pkg.equals(getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui")) {
            return;
        }

        Notification notification = sbn.getNotification();
        if (notification == null || notification.extras == null) return;

        Bundle extras = notification.extras;
        String title = safeStr(extras.getCharSequence(Notification.EXTRA_TITLE));
        String text = safeStr(extras.getCharSequence(Notification.EXTRA_TEXT));
        String bigText = safeStr(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));

        String combined = (title + " " + text + " " + bigText).trim();
        if (combined.isEmpty()) return;

        String uniqueKey = sbn.getKey() + "_" + sbn.getPostTime();
        synchronized (RECENT_KEYS) {
            if (RECENT_KEYS.contains(uniqueKey)) {
                return;
            }
            RECENT_KEYS.add(uniqueKey);
            if (RECENT_KEYS.size() > 80) {
                String oldest = RECENT_KEYS.iterator().next();
                RECENT_KEYS.remove(oldest);
            }
        }

        String lowerPkg = pkg.toLowerCase();
        String lower = combined.toLowerCase();

        SharedPreferences prefs = getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean famEnabled = prefs.getBoolean("enable_fampay", true);
        boolean superEnabled = prefs.getBoolean("enable_supermoney", true);

        boolean isFamApp = lowerPkg.contains("fampay")
                || lowerPkg.contains("famapp")
                || lowerPkg.contains("trio")
                || lower.contains("fampaid");

        boolean isSuperMoney = (lowerPkg.contains("super") && lowerPkg.contains("money"))
                || lowerPkg.contains("money.super")
                || lower.contains("super.money");

        if (!isFamApp && !isSuperMoney) {
            return;
        }

        String sourceApp = isSuperMoney ? "super.money" : "FamApp";

        if (isFamApp && !famEnabled) {
            broadcastLog(getApplicationContext(), "Skipped [FamApp]: Toggle OFF hai");
            return;
        }
        if (isSuperMoney && !superEnabled) {
            broadcastLog(getApplicationContext(), "Skipped [super.money]: Toggle OFF hai");
            return;
        }

        boolean hasMoneySymbol = lower.contains("₹") || lower.contains("rs.") || lower.contains("rs ") || lower.contains("inr");
        boolean isIncoming = false;

        if (isSuperMoney) {
            // super.money format: "₹2.00 received from Ritik Kumar Pandit | Deposited in your Canara bank..."
            boolean isOutgoing = lower.contains("paid to") || lower.contains("sent to") || lower.contains("debited");
            if (!isOutgoing && (lower.contains("received from") || lower.contains("deposited in your") || lower.contains("credited"))) {
                isIncoming = true;
            }
        } else {
            // FamApp format: "You got #fampaid | Archana Devi sent ₹3.62"
            isIncoming = lower.contains("fampaid")
                    || lower.contains("received")
                    || lower.contains("credited")
                    || lower.contains("paid you")
                    || lower.contains("got ₹")
                    || lower.contains("got rs")
                    || (lower.contains("sent") && hasMoneySymbol);
        }

        if (!isIncoming) {
            return;
        }

        String amount = extractAmount(combined);
        if (amount.equals("0")) {
            broadcastLog(getApplicationContext(), "No Amount [" + sourceApp + "]: " + combined);
            return;
        }

        String sender = extractSender(title, text, combined);
        enqueuePayment(getApplicationContext(), sourceApp, amount, sender, combined, sbn.getPostTime());
    }

    public static void enqueuePayment(Context ctx, String sourceApp, String amount, String sender, String rawText, long timestamp) {
        PowerManager.WakeLock tempLock = acquireCpuWakeLock(ctx, 15000L);
        try {
            String eventId = "FP_" + timestamp + "_" + (1000 + new Random().nextInt(9000));
            JSONObject item = new JSONObject();
            item.put("event_id", eventId);
            item.put("source", sourceApp);
            item.put("amount", amount);
            item.put("sender", sender);
            item.put("raw_text", rawText);
            item.put("timestamp", timestamp);

            synchronized (QUEUE_LOCK) {
                SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                JSONArray queue = new JSONArray(prefs.getString("pending_queue", "[]"));
                queue.put(item);

                int totalCaught = prefs.getInt("stat_caught", 0) + 1;
                prefs.edit()
                        .putString("pending_queue", queue.toString())
                        .putInt("stat_caught", totalCaught)
                        .apply();
            }

            broadcastLog(ctx, "CAUGHT [" + sourceApp + "] ₹" + amount + " from " + sender);
            triggerQueueWorker(ctx);
        } catch (Exception e) {
            broadcastLog(ctx, "Queue Error: " + e.getMessage());
        } finally {
            releaseCpuWakeLock(tempLock);
        }
    }

    public static void triggerQueueWorker(final Context appCtx) {
        if (isWorkerRunning) return;
        isWorkerRunning = true;

        WORKER.execute(new Runnable() {
            @Override
            public void run() {
                PowerManager.WakeLock workerLock = acquireCpuWakeLock(appCtx, 35000L);
                WifiManager.WifiLock wifiLock = acquireWifiLock(appCtx);
                try {
                    while (true) {
                        JSONObject headItem = null;
                        int qSize = 0;

                        synchronized (QUEUE_LOCK) {
                            SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                            JSONArray queue = new JSONArray(prefs.getString("pending_queue", "[]"));
                            qSize = queue.length();
                            if (qSize > 0) {
                                headItem = queue.getJSONObject(0);
                            }
                        }

                        if (headItem == null) {
                            break;
                        }

                        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                        String webhookUrl = prefs.getString("webhook_url", "").trim();
                        String secretKey = prefs.getString("secret_key", "").trim();

                        if (webhookUrl.isEmpty()) {
                            broadcastLog(appCtx, "Paused: Webhook URL khali hai (Queue: " + qSize + ")");
                            break;
                        }

                        boolean delivered = postToServer(appCtx, webhookUrl, secretKey, headItem);

                        if (delivered) {
                            synchronized (QUEUE_LOCK) {
                                JSONArray queue = new JSONArray(prefs.getString("pending_queue", "[]"));
                                JSONArray updated = new JSONArray();
                                String deliveredId = headItem.optString("event_id");

                                for (int i = 0; i < queue.length(); i++) {
                                    JSONObject obj = queue.getJSONObject(i);
                                    if (!deliveredId.equals(obj.optString("event_id"))) {
                                        updated.put(obj);
                                    }
                                }

                                int totalSynced = prefs.getInt("stat_synced", 0) + 1;
                                prefs.edit()
                                        .putString("pending_queue", updated.toString())
                                        .putInt("stat_synced", totalSynced)
                                        .apply();
                            }
                            broadcastStatsOnly(appCtx);
                        } else {
                            broadcastLog(appCtx, "Retrying in 3s... (Pending: " + qSize + ")");
                            try {
                                Thread.sleep(3000);
                            } catch (InterruptedException ie) {
                                break;
                            }
                        }
                    }
                } catch (Exception e) {
                    broadcastLog(appCtx, "Worker Error: " + e.getMessage());
                } finally {
                    isWorkerRunning = false;
                    releaseWifiLock(wifiLock);
                    releaseCpuWakeLock(workerLock);
                }
            }
        });
    }

    private static PowerManager.WakeLock acquireCpuWakeLock(Context ctx, long timeoutMs) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FamPayDetector:SyncLock");
                wl.setReferenceCounted(false);
                wl.acquire(timeoutMs);
                return wl;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static void releaseCpuWakeLock(PowerManager.WakeLock wl) {
        try {
            if (wl != null && wl.isHeld()) {
                wl.release();
            }
        } catch (Exception ignored) {
        }
    }

    private static WifiManager.WifiLock acquireWifiLock(Context ctx) {
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                WifiManager.WifiLock lock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "FamPayDetector:WifiLock");
                lock.setReferenceCounted(false);
                lock.acquire();
                return lock;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static void releaseWifiLock(WifiManager.WifiLock lock) {
        try {
            if (lock != null && lock.isHeld()) {
                lock.release();
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean postToServer(Context ctx, String webhookUrl, String secretKey, JSONObject item) {
        HttpURLConnection conn = null;
        try {
            JSONObject payload = new JSONObject();
            payload.put("event_id", item.optString("event_id"));
            payload.put("source", item.optString("source", "FamApp"));
            payload.put("secret_key", secretKey);
            payload.put("amount", item.optString("amount"));
            payload.put("sender", item.optString("sender"));
            payload.put("raw_text", item.optString("raw_text"));
            payload.put("timestamp", item.optLong("timestamp"));

            URL url = new URL(webhookUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setDoOutput(true);

            OutputStream os = conn.getOutputStream();
            os.write(payload.toString().getBytes("UTF-8"));
            os.flush();
            os.close();

            int code = conn.getResponseCode();
            BufferedReader br = new BufferedReader(new InputStreamReader(
                    code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream()
            ));
            StringBuilder resp = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                resp.append(line);
            }
            br.close();

            if (code >= 200 && code < 300) {
                broadcastLog(ctx, "SYNCED [" + item.optString("source", "UPI") + "] ₹" + item.optString("amount") + " -> " + resp.toString());
                return true;
            } else {
                broadcastLog(ctx, "Server HTTP " + code + ": " + resp.toString());
                return false;
            }
        } catch (Exception e) {
            broadcastLog(ctx, "Net Error: " + e.getMessage());
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String safeStr(CharSequence cs) {
        return cs != null ? cs.toString().trim() : "";
    }

    private static String extractAmount(String input) {
        Pattern p = Pattern.compile("(?:₹|Rs\\.?|INR)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(input);
        if (m.find()) {
            return m.group(1).replace(",", "");
        }
        Pattern p2 = Pattern.compile("(?:received|sent)\\s+([0-9,]+(?:\\.[0-9]{1,2})?)", Pattern.CASE_INSENSITIVE);
        Matcher m2 = p2.matcher(input);
        if (m2.find()) {
            return m2.group(1).replace(",", "");
        }
        return "0";
    }

    private static String extractSender(String title, String text, String combined) {
        // 1. super.money title pattern: "₹2.00 received from Ritik Kumar Pandit"
        if (!title.isEmpty()) {
            Pattern pTitle = Pattern.compile("received\\s+from\\s+(.+)$", Pattern.CASE_INSENSITIVE);
            Matcher mTitle = pTitle.matcher(title);
            if (mTitle.find()) {
                return mTitle.group(1).trim();
            }
        }

        // 2. FamApp text pattern: "Archana Devi sent ₹3.62"
        String target = !text.isEmpty() ? text : combined;
        Pattern p0 = Pattern.compile("^(.+?)\\s+sent\\s+(?:₹|Rs\\.?|INR)", Pattern.CASE_INSENSITIVE);
        Matcher m0 = p0.matcher(target);
        if (m0.find()) {
            return m0.group(1).trim();
        }

        // 3. Generic "received from <Name>" stopping before "Deposited"
        Pattern p1 = Pattern.compile("from\\s+([A-Za-z0-9 ._-]+?)(?:\\s+Deposited|\\s+in\\s+your|$)", Pattern.CASE_INSENSITIVE);
        Matcher m1 = p1.matcher(combined);
        if (m1.find()) {
            return m1.group(1).trim();
        }

        // 4. "<Name> paid you"
        Pattern p2 = Pattern.compile("^(.+?)\\s+paid\\s+you", Pattern.CASE_INSENSITIVE);
        Matcher m2 = p2.matcher(target);
        if (m2.find()) {
            return m2.group(1).trim();
        }
        return "Unknown";
    }

    public static void broadcastLog(Context ctx, String msg) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        String line = "[" + time + "] " + msg;

        synchronized (LOG_LOCK) {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String existing = prefs.getString("saved_logs", "");
            String updated = existing.isEmpty() ? line : (line + "\n" + existing);
            if (updated.length() > 4000) {
                updated = updated.substring(0, 4000);
            }
            prefs.edit().putString("saved_logs", updated).apply();
        }

        Intent i = new Intent(ACTION_UI_UPDATE);
        i.setPackage(ctx.getPackageName());
        i.putExtra("log_msg", line);
        ctx.sendBroadcast(i);
    }

    private static void broadcastStatsOnly(Context ctx) {
        Intent i = new Intent(ACTION_UI_UPDATE);
        i.setPackage(ctx.getPackageName());
        ctx.sendBroadcast(i);
    }
}
