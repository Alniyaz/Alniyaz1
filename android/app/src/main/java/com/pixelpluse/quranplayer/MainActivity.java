package com.pixelpluse.quranplayer;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows the app's screen (assets/www/index.html) in a WebView and connects it to PlayerService
 * through the "AndroidPlayer" JavaScript bridge.
 */
public class MainActivity extends Activity implements PlayerService.Listener {

    private static final int PICK_AUDIO = 42;

    private WebView web;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean pageReady;
    private float insetTop, insetBottom;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            PlayerService s = PlayerService.get();
            if (s != null && s.isPlaying()) pushState();
            main.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        web = new WebView(this);
        web.setBackgroundColor(0xFF062E24);
        setContentView(web);

        // Draw edge-to-edge and tell the page how much room the status / navigation bars take.
        web.setOnApplyWindowInsetsListener((v, insets) -> {
            float d = getResources().getDisplayMetrics().density;
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars());
                top = i.top; bottom = i.bottom;
            } else {
                top = insets.getSystemWindowInsetTop(); bottom = insets.getSystemWindowInsetBottom();
            }
            insetTop = top / d; insetBottom = bottom / d;
            pushInsets();
            return insets;
        });

        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setAllowFileAccess(true);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(new Bridge(), "AndroidPlayer");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                pageReady = true;
                pushInsets();
                pushState();
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if ("file".equals(u.getScheme())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
        });
        web.loadUrl("file:///android_asset/www/index.html");

        startService(new Intent(this, PlayerService.class));

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        PlayerService.listener = this;
        main.post(tick);
        pushState();
    }

    @Override protected void onStop() {
        PlayerService.listener = null;
        main.removeCallbacks(tick);
        super.onStop();
    }

    @Override protected void onDestroy() {
        PlayerService s = PlayerService.get();
        if (s != null && !s.isPlaying()) s.stopPlayback();
        web.destroy();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        moveTaskToBack(true);       // like music apps: Back keeps the recitation playing
    }

    @Override public void onPlayerStateChanged() { pushState(); }

    // ---------------------------------------------------------------- native → page

    private void js(String code) { if (pageReady) web.evaluateJavascript(code, null); }

    private void pushInsets() { js("window.__setInsets&&window.__setInsets(" + insetTop + "," + insetBottom + ")"); }

    private void pushState() {
        PlayerService s = PlayerService.get();
        if (s == null || !pageReady) return;
        try {
            JSONObject o = new JSONObject();
            o.put("index", s.getIndex());
            o.put("playing", s.isPlaying());
            o.put("loading", s.isLoading());
            o.put("error", s.hasError());
            o.put("pos", s.getPosition());
            o.put("dur", s.getDuration());
            js("window.__nativeState&&window.__nativeState(" + o + ")");
        } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- picking local files

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_AUDIO || resultCode != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        JSONArray out = new JSONArray();
        ContentResolver cr = getContentResolver();
        for (Uri u : uris) {
            try { cr.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
            String name = u.getLastPathSegment();
            try (Cursor c = cr.query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst()) name = c.getString(0);
            } catch (Exception ignored) { }
            try { out.put(new JSONObject().put("uri", u.toString()).put("name", name)); } catch (Exception ignored) { }
        }
        if (out.length() > 0) js("window.__filesPicked&&window.__filesPicked(" + out + ")");
    }

    // ---------------------------------------------------------------- page → native

    private class Bridge {
        @JavascriptInterface public void ready() { main.post(MainActivity.this::pushState); }

        @JavascriptInterface public void setQueue(String json, int start, boolean autoplay) {
            List<PlayerService.Track> tracks = new ArrayList<>();
            try {
                JSONArray a = new JSONArray(json);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    tracks.add(new PlayerService.Track(o.getString("url"), o.optString("title"), o.optString("subtitle")));
                }
            } catch (Exception e) { return; }
            main.post(() -> PlayerService.with(MainActivity.this, s -> s.setQueue(tracks, start, autoplay)));
        }

        @JavascriptInterface public void toggle() { main.post(() -> PlayerService.with(MainActivity.this, PlayerService::toggle)); }
        @JavascriptInterface public void next() { main.post(() -> PlayerService.with(MainActivity.this, PlayerService::next)); }
        @JavascriptInterface public void prev() { main.post(() -> PlayerService.with(MainActivity.this, PlayerService::prev)); }
        @JavascriptInterface public void seek(int ms) { main.post(() -> PlayerService.with(MainActivity.this, s -> s.seekTo(ms))); }

        @JavascriptInterface public void setOptions(boolean repeat, boolean autoNext) {
            main.post(() -> PlayerService.with(MainActivity.this, s -> s.setOptions(repeat, autoNext)));
        }

        @JavascriptInterface public void pickFiles() {
            main.post(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("audio/*")
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try { startActivityForResult(i, PICK_AUDIO); } catch (Exception ignored) { }
            });
        }

        @JavascriptInterface public void forget(String uri) {
            main.post(() -> {
                try { getContentResolver().releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                catch (Exception ignored) { }
            });
        }
    }
}
