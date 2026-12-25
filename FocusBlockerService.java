package com.deepstudy.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class FocusBlockerService extends Service {
    public static final String CHANNEL_ID = "deepstudy_focus_channel";
    public static final int NOTIF_ID = 1001;
    public static final String PREFS_NAME = "deepstudy_prefs";
    public static final String KEY_BLOCKED_JSON = "blocked_apps_json";
    public static final String ACTION_START = "com.deepstudy.app.START_BLOCK";
    public static final String ACTION_STOP = "com.deepstudy.app.STOP_BLOCK";
    public static final String ACTION_UPDATE = "com.deepstudy.app.UPDATE_BLOCK";
    public static final String EXTRA_SUBJECT = "subject";
    public static final String EXTRA_BLOCKED_APP = "blocked_app_name";
    public static final String EXTRA_BLOCKED_PKG = "blocked_app_pkg";

    public static volatile boolean isRunning = false;
    public static volatile boolean sessionActiveFlag = false;
    public static volatile String lastBlockedApp = "";

    private static final long POLL_INTERVAL_MS = 1000L;
    private static final long REDIRECT_COOLDOWN_MS = 2200L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, String> blockedPackages = new HashMap<>();
    private String currentSubject = "Core Study";
    private String lastHandledPkg = "";
    private long lastHandledAt = 0L;

    public static boolean isSessionActive() {
        return isRunning || sessionActiveFlag;
    }

    public static String cleanDomain(String raw) {
        if (raw == null) return "";
        String d = raw.trim().toLowerCase(Locale.US);
        d = d.replaceFirst("^https?://", "");
        d = d.replaceFirst("^www\\.", "");
        d = d.split("[/?#\\s]")[0];
        return d.trim();
    }

    public static String inferDomain(String name) {
        if (name == null) return "";
        String k = name.toLowerCase(Locale.US).trim();
        if (k.contains("instagram")) return "instagram.com";
        if (k.contains("youtube")) return "youtube.com";
        if (k.contains("tiktok")) return "tiktok.com";
        if (k.equals("x") || k.contains("twitter")) return "x.com";
        if (k.contains("reddit")) return "reddit.com";
        if (k.contains("discord")) return "discord.com";
        if (k.contains("netflix")) return "netflix.com";
        if (k.contains("twitch")) return "twitch.tv";
        if (k.contains("snapchat")) return "snapchat.com";
        if (k.contains("facebook")) return "facebook.com";
        if (k.contains("threads")) return "threads.net";
        if (k.contains("pinterest")) return "pinterest.com";
        if (k.contains("linkedin")) return "linkedin.com";
        if (k.contains("whatsapp")) return "web.whatsapp.com";
        if (k.contains("telegram")) return "web.telegram.org";
        if (k.contains("prime video")) return "primevideo.com";
        if (k.contains("hotstar")) return "hotstar.com";
        if (k.contains("jiocinema")) return "jiocinema.com";
        if (k.contains("flipkart")) return "flipkart.com";
        if (k.contains("myntra")) return "myntra.com";
        if (k.contains("amazon")) return "amazon.in";
        if (k.contains("swiggy")) return "swiggy.com";
        if (k.contains("zomato")) return "zomato.com";
        if (k.contains("roblox")) return "roblox.com";
        if (k.contains("chess.com")) return "chess.com";
        return "";
    }

    public static void addKnownPackages(Map<String, String> map, String key, String displayName) {
        if (key == null) return;
        String k = key.toLowerCase(Locale.US).trim();
        if (k.isEmpty()) return;

        if (k.contains("instagram")) {
            map.put("com.instagram.android", displayName);
            map.put("com.instagram.lite", displayName);
        } else if (k.contains("threads")) {
            map.put("com.instagram.barcelona", displayName);
        } else if (k.contains("youtube")) {
            map.put("com.google.android.youtube", displayName);
            map.put("app.revanced.android.youtube", displayName);
        } else if (k.contains("tiktok") || k.contains("musically")) {
            map.put("com.zhiliaoapp.musically", displayName);
            map.put("com.ss.android.ugc.trill", displayName);
            map.put("com.zhiliaoapp.musically.go", displayName);
        } else if (k.equals("x") || k.contains("twitter") || k.equals("x.com")) {
            map.put("com.twitter.android", displayName);
            map.put("com.twitter.android.lite", displayName);
        } else if (k.contains("reddit")) {
            map.put("com.reddit.frontpage", displayName);
        } else if (k.contains("discord")) {
            map.put("com.discord", displayName);
        } else if (k.contains("netflix")) {
            map.put("com.netflix.mediaclient", displayName);
        } else if (k.contains("twitch")) {
            map.put("tv.twitch.android.app", displayName);
        } else if (k.contains("snapchat")) {
            map.put("com.snapchat.android", displayName);
        } else if (k.contains("whatsapp")) {
            map.put("com.whatsapp", displayName);
            map.put("com.whatsapp.w4b", displayName);
        } else if (k.contains("facebook")) {
            map.put("com.facebook.katana", displayName);
            map.put("com.facebook.lite", displayName);
        } else if (k.contains("telegram")) {
            map.put("org.telegram.messenger", displayName);
        } else if (k.contains("pinterest")) {
            map.put("com.pinterest", displayName);
        } else if (k.contains("linkedin")) {
            map.put("com.linkedin.android", displayName);
        } else if (k.contains("roblox")) {
            map.put("com.roblox.client", displayName);
        } else if (k.contains("minecraft")) {
            map.put("com.mojang.minecraftpe", displayName);
        } else if (k.contains("pubg") || k.contains("bgmi")) {
            map.put("com.tencent.ig", displayName);
            map.put("com.pubg.imobile", displayName);
        } else if (k.contains("free fire") || k.contains("freefire")) {
            map.put("com.dts.freefireth", displayName);
            map.put("com.dts.freefiremax", displayName);
        } else if (k.contains("clash royale")) {
            map.put("com.supercell.clashroyale", displayName);
        } else if (k.contains("brawl stars")) {
            map.put("com.supercell.brawlstars", displayName);
        } else if (k.contains("candy crush")) {
            map.put("com.king.candycrushsaga", displayName);
        } else if (k.contains("prime video") || k.contains("primevideo")) {
            map.put("com.amazon.avod.thirdpartyclient", displayName);
        } else if (k.contains("hotstar") || k.contains("jiocinema")) {
            map.put("in.startv.hotstar", displayName);
            map.put("com.jio.media.ondemand", displayName);
        } else if (k.contains("flipkart")) {
            map.put("com.flipkart.android", displayName);
        } else if (k.contains("myntra")) {
            map.put("com.myntra.android", displayName);
        } else if (k.contains("amazon")) {
            map.put("in.amazon.mShop.android.shopping", displayName);
            map.put("com.amazon.mShop.android.shopping", displayName);
        } else if (k.contains("swiggy")) {
            map.put("in.swiggy.android", displayName);
        } else if (k.contains("zomato")) {
            map.put("com.application.zomato", displayName);
        } else if (k.contains("moj")) {
            map.put("in.mohalla.video", displayName);
        } else if (k.contains("sharechat")) {
            map.put("in.mohalla.sharechat", displayName);
        } else if (k.contains("josh")) {
            map.put("com.eterno.shortvideos", displayName);
        } else if (k.contains("chess.com")) {
            map.put("com.chess", displayName);
        }

        // Direct Android package name support (e.g., com.example.game)
        if (k.matches("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*){2,}$")) {
            map.put(k, displayName);
        }
    }

    public static void populateBlockedPackages(String json, Map<String, String> out) {
        out.clear();
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                if (!obj.optBoolean("enabled", true)) continue;
                String name = obj.optString("name", "").trim();
                String domain = obj.optString("domain", "").trim();
                String pkg = obj.optString("packageName", "").trim();
                if (!pkg.isEmpty()) {
                    out.put(pkg.toLowerCase(Locale.US), name.isEmpty() ? pkg : name);
                }
                addKnownPackages(out, name, name.isEmpty() ? pkg : name);
                addKnownPackages(out, domain, name.isEmpty() ? domain : name);
            }
        } catch (Exception ignored) {
        }
    }

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!isRunning) return;
            try {
                checkForegroundApp();
            } catch (Exception ignored) {
            }
            handler.postDelayed(this, POLL_INTERVAL_MS);
        }
    };

    private void loadBlockedPackages() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        populateBlockedPackages(prefs.getString(KEY_BLOCKED_JSON, "[]"), blockedPackages);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        loadBlockedPackages();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            sessionActiveFlag = false;
            stopSelfCleanly();
            return START_NOT_STICKY;
        }

        if (intent != null && intent.hasExtra(EXTRA_SUBJECT)) {
            String sub = intent.getStringExtra(EXTRA_SUBJECT);
            if (sub != null && !sub.trim().isEmpty()) {
                currentSubject = sub.trim();
            }
        }

        sessionActiveFlag = true;
        loadBlockedPackages();
        Notification notification = buildNotification();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notification);
        }

        if (!isRunning) {
            isRunning = true;
            handler.removeCallbacks(pollTask);
            handler.postDelayed(pollTask, 600L);
        } else {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_ID, notification);
        }

        return START_STICKY;
    }

    private void stopSelfCleanly() {
        isRunning = false;
        handler.removeCallbacks(pollTask);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        sessionActiveFlag = false;
        handler.removeCallbacks(pollTask);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "DeepStudy Focus Shield",
                    NotificationManager.IMPORTANCE_LOW
            );
            ch.setDescription("Shows while Focus mode is actively blocking distracting apps and websites.");
            ch.setShowBadge(false);
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        int count = blockedPackages.size();
        String content = count > 0
                ? currentSubject + " · Guarding " + count + (count == 1 ? " app" : " apps")
                : currentSubject + " · Focus session active";

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        return builder
                .setSmallIcon(R.drawable.ic_stat_focus)
                .setContentTitle("DeepStudy Focus Active")
                .setContentText(content)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private void checkForegroundApp() {
        if (blockedPackages.isEmpty()) return;
        String fgPkg = getForegroundPackageName();
        if (fgPkg == null || fgPkg.isEmpty()) return;
        if (fgPkg.equals(getPackageName())) {
            lastHandledPkg = "";
            return;
        }

        String appName = blockedPackages.get(fgPkg.toLowerCase(Locale.US));
        if (appName == null) return;

        long now = System.currentTimeMillis();
        if (fgPkg.equals(lastHandledPkg) && (now - lastHandledAt) < REDIRECT_COOLDOWN_MS) {
            return;
        }

        lastHandledPkg = fgPkg;
        lastHandledAt = now;
        lastBlockedApp = appName;

        vibrateBrief();

        Intent refocus = new Intent(this, MainActivity.class);
        refocus.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        refocus.putExtra(EXTRA_BLOCKED_APP, appName);
        refocus.putExtra(EXTRA_BLOCKED_PKG, fgPkg);
        startActivity(refocus);
    }

    private String getForegroundPackageName() {
        UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return null;

        long now = System.currentTimeMillis();
        try {
            UsageEvents events = usm.queryEvents(now - 5000L, now);
            UsageEvents.Event event = new UsageEvents.Event();
            String latestPkg = null;
            long latestTs = 0L;
            while (events.hasNextEvent()) {
                events.getNextEvent(event);
                int type = event.getEventType();
                if ((type == UsageEvents.Event.ACTIVITY_RESUMED || type == UsageEvents.Event.MOVE_TO_FOREGROUND)
                        && event.getTimeStamp() >= latestTs) {
                    latestTs = event.getTimeStamp();
                    latestPkg = event.getPackageName();
                }
            }
            if (latestPkg != null) return latestPkg;
        } catch (Exception ignored) {
        }

        try {
            List<UsageStats> stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60000L, now);
            if (stats != null && !stats.isEmpty()) {
                UsageStats recent = null;
                for (UsageStats s : stats) {
                    if (recent == null || s.getLastTimeUsed() > recent.getLastTimeUsed()) {
                        recent = s;
                    }
                }
                if (recent != null) return recent.getPackageName();
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private void vibrateBrief() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(180);
            }
        } catch (Exception ignored) {
        }
    }
}
