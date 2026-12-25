package com.deepstudy.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AppOpsManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQ_FILE_CHOOSER = 2001;
    private static final int REQ_NOTIFICATIONS = 2002;

    private WebView webView;
    private boolean pageLoaded = false;
    private String pendingBlockedApp = null;
    private ValueCallback<Uri[]> filePathCallback;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int bgColor = Color.parseColor("#000000");

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bgColor);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        } else {
            root.setFitsSystemWindows(true);
        }

        webView = new WebView(this);
        webView.setBackgroundColor(bgColor);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setHapticFeedbackEnabled(true);
        webView.setOnLongClickListener(v -> {
            WebView.HitTestResult hit = webView.getHitTestResult();
            return hit == null || hit.getType() != WebView.HitTestResult.EDIT_TEXT_TYPE;
        });

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);

        webView.addJavascriptInterface(new AndroidShieldBridge(), "AndroidShield");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleExternalUri(request != null ? request.getUrl() : null);
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleExternalUri(url != null ? Uri.parse(url) : null);
            }

            private boolean handleExternalUri(Uri uri) {
                if (uri == null) return false;
                String scheme = uri.getScheme();
                if ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme)) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(intent);
                    } catch (Exception ignored) {
                    }
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                pageLoaded = true;
                if (pendingBlockedApp != null) {
                    notifyJsBlocked(pendingBlockedApp);
                    pendingBlockedApp = null;
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView wv, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = cb;
                try {
                    Intent intent = params.createIntent();
                    startActivityForResult(intent, REQ_FILE_CHOOSER);
                    return true;
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
            }
        });

        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        setContentView(root);

        webView.loadUrl("file:///android_asset/index.html");
        handleBlockedIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleBlockedIntent(intent);
    }

    private void handleBlockedIntent(Intent intent) {
        if (intent == null) return;
        String blocked = intent.getStringExtra(FocusBlockerService.EXTRA_BLOCKED_APP);
        if (blocked != null && !blocked.trim().isEmpty()) {
            intent.removeExtra(FocusBlockerService.EXTRA_BLOCKED_APP);
            if (pageLoaded) {
                notifyJsBlocked(blocked.trim());
            } else {
                pendingBlockedApp = blocked.trim();
            }
        }
    }

    private void notifyJsBlocked(String appName) {
        String quoted = JSONObject.quote(appName);
        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript(
                        "window.onNativeAppBlocked && window.onNativeAppBlocked(" + quoted + ");",
                        null
                );
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pageLoaded && webView != null) {
            webView.evaluateJavascript(
                    "window.onAndroidPermissionsChanged && window.onAndroidPermissionsChanged();",
                    null
            );
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE_CHOOSER) {
            if (filePathCallback == null) return;
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null) {
                Uri uri = data.getData();
                if (uri != null) {
                    results = new Uri[]{uri};
                } else if (data.getClipData() != null && data.getClipData().getItemCount() > 0) {
                    results = new Uri[]{data.getClipData().getItemAt(0).getUri()};
                }
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null && pageLoaded) {
            webView.evaluateJavascript(
                    "(window.handleAndroidBack ? window.handleAndroidBack() : false)",
                    val -> {
                        if (!"true".equals(val)) {
                            MainActivity.super.onBackPressed();
                        }
                    }
            );
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private boolean hasUsageStatsPermission() {
        try {
            AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            if (appOps == null) return false;
            int mode;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                mode = appOps.unsafeCheckOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        getPackageName()
                );
            } else {
                mode = appOps.checkOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        getPackageName()
                );
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean hasOverlayPermission() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
    }

    private boolean hasNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return true;
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private void ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission()) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    private class AndroidShieldBridge {
        @JavascriptInterface
        public String getDeviceStatus() {
            try {
                JSONObject o = new JSONObject();
                o.put("isAndroid", true);
                o.put("hasUsage", hasUsageStatsPermission());
                o.put("hasOverlay", hasOverlayPermission());
                o.put("hasNotifications", hasNotificationPermission());
                o.put("serviceRunning", FocusBlockerService.isSessionActive());
                o.put("lastBlockedApp", FocusBlockerService.lastBlockedApp);
                return o.toString();
            } catch (Exception e) {
                return "{\"isAndroid\":true}";
            }
        }

        @JavascriptInterface
        public String getInstalledApps() {
            try {
                PackageManager pm = getPackageManager();
                Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
                mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);

                String myPkg = getPackageName();
                Set<String> seen = new HashSet<>();
                List<JSONObject> items = new ArrayList<>();

                for (ResolveInfo info : resolved) {
                    if (info.activityInfo == null) continue;
                    String pkg = info.activityInfo.packageName;
                    if (pkg == null || pkg.equals(myPkg) || seen.contains(pkg)) continue;
                    // Never suggest blocking critical system settings or dialer
                    if (pkg.equals("com.android.settings")
                            || pkg.equals("com.android.phone")
                            || pkg.equals("com.google.android.dialer")) {
                        continue;
                    }
                    seen.add(pkg);
                    CharSequence labelCs = info.loadLabel(pm);
                    String label = labelCs != null ? labelCs.toString().trim() : pkg;
                    if (label.isEmpty()) label = pkg;
                    JSONObject obj = new JSONObject();
                    obj.put("name", label);
                    obj.put("packageName", pkg);
                    items.add(obj);
                }

                Collections.sort(items, (a, b) ->
                        a.optString("name", "").compareToIgnoreCase(b.optString("name", "")));

                JSONArray arr = new JSONArray();
                for (JSONObject o : items) arr.put(o);
                return arr.toString();
            } catch (Exception e) {
                return "[]";
            }
        }

        @JavascriptInterface
        public void syncBlockedApps(String jsonArray) {
            SharedPreferences prefs = getSharedPreferences(FocusBlockerService.PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putString(FocusBlockerService.KEY_BLOCKED_JSON, jsonArray != null ? jsonArray : "[]").apply();
            if (FocusBlockerService.isRunning) {
                Intent i = new Intent(MainActivity.this, FocusBlockerService.class);
                i.setAction(FocusBlockerService.ACTION_UPDATE);
                try {
                    startService(i);
                } catch (Exception ignored) {
                }
            }
        }

        @JavascriptInterface
        public void startNativeBlock(String subject) {
            FocusBlockerService.sessionActiveFlag = true;
            runOnUiThread(() -> {
                ensureNotificationPermission();
                if (!hasUsageStatsPermission()) {
                    return;
                }
                Intent i = new Intent(MainActivity.this, FocusBlockerService.class);
                i.setAction(FocusBlockerService.ACTION_START);
                i.putExtra(FocusBlockerService.EXTRA_SUBJECT, subject != null ? subject : "Core Study");
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(i);
                    } else {
                        startService(i);
                    }
                } catch (Exception ignored) {
                }
            });
        }

        @JavascriptInterface
        public void stopNativeBlock() {
            FocusBlockerService.sessionActiveFlag = false;
            Intent i = new Intent(MainActivity.this, FocusBlockerService.class);
            i.setAction(FocusBlockerService.ACTION_STOP);
            try {
                startService(i);
            } catch (Exception ignored) {
            }
        }

        @JavascriptInterface
        public void requestUsagePermission() {
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Exception e) {
                    try {
                        startActivity(new Intent(Settings.ACTION_SETTINGS));
                    } catch (Exception ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public void requestOverlayPermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    try {
                        Intent i = new Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())
                        );
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                    } catch (Exception ignored) {
                    }
                }
            });
        }

        @JavascriptInterface
        public void requestNotificationPermission() {
            runOnUiThread(MainActivity.this::ensureNotificationPermission);
        }

        @JavascriptInterface
        public void copyText(String text) {
            runOnUiThread(() -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("DeepStudy", text != null ? text : ""));
                }
            });
        }

        @JavascriptInterface
        public void shareJson(String filename, String jsonContent) {
            runOnUiThread(() -> {
                try {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("application/json");
                    send.putExtra(Intent.EXTRA_SUBJECT, filename != null ? filename : "deepstudy-backup.json");
                    send.putExtra(Intent.EXTRA_TEXT, jsonContent != null ? jsonContent : "{}");
                    startActivity(Intent.createChooser(send, "Save or share DeepStudy backup"));
                } catch (Exception ignored) {
                }
            });
        }

        @JavascriptInterface
        public void vibrate(int ms) {
            try {
                Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v == null || !v.hasVibrator()) return;
                long dur = Math.max(10, Math.min(800, ms));
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(dur);
                }
            } catch (Exception ignored) {
            }
        }
    }
}
