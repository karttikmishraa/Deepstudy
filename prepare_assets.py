from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = str(ROOT / 'web' / 'deepstudy.html')
DST = str(ROOT / 'android' / 'assets' / 'index.html')

html = open(SRC, 'r', encoding='utf-8').read()

# 1. Switch remote Tailwind CDN to bundled offline file
html = html.replace(
    '<script src="https://www.gstatic.com/antigravity/web/dev/tailwindcss.min.js"></script>',
    '<script src="./tailwindcss.min.js"></script>'
)

# 2. Pure OLED Dark Black theme tokens for Android WebView
theme_css = """
  <style id="android-theme-tokens">
    :root {
      --background: #000000;
      --content: rgba(255, 255, 255, 0.04);
      --card: rgba(255, 255, 255, 0.045);
      --sidebar: #050507;
      --border: rgba(255, 255, 255, 0.10);
      --card-border: rgba(255, 255, 255, 0.08);
      --foreground: #FFFFFF;
      --muted-foreground: #A1A1AA;
      --placeholder: #52525B;
      --code-foreground: #DBEAFE;
      --primary: #2563EB;
      --primary-foreground: #FFFFFF;
      --secondary: rgba(255, 255, 255, 0.075);
      --secondary-foreground: #FFFFFF;
      --accent: rgba(37, 99, 235, 0.14);
      --link: #60A5FA;
      --success: #34C759;
      --warning: #F59E0B;
      --error: #EF4444;
      --chart-1: #2563EB;
      --chart-2: #3B82F6;
      --chart-3: #60A5FA;
      --chart-4: #93C5FD;
      --chart-5: #1D4ED8;
      --chart-6: #BFDBFE;
      font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "SF Pro Text", "Inter", system-ui, "Segoe UI", Roboto, sans-serif;
      font-size: 14px;
      color-scheme: dark;
    }
    body {
      margin: 0;
      background: #000000;
      -webkit-tap-highlight-color: transparent;
    }
  </style>
"""

html = html.replace('<style>', theme_css + '\n  <style>', 1)

# 3. Add Android Native Blocker permission status banner (Play Protect-safe — no AccessibilityService)
android_ui = """              <div id="android-shield-panel" class="hidden p-3 rounded-2xl bg-[var(--content)] border border-[var(--border)] space-y-2 text-xs">
                <div class="flex items-center justify-between gap-2">
                  <span class="font-medium text-[var(--foreground)]">Native Android App Blocker</span>
                  <span id="android-blocker-state" class="text-[var(--muted-foreground)]">Setup needed</span>
                </div>
                <div class="flex flex-wrap gap-1.5">
                  <button type="button" id="btn-android-usage" class="px-2.5 py-1 rounded-full bg-[var(--secondary)] text-[var(--foreground)] font-medium cursor-pointer">Usage Access</button>
                  <button type="button" id="btn-android-overlay" class="px-2.5 py-1 rounded-full bg-[var(--secondary)] text-[var(--foreground)] font-medium cursor-pointer">Display Over Apps</button>
                  <button type="button" id="btn-android-notif" class="px-2.5 py-1 rounded-full bg-[var(--secondary)] text-[var(--foreground)] font-medium cursor-pointer">Notifications</button>
                </div>
              </div>
              <div id="shield-chips-preview" """

assert '<div id="shield-chips-preview" ' in html, 'Missing shield-chips-preview anchor'
html = html.replace('<div id="shield-chips-preview" ', android_ui, 1)

# 4. Add native bridge JS wiring before Initial Hydration
bridge_js = """
      // ---------- Android Native Bridge (Play Protect-safe App Blocking inside APK) ----------
      const isAndroidApp = () => !!(window.AndroidShield && typeof window.AndroidShield.getDeviceStatus === 'function');

      const getAndroidStatus = () => {
        if (!isAndroidApp()) return null;
        try {
          return JSON.parse(window.AndroidShield.getDeviceStatus());
        } catch {
          return null;
        }
      };

      const syncNativeBlockedApps = () => {
        if (!isAndroidApp()) return;
        try {
          window.AndroidShield.syncBlockedApps(JSON.stringify(state.blockedApps || []));
        } catch {}
      };

      const startNativeBlockerIfArmed = () => {
        if (!isAndroidApp() || !state.settings.shieldEnabled || timer.phase !== 'focus') return;
        try {
          syncNativeBlockedApps();
          window.AndroidShield.startNativeBlock(state.activeSubject || 'Core Study');
        } catch {}
      };

      const stopNativeBlocker = () => {
        if (!isAndroidApp()) return;
        try {
          window.AndroidShield.stopNativeBlock();
        } catch {}
      };

      const updateAndroidPanel = () => {
        const panel = document.getElementById('android-shield-panel');
        if (!panel) return;
        const st = getAndroidStatus();
        if (!st) {
          panel.classList.add('hidden');
          return;
        }
        panel.classList.remove('hidden');
        const stateEl = document.getElementById('android-blocker-state');
        const usageBtn = document.getElementById('btn-android-usage');
        const overlayBtn = document.getElementById('btn-android-overlay');
        const notifBtn = document.getElementById('btn-android-notif');

        if (st.hasUsage && st.hasOverlay) {
          stateEl.textContent = st.serviceRunning ? 'Active & guarding' : 'Ready';
          stateEl.className = 'text-[var(--success)] font-medium';
        } else {
          stateEl.textContent = 'Setup needed';
          stateEl.className = 'text-[var(--warning)] font-medium';
        }

        const stylePermBtn = (btn, ok, label) => {
          btn.textContent = ok ? `✓ ${label}` : `Enable ${label}`;
          btn.className = `px-2.5 py-1 rounded-full font-medium cursor-pointer ${
            ok
              ? 'bg-[var(--card)] border border-[var(--border)] text-[var(--success)]'
              : 'bg-[var(--primary)] text-[var(--primary-foreground)]'
          }`;
        };
        stylePermBtn(usageBtn, !!st.hasUsage, 'Usage Access');
        stylePermBtn(overlayBtn, !!st.hasOverlay, 'Display Over Apps');
        stylePermBtn(notifBtn, !!st.hasNotifications, 'Notifications');
      };

      if (isAndroidApp()) {
        document.getElementById('btn-android-usage').addEventListener('click', () => window.AndroidShield.requestUsagePermission());
        document.getElementById('btn-android-overlay').addEventListener('click', () => window.AndroidShield.requestOverlayPermission());
        document.getElementById('btn-android-notif').addEventListener('click', () => window.AndroidShield.requestNotificationPermission());
      }

      window.onAndroidPermissionsChanged = () => {
        if (timer.running && timer.phase === 'focus' && state.settings.shieldEnabled) {
          startNativeBlockerIfArmed();
        }
        updateAndroidPanel();
      };

      window.onNativeAppBlocked = (appName) => {
        if (!appName) return;
        leftFocusAt = null;
        if (timer.running && timer.phase === 'focus') {
          timer.distractions += 1;
        }
        logDistractionApp(appName);
        const alertEl = document.getElementById('distraction-alert');
        document.getElementById('distraction-alert-text').textContent =
          `Blocked ${appName} — stay locked in!`;
        alertEl.classList.remove('hidden');
        renderTimer();
        showToast(`Blocked ${appName}. Back to studying!`);
      };

      window.handleAndroidBack = () => {
        if (!modalOverlay.classList.contains('hidden')) {
          closeModal();
          return true;
        }
        const lockEl = document.getElementById('focus-lock-overlay');
        if (lockEl && !lockEl.classList.contains('hidden')) {
          showToast('Hold 3s to Unlock to exit Focus Lock Screen.');
          return true;
        }
        if (currentTab === 'recall' && activeDeckId) {
          activeDeckId = null;
          cramMode = false;
          renderRecall();
          return true;
        }
        if (currentTab !== 'focus') {
          switchTab('focus', true);
          return true;
        }
        return false;
      };

      // ---------- Initial Hydration ----------"""

assert '// ---------- Initial Hydration ----------' in html, 'Missing hydration marker'
html = html.replace('// ---------- Initial Hydration ----------', bridge_js, 1)

# 5. Hook native start/stop/sync/share/clipboard/vibrate cleanly
html = html.replace(
    'startTimerTick();\n        renderTimer();',
    'startTimerTick();\n        startNativeBlockerIfArmed();\n        renderTimer();',
    1
)
html = html.replace(
    'stopTimerTick();\n        renderTimer();',
    'stopTimerTick();\n        stopNativeBlocker();\n        renderTimer();',
    1
)
html = html.replace(
    'closeFocusLock();\n        playChime();',
    'closeFocusLock();\n        stopNativeBlocker();\n        if (isAndroidApp()) { try { window.AndroidShield.vibrate(250); } catch {} }\n        playChime();',
    1
)
html = html.replace(
    'const renderShield = () => {',
    'const renderShield = () => {\n        if (typeof syncNativeBlockedApps === "function") syncNativeBlockedApps();\n        if (typeof updateAndroidPanel === "function") updateAndroidPanel();',
    1
)
html = html.replace(
    'state.settings.shieldEnabled = !state.settings.shieldEnabled;\n        saveState();\n        renderShield();',
    'state.settings.shieldEnabled = !state.settings.shieldEnabled;\n        saveState();\n        if (!state.settings.shieldEnabled) stopNativeBlocker();\n        else if (timer.running && timer.phase === "focus") startNativeBlockerIfArmed();\n        renderShield();',
    1
)
html = html.replace(
    "const blob = new Blob([JSON.stringify(state, null, 2)], { type: 'application/json' });",
    """const jsonStr = JSON.stringify(state, null, 2);
        if (isAndroidApp() && typeof window.AndroidShield.shareJson === 'function') {
          window.AndroidShield.shareJson(`deepstudy-backup-${todayKey()}.json`, jsonStr);
          showToast('Opening share sheet to save backup.');
          return;
        }
        const blob = new Blob([jsonStr], { type: 'application/json' });""",
    1
)
html = html.replace(
    'if (navigator.clipboard && navigator.clipboard.writeText) {',
    'if (isAndroidApp() && typeof window.AndroidShield.copyText === "function") {\n            window.AndroidShield.copyText(text);\n          } else if (navigator.clipboard && navigator.clipboard.writeText) {',
    1
)
html = html.replace(
    "renderShield();\n      resetTimerState('focus');",
    "renderShield();\n      updateAndroidPanel();\n      resetTimerState('focus');",
    1
)
html = html.replace(
    "stopTimerTick();\n        timer.phase = phase;",
    "stopTimerTick();\n        if (typeof stopNativeBlocker === 'function') stopNativeBlocker();\n        timer.phase = phase;",
    1
)

assert 'gstatic.com' not in html, 'Remote gstatic URL still present!'

with open(DST, 'w', encoding='utf-8') as f:
    f.write(html)

print('Wrote', DST, 'bytes:', len(html.encode('utf-8')))
