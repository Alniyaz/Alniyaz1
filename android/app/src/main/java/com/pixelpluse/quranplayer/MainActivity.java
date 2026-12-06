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
import android.provider.DocumentsContract;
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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Shows the app's screen (assets/www/index.html) in a WebView and connects it to PlayerService
 * through the "AndroidPlayer" JavaScript bridge.
 */
public class MainActivity extends Activity implements PlayerService.Listener {

    private static final int PICK_AUDIO = 42;
    private static final int PICK_FOLDER = 43;
    private static final int MAX_TEXT_ZOOM = 130;   // big system fonts: scale text, but keep the layout usable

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
        ws.setTextZoom(Math.min(ws.getTextZoom(), MAX_TEXT_ZOOM));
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
        // The page closes menus / playlists first; otherwise go to background and keep playing (like music apps).
        if (!pageReady) { moveTaskToBack(true); return; }
        web.evaluateJavascript("window.__back ? window.__back() : false", v -> { if (!"true".equals(v)) moveTaskToBack(true); });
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
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == PICK_AUDIO) {
            List<Uri> uris = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            JSONArray out = new JSONArray();
            int skipped = 0;
            ContentResolver cr = getContentResolver();
            for (Uri u : uris) {
                String name = u.getLastPathSegment(), mime = cr.getType(u);
                try (Cursor c = cr.query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (c != null && c.moveToFirst() && c.getString(0) != null) name = c.getString(0);
                } catch (Exception ignored) { }
                if (!isAudio(name, mime)) { skipped++; continue; }
                try { cr.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
                try { out.put(new JSONObject().put("uri", u.toString()).put("name", name)); } catch (Exception ignored) { }
            }
            js("window.__filesPicked&&window.__filesPicked(" + out + "," + skipped + ")");
        } else if (requestCode == PICK_FOLDER && data.getData() != null) {
            Uri tree = data.getData();
            try { getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
            js("window.__scanning&&window.__scanning()");
            new Thread(() -> {
                JSONArray out = new JSONArray();
                int[] skipped = {0};
                scanFolder(tree, out, skipped);
                main.post(() -> js("window.__filesPicked&&window.__filesPicked(" + out + "," + skipped[0] + ")"));
            }).start();
        }
    }

    private static final String[] AUDIO_EXT = {".mp3", ".m4a", ".aac", ".ogg", ".oga", ".opus", ".wav", ".flac", ".amr", ".3gp", ".mp4", ".m4b", ".mka", ".webm"};

    /** Some phones label MP3s as "application/octet-stream", so the file name is checked as well. */
    private static boolean isAudio(String name, String mime) {
        if (mime != null && mime.startsWith("audio/")) return true;
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        for (String e : AUDIO_EXT) if (n.endsWith(e)) return true;
        return false;
    }

    /** Lists audio files in a picked folder and its sub-folders (up to 4 levels, 3000 files). */
    private void scanFolder(Uri tree, JSONArray out, int[] skipped) {
        ContentResolver cr = getContentResolver();
        Deque<Object[]> todo = new ArrayDeque<>();
        todo.push(new Object[]{DocumentsContract.getTreeDocumentId(tree), 0});
        String[] cols = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE};
        while (!todo.isEmpty() && out.length() < 3000) {
            Object[] cur = todo.pop();
            String docId = (String) cur[0];
            int depth = (Integer) cur[1];
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
            try (Cursor c = cr.query(children, cols, null, null, null)) {
                while (c != null && c.moveToNext()) {
                    String id = c.getString(0), name = c.getString(1), mime = c.getString(2);
                    if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                        if (depth < 4) todo.push(new Object[]{id, depth + 1});
                    } else if (isAudio(name, mime)) {
                        Uri u = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                        try { out.put(new JSONObject().put("uri", u.toString()).put("name", name)); } catch (Exception ignored) { }
                    } else {
                        skipped[0]++;
                    }
                }
            } catch (Exception ignored) { }
        }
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
                        .setType("*/*")          // "audio/*" hides MP3s that some phones mislabel; files are checked after picking
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try { startActivityForResult(i, PICK_AUDIO); } catch (Exception ignored) { }
            });
        }

        @JavascriptInterface public void pickFolder() {
            main.post(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try { startActivityForResult(i, PICK_FOLDER); } catch (Exception ignored) { }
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
