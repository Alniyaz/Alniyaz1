package com.pixelpluse.quranplayer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Plays suras with MediaPlayer inside a foreground service, so playback continues with the
 * screen off or the app in the background. Shows a media notification + lock-screen controls
 * and handles audio focus (calls, other apps) and headphone unplugging.
 * The queue lives here, so "play next sura" works even when the app's screen is not running.
 */
public class PlayerService extends Service implements
        MediaPlayer.OnPreparedListener, MediaPlayer.OnCompletionListener,
        MediaPlayer.OnErrorListener, AudioManager.OnAudioFocusChangeListener {

    public static final String ACTION_TOGGLE = "com.pixelpluse.quranplayer.TOGGLE";
    public static final String ACTION_NEXT = "com.pixelpluse.quranplayer.NEXT";
    public static final String ACTION_PREV = "com.pixelpluse.quranplayer.PREV";
    public static final String ACTION_STOP = "com.pixelpluse.quranplayer.STOP";

    private static final String CHANNEL = "playback";
    private static final int NOTIF_ID = 1;

    public interface Listener { void onPlayerStateChanged(); }

    public static class Track {
        final String url, title, subtitle;
        Track(String url, String title, String subtitle) { this.url = url; this.title = title; this.subtitle = subtitle; }
    }

    private static PlayerService instance;
    private static final List<Consumer<PlayerService>> pending = new ArrayList<>();
    static Listener listener;

    /** Runs the action on the service, starting it first if needed. Main thread only. */
    static void with(Context ctx, Consumer<PlayerService> action) {
        if (instance != null) { action.accept(instance); return; }
        pending.add(action);
        ctx.startService(new Intent(ctx, PlayerService.class));
    }
    static PlayerService get() { return instance; }

    private final List<Track> queue = new ArrayList<>();
    private int index = -1;
    private MediaPlayer player;
    private boolean prepared, playWhenReady, error;
    private boolean repeat, autoNext = true;
    private boolean resumeOnFocusGain, foreground, noisyRegistered;

    private MediaSession session;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private WifiManager.WifiLock wifiLock;
    private NotificationManager notifications;

    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { pause(); }   // headphones unplugged
    };

    // ---------------------------------------------------------------- lifecycle

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        notifications = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Playback", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        notifications.createNotificationChannel(ch);

        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wm != null) {
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "quran:stream");
            wifiLock.setReferenceCounted(false);
        }
        focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs())
                .setWillPauseWhenDucked(true)          // recitation should pause, not play quietly
                .setOnAudioFocusChangeListener(this)
                .build();

        session = new MediaSession(this, "Qur'an Player");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { if (!playWhenReady) toggle(); }
            @Override public void onPause() { pause(); }
            @Override public void onSkipToNext() { next(); }
            @Override public void onSkipToPrevious() { prev(); }
            @Override public void onSeekTo(long pos) { seekTo((int) pos); }
            @Override public void onStop() { stopPlayback(); }
        });
        session.setSessionActivity(PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        session.setActive(true);

        List<Consumer<PlayerService>> run = new ArrayList<>(pending);
        pending.clear();
        for (Consumer<PlayerService> a : run) a.accept(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        if (ACTION_TOGGLE.equals(a)) toggle();
        else if (ACTION_NEXT.equals(a)) next();
        else if (ACTION_PREV.equals(a)) prev();
        else if (ACTION_STOP.equals(a)) stopPlayback();
        return START_NOT_STICKY;
    }

    @Override public void onTaskRemoved(Intent rootIntent) {
        // App swiped away: keep playing if playing, otherwise clean up.
        if (!playWhenReady) { stopPlayback(); stopSelf(); }
    }

    @Override public void onDestroy() {
        releasePlayer();
        abandonFocus();
        unregisterNoisy();
        session.release();
        notifications.cancel(NOTIF_ID);
        instance = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    // ---------------------------------------------------------------- commands (main thread)

    void setQueue(List<Track> tracks, int start, boolean autoplay) {
        String currentUrl = (index >= 0 && index < queue.size()) ? queue.get(index).url : null;
        queue.clear();
        queue.addAll(tracks);
        if (start < 0 || start >= queue.size()) return;
        if (autoplay) { playIndex(start); return; }
        boolean same = player != null && queue.get(start).url.equals(currentUrl);
        index = start;
        if (!same) { releasePlayer(); playWhenReady = false; error = false; }   // new source, wait for play
        changed();                                                              // same source: just new titles
    }

    void setOptions(boolean repeat, boolean autoNext) { this.repeat = repeat; this.autoNext = autoNext; }

    void toggle() {
        if (index < 0 || index >= queue.size()) return;
        if (player == null) { playIndex(index); return; }
        if (playWhenReady) { pause(); return; }
        playWhenReady = true;
        if (prepared) startPlayback(); else changed();
    }

    void next() { if (index + 1 < queue.size()) playIndex(index + 1); }

    void prev() {
        if (prepared && player.getCurrentPosition() > 3000) { seekTo(0); return; }
        if (index > 0) playIndex(index - 1); else seekTo(0);
    }

    void seekTo(int ms) { if (player != null && prepared) { player.seekTo(ms); changed(); } }

    void pause() {
        resumeOnFocusGain = false;
        pauseInternal();
        abandonFocus();
    }

    void stopPlayback() {
        pause();
        releasePlayer();
        if (foreground) { stopForeground(STOP_FOREGROUND_REMOVE); foreground = false; }
        notifications.cancel(NOTIF_ID);
        notifyListener();
        updateSession();
        if (listener == null) stopSelf();
    }

    // ---------------------------------------------------------------- state for the page

    int getIndex() { return index; }
    boolean isPlaying() { return playWhenReady; }
    boolean isLoading() { return playWhenReady && !prepared; }
    boolean hasError() { return error; }
    int getPosition() { return player != null && prepared ? player.getCurrentPosition() : 0; }
    int getDuration() { return player != null && prepared ? Math.max(player.getDuration(), 0) : 0; }

    // ---------------------------------------------------------------- playback internals

    private static AudioAttributes attrs() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build();
    }

    private void playIndex(int i) {
        if (i < 0 || i >= queue.size()) return;
        releasePlayer();
        index = i;
        error = false;
        prepared = false;
        playWhenReady = true;
        Track t = queue.get(i);
        player = new MediaPlayer();
        player.setAudioAttributes(attrs());
        player.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
        player.setOnPreparedListener(this);
        player.setOnCompletionListener(this);
        player.setOnErrorListener(this);
        try {
            if (t.url.startsWith("http")) player.setDataSource(t.url);
            else player.setDataSource(this, Uri.parse(t.url));      // content:// files the user picked
            player.prepareAsync();
        } catch (Exception e) {
            fail();
            return;
        }
        if (isStreaming() && wifiLock != null) wifiLock.acquire();
        changed();
    }

    private boolean isStreaming() {
        return index >= 0 && index < queue.size() && queue.get(index).url.startsWith("http");
    }

    @Override public void onPrepared(MediaPlayer mp) {
        prepared = true;
        if (playWhenReady) startPlayback(); else changed();
    }

    private void startPlayback() {
        if (audioManager.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            playWhenReady = false;
            changed();
            return;
        }
        player.start();
        playWhenReady = true;
        registerNoisy();
        if (isStreaming() && wifiLock != null) wifiLock.acquire();
        changed();
    }

    private void pauseInternal() {
        if (player != null && prepared && player.isPlaying()) player.pause();
        playWhenReady = false;
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        unregisterNoisy();
        changed();
    }

    @Override public void onCompletion(MediaPlayer mp) {
        if (repeat) { player.seekTo(0); player.start(); changed(); return; }
        if (autoNext && index + 1 < queue.size()) { playIndex(index + 1); return; }
        playWhenReady = false;
        player.seekTo(0);
        unregisterNoisy();
        abandonFocus();
        changed();
    }

    @Override public boolean onError(MediaPlayer mp, int what, int extra) {
        fail();
        return true;
    }

    private void fail() {
        error = true;
        playWhenReady = false;
        releasePlayer();
        abandonFocus();
        unregisterNoisy();
        changed();
    }

    @Override public void onAudioFocusChange(int change) {
        switch (change) {
            case AudioManager.AUDIOFOCUS_GAIN:
                if (resumeOnFocusGain && player != null && prepared) { resumeOnFocusGain = false; startPlayback(); }
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:      // e.g. phone call, navigation prompt
                if (playWhenReady) { pauseInternal(); resumeOnFocusGain = true; }
                break;
            case AudioManager.AUDIOFOCUS_LOSS:                         // another music app started
                resumeOnFocusGain = false;
                pauseInternal();
                abandonFocus();
                break;
        }
    }

    private void abandonFocus() { audioManager.abandonAudioFocusRequest(focusRequest); }

    private void registerNoisy() {
        if (noisyRegistered) return;
        IntentFilter f = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisyReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(noisyReceiver, f);
        noisyRegistered = true;
    }

    private void unregisterNoisy() {
        if (!noisyRegistered) return;
        try { unregisterReceiver(noisyReceiver); } catch (IllegalArgumentException ignored) { }
        noisyRegistered = false;
    }

    private void releasePlayer() {
        if (player != null) {
            try { player.reset(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
        prepared = false;
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
    }

    // ---------------------------------------------------------------- notification + session

    private void changed() {
        updateSession();
        updateNotification();
        notifyListener();
    }

    private void notifyListener() { if (listener != null) listener.onPlayerStateChanged(); }

    private void updateSession() {
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP;
        int st = error ? PlaybackState.STATE_ERROR
                : isLoading() ? PlaybackState.STATE_BUFFERING
                : playWhenReady ? PlaybackState.STATE_PLAYING
                : player != null ? PlaybackState.STATE_PAUSED : PlaybackState.STATE_STOPPED;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(actions)
                .setState(st, getPosition(), playWhenReady && prepared ? 1f : 0f)
                .build());
        if (index >= 0 && index < queue.size()) {
            Track t = queue.get(index);
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, t.subtitle)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, "Qur'an Player")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, getDuration())
                    .build());
        }
    }

    private PendingIntent action(String a, int code) {
        Intent i = new Intent(this, PlayerService.class).setAction(a);
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification.Action button(int icon, String title, String a, int code) {
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), title, action(a, code)).build();
    }

    private Notification buildNotification() {
        Track t = queue.get(index);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_quran)
                .setContentTitle(t.title)
                .setContentText(t.subtitle)
                .setContentIntent(open)
                .setDeleteIntent(action(ACTION_STOP, 4))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(playWhenReady)
                .setShowWhen(false)
                .setColor(0xFF0F6B4F)
                .addAction(button(R.drawable.ic_prev, "Previous", ACTION_PREV, 1))
                .addAction(playWhenReady
                        ? button(R.drawable.ic_pause, "Pause", ACTION_TOGGLE, 2)
                        : button(R.drawable.ic_play, "Play", ACTION_TOGGLE, 2))
                .addAction(button(R.drawable.ic_next, "Next", ACTION_NEXT, 3))
                .addAction(button(R.drawable.ic_close, "Close", ACTION_STOP, 5))
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2))
                .build();
    }

    private void updateNotification() {
        if (index < 0 || index >= queue.size() || (player == null && !error)) return;
        Notification n = buildNotification();
        if (playWhenReady) {
            try {
                if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
                else startForeground(NOTIF_ID, n);
                foreground = true;
            } catch (Exception e) {            // not allowed to start from background on this device
                notifications.notify(NOTIF_ID, n);
            }
        } else {
            if (foreground) { stopForeground(STOP_FOREGROUND_DETACH); foreground = false; }
            notifications.notify(NOTIF_ID, n);  // paused: keep controls, but swipe-to-dismiss allowed
        }
    }
}
