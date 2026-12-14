package com.uniqueselect.calendar;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final String PREFS = "calendar_settings";
    private static final String PREF_THEME = "theme_color";
    private static final String PREF_WEEK_START = "week_start";
    private static final String DEFAULT_THEME = "#F43F5E";
    private static final String REPO_URL = "https://github.com/uniqueselect/Calendar/";

    private static final int REQUEST_CALENDAR_PERMS = 8101;
    private static final int REQUEST_NOTIF_PERM = 8102;
    private static final int REQUEST_EXPORT_ICS = 8103;
    private static final int REQUEST_IMPORT_ICS = 8104;

    private FrameLayout rootContainer;
    private WebView webView;
    private boolean pageReady;
    private volatile boolean modalOpen;
    private String pendingJumpDate = "";
    private String pendingIcsExport = "";
    private final CalendarBridge bridge = new CalendarBridge();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int bgColor = Color.rgb(12, 15, 20);
        setBars(bgColor);
        getWindow().setBackgroundDrawable(new ColorDrawable(bgColor));

        rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(bgColor);

        webView = new WebView(this);
        webView.setBackgroundColor(bgColor);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rootContainer.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(rootContainer);

        applySystemBarInsets();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setDatabaseEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);

        webView.addJavascriptInterface(bridge, "AndroidCalendar");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady = true;
                SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
                String savedTheme = prefs.getString(PREF_THEME, DEFAULT_THEME);
                String weekStart = prefs.getString(PREF_WEEK_START, "sun");
                StringBuilder js = new StringBuilder();
                js.append("if(window.nativeReady) nativeReady(")
                        .append(JSONObject.quote(savedTheme))
                        .append(",")
                        .append(JSONObject.quote(weekStart))
                        .append(");");
                if (!pendingJumpDate.isEmpty()) {
                    js.append("if(window.jumpToDateFromNative) jumpToDateFromNative(")
                            .append(JSONObject.quote(pendingJumpDate))
                            .append(");");
                    pendingJumpDate = "";
                }
                webView.evaluateJavascript(js.toString(), null);
            }
        });

        webView.loadUrl("file:///android_asset/webroot/index.html");
        handleIncomingIntent(getIntent());
        ReminderHelper.scheduleAll(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        Uri data = intent.getData();
        if (data == null) return;

        if ("unique-calendar".equalsIgnoreCase(data.getScheme()) && "date".equalsIgnoreCase(data.getHost())) {
            String path = data.getPath();
            if (path != null && path.length() > 1) {
                String dateYmd = path.substring(1).trim();
                if (CalendarStore.parseYmd(dateYmd) != null) {
                    if (pageReady) {
                        notifyJs("if(window.jumpToDateFromNative) jumpToDateFromNative("
                                + JSONObject.quote(dateYmd) + ");");
                    } else {
                        pendingJumpDate = dateYmd;
                    }
                }
            }
            return;
        }

        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            String mime = intent.getType();
            String path = data.toString().toLowerCase(java.util.Locale.US);
            if ("text/calendar".equalsIgnoreCase(mime) || path.endsWith(".ics")) {
                importIcsUri(data);
            }
        }
    }

    private void applySystemBarInsets() {
        if (Build.VERSION.SDK_INT >= 20) {
            rootContainer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    int left = 0, top = 0, right = 0, bottom = 0;
                    if (Build.VERSION.SDK_INT >= 30) {
                        android.graphics.Insets bars = insets.getInsets(
                                WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                        left = bars.left;
                        top = bars.top;
                        right = bars.right;
                        bottom = bars.bottom;
                    } else {
                        left = insets.getSystemWindowInsetLeft();
                        top = insets.getSystemWindowInsetTop();
                        right = insets.getSystemWindowInsetRight();
                        bottom = insets.getSystemWindowInsetBottom();
                    }
                    v.setPadding(left, top, right, bottom);
                    return insets;
                }
            });
            rootContainer.requestApplyInsets();
        }
    }

    private void setBars(int bgColor) {
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                Window window = getWindow();
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                window.setStatusBarColor(bgColor);
                window.setNavigationBarColor(bgColor);
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void onBackPressed() {
        if (modalOpen && pageReady && webView != null) {
            webView.evaluateJavascript("if(window.closeTopModal) closeTopModal();", null);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pageReady) {
            notifyJs("if(window.refreshCalendar) refreshCalendar();");
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.removeJavascriptInterface("AndroidCalendar");
            webView.destroy();
        }
        super.onDestroy();
    }

    private boolean hasPermission(String perm) {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasReadCalendar() {
        return hasPermission(Manifest.permission.READ_CALENDAR);
    }

    private boolean hasWriteCalendar() {
        return hasPermission(Manifest.permission.WRITE_CALENDAR);
    }

    private boolean hasNotifications() {
        return Build.VERSION.SDK_INT < 33 || hasPermission(Manifest.permission.POST_NOTIFICATIONS);
    }

    private void requestCalendarPerms() {
        if (Build.VERSION.SDK_INT < 23) return;
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.READ_CALENDAR);
        perms.add(Manifest.permission.WRITE_CALENDAR);
        if (Build.VERSION.SDK_INT >= 33 && !hasNotifications()) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        requestPermissions(perms.toArray(new String[0]), REQUEST_CALENDAR_PERMS);
    }

    private void requestNotificationPermIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 && !hasNotifications()) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIF_PERM);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (pageReady) {
            notifyJs("if(window.refreshCalendar) refreshCalendar();");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        if (requestCode == REQUEST_EXPORT_ICS) {
            try {
                OutputStream os = getContentResolver().openOutputStream(uri);
                if (os != null) {
                    try {
                        os.write(pendingIcsExport.getBytes(StandardCharsets.UTF_8));
                        os.flush();
                    } finally {
                        os.close();
                    }
                    notifyJs("if(window.showToast) showToast('Calendar backup saved (.ics)');");
                }
            } catch (Exception e) {
                notifyJs("if(window.showToast) showToast('Could not save .ics file');");
            }
            pendingIcsExport = "";
        } else if (requestCode == REQUEST_IMPORT_ICS) {
            importIcsUri(uri);
        }
    }

    private void importIcsUri(Uri uri) {
        try {
            InputStream is = getContentResolver().openInputStream(uri);
            if (is == null) return;
            StringBuilder sb = new StringBuilder();
            BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            try {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            } finally {
                br.close();
            }
            int count = CalendarStore.importIcs(this, sb.toString());
            if (pageReady) {
                notifyJs("if(window.refreshCalendar) refreshCalendar();"
                        + "if(window.showToast) showToast(" + JSONObject.quote(
                        count > 0 ? ("Imported " + count + " event(s)") : "No events found in .ics file") + ");");
            }
        } catch (Exception e) {
            if (pageReady) {
                notifyJs("if(window.showToast) showToast('Could not read .ics file');");
            }
        }
    }

    private void notifyJs(final String script) {
        if (!pageReady || webView == null) return;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(script, null);
                }
            }
        });
    }

    private final class CalendarBridge {
        @JavascriptInterface
        public String getMonthData(int year, int month1Based) {
            return CalendarStore.loadMonthAndAgenda(
                    MainActivity.this, year, month1Based,
                    hasReadCalendar(), hasWriteCalendar()).toString();
        }

        @JavascriptInterface
        public String saveEvent(String jsonStr) {
            JSONObject res = CalendarStore.saveEvent(MainActivity.this, jsonStr, hasWriteCalendar());
            try {
                JSONObject req = new JSONObject(jsonStr);
                if (req.optInt("reminderMins", -1) >= 0) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            requestNotificationPermIfNeeded();
                        }
                    });
                }
            } catch (Exception ignored) {}
            return res.toString();
        }

        @JavascriptInterface
        public boolean deleteEvent(String id) {
            return CalendarStore.deleteEvent(MainActivity.this, id, hasWriteCalendar());
        }

        @JavascriptInterface
        public void requestCalendarAccess() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    requestCalendarPerms();
                }
            });
        }

        @JavascriptInterface
        public void exportIcs() {
            pendingIcsExport = CalendarStore.exportLocalEventsIcs(MainActivity.this);
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("text/calendar");
                        intent.putExtra(Intent.EXTRA_TITLE, "unique-select-calendar.ics");
                        startActivityForResult(intent, REQUEST_EXPORT_ICS);
                    } catch (Exception e) {
                        shareText("Calendar Backup (.ics)", pendingIcsExport);
                    }
                }
            });
        }

        @JavascriptInterface
        public void importIcs() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("*/*");
                        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/calendar", "text/plain", "application/octet-stream"});
                        startActivityForResult(intent, REQUEST_IMPORT_ICS);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "No file picker available.", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        @JavascriptInterface
        public void shareEvent(final String title, final String summary) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    shareText(title == null ? "Event" : title, summary == null ? "" : summary);
                }
            });
        }

        @JavascriptInterface
        public String getThemeColor() {
            return getSharedPreferences(PREFS, MODE_PRIVATE).getString(PREF_THEME, DEFAULT_THEME);
        }

        @JavascriptInterface
        public void saveThemeColor(String color) {
            if (color == null || !color.matches("#[0-9a-fA-F]{6}")) return;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(PREF_THEME, color.toUpperCase()).apply();
        }

        @JavascriptInterface
        public String getWeekStart() {
            return getSharedPreferences(PREFS, MODE_PRIVATE).getString(PREF_WEEK_START, "sun");
        }

        @JavascriptInterface
        public void saveWeekStart(String weekStart) {
            String clean = "mon".equals(weekStart) ? "mon" : "sun";
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(PREF_WEEK_START, clean).apply();
        }

        @JavascriptInterface
        public void copyText(String text) {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("Calendar", text == null ? "" : text));
            }
        }

        @JavascriptInterface
        public void setModalOpen(boolean open) {
            modalOpen = open;
        }

        @JavascriptInterface
        public void openRepository() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL)));
                    } catch (Exception ignored) {
                        Toast.makeText(MainActivity.this, "No browser available.", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
    }

    private void shareText(String title, String content) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, title);
            send.putExtra(Intent.EXTRA_TEXT, content);
            startActivity(Intent.createChooser(send, "Share " + title));
        } catch (Exception e) {
            Toast.makeText(this, "Could not open share sheet.", Toast.LENGTH_SHORT).show();
        }
    }
}
