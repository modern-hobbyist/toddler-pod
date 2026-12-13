package app.toddlerpod;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

/**
 * Plays one item at a time and keeps playing with the screen off.
 * Remembers where every item was left, so audiobooks (and albums) resume.
 */
public final class PlayerService extends Service {

    /** Loudest she can go, as a fraction of the device maximum. Set in parent mode (Prefs.volumeCap). */
    private float volumeCap = Prefs.DEFAULT_VOLUME_CAP;

    private static final String TAG = "ToddlerPod";
    private static final String CHANNEL = "playback";
    private static final int NOTIFICATION_ID = 1;
    private static final long TICK_MS = 500;
    private static final long SAVE_EVERY_MS = 5000;

    interface Listener { void onPlayerChanged(); }

    final class LocalBinder extends Binder {
        PlayerService service() { return PlayerService.this; }
    }

    private final IBinder binder = new LocalBinder();
    private final Handler handler = new Handler();
    private MediaPlayer player;
    private AudioManager audio;
    private SharedPreferences prefs;
    private Listener listener;
    private Library.Item item;
    private int track;
    private boolean playing;
    private long lastSave;
    private boolean pausedForTransientLoss;
    private String trackTitle = "";
    private long sleepAt; // uptime when the sleep timer pauses playback; 0 = off

    @Override public void onCreate() {
        super.onCreate();
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        prefs = getSharedPreferences("positions", MODE_PRIVATE);
        volumeCap = new Prefs(this).volumeCap();
        registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        HeadphoneAmp.ensureMax();
        enforceVolumeCap();
    }

    @Override public IBinder onBind(Intent intent) { return binder; }

    @Override public void onDestroy() {
        savePosition();
        unregisterReceiver(noisy);
        handler.removeCallbacksAndMessages(null);
        sleepAt = 0;
        releasePlayer();
        super.onDestroy();
    }

    void setListener(Listener l) { listener = l; }

    Library.Item item() { return item; }
    boolean isPlaying() { return playing; }

    /**
     * A one-file audiobook with chapter markers (Gruffalo, Pooh, Beatrix Potter) shows its chapters
     * the way an album shows songs: dots, the wheel picks one, next/previous step through them.
     * Null for everything else. Resume still saves the file position, so it lands mid-chapter.
     */
    private java.util.List<Chapters.Chapter> chapters;

    /** Song number, or chapter number in a chaptered book. */
    int trackIndex() { return chapters != null ? chapterAt(safePosition()) : track; }
    String trackTitle() { return chapters != null ? chapters.get(chapterAt(safePosition())).title : trackTitle; }
    int trackCount() {
        if (item == null) return 0;
        return chapters != null ? chapters.size() : item.tracks.size();
    }

    private int chapterAt(long ms) {
        int i = 0;
        while (i + 1 < chapters.size() && chapters.get(i + 1).startMs <= ms) i++;
        return i;
    }

    // Titles for songs the wheel highlights before they play. Reading tags takes a moment, so keep them.
    private final java.util.Map<String, String> titleCache = new java.util.HashMap<>();

    /** Title of song (or chapter) i in the current item, without playing it. */
    String titleOf(int i) {
        if (chapters != null) return i >= 0 && i < chapters.size() ? chapters.get(i).title : "";
        if (item == null || i < 0 || i >= item.tracks.size()) return "";
        java.io.File f = item.tracks.get(i);
        String t = titleCache.get(f.getPath());
        if (t == null) { t = readTitle(f); titleCache.put(f.getPath(), t); }
        return t;
    }

    /** Starts a given song, story or chapter (picked with the wheel). Resume still remembers wherever she ends up. */
    void jumpTo(int index) {
        if (item == null) return;
        if (chapters != null) { seekChapter(index); return; }
        if (index == track && player != null) { if (!playing) resume(); return; }
        startTrack(index, 0, true);
    }

    private void seekChapter(int index) {
        int i = Math.max(0, Math.min(chapters.size() - 1, index));
        int ms = (int) chapters.get(i).startMs;
        if (player == null) { startTrack(0, ms, true); return; } // finished: open the file there
        player.seekTo(ms);
        if (!playing) resume(); else notifyChanged();
    }

    /** 0..1 through the whole item, for the progress bar. */
    float progress() {
        if (item == null || player == null) return 0f;
        int dur = safeDuration();
        float inTrack = dur > 0 ? (float) safePosition() / dur : 0f;
        return (track + inTrack) / item.tracks.size();
    }

    /** Opens an item where she left it and starts playing. Same item again just resumes. */
    void play(Library.Item next) {
        if (item != null && next.id.equals(item.id) && player != null) {
            resume();
            return;
        }
        savePosition();
        item = next;
        int[] saved = resumePoint(next);
        startTrack(saved[0], saved[1], true);
    }

    void togglePause() {
        if (player == null) {
            // Finished (or a file failed): center starts it again instead of doing nothing.
            if (item != null) {
                int[] saved = resumePoint(item);
                startTrack(saved[0], saved[1], true);
            }
            return;
        }
        if (playing) pause(); else resume();
    }

    /** Next song or chapter; on the last one, back to the first. */
    void next() {
        if (item == null) return;
        if (chapters != null) {
            int c = trackIndex();
            seekChapter(c + 1 < chapters.size() ? c + 1 : 0);
            return;
        }
        startTrack(track + 1 < item.tracks.size() ? track + 1 : 0, 0, true);
    }

    void previous() {
        if (item == null) return;
        // Like an iPod: restart the song (or chapter) unless we're right at its start.
        if (chapters != null) {
            int c = trackIndex();
            boolean intoIt = safePosition() - chapters.get(c).startMs > 3000;
            seekChapter(intoIt || c == 0 ? c : c - 1);
            return;
        }
        if (safePosition() > 3000 || track == 0) startTrack(track, 0, true);
        else startTrack(track - 1, 0, true);
    }

    /**
     * Where an item opens. Audiobooks: the exact spot. Music: the same song, from its start,
     * since landing halfway into a song is jarring and the song itself is what she wanted.
     */
    private int[] resumePoint(Library.Item it) {
        int[] saved = loadPosition(it);
        if (!it.audiobook) saved[1] = 0;
        return saved;
    }

    /** One wheel click of volume, never above the cap. Returns the new level 0..1 of the cap. */
    float stepVolume(int direction) {
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int cap = capLevel(max);
        int cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int target = Math.max(0, Math.min(cap, cur + direction));
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
        return cap == 0 ? 0f : (float) target / cap;
    }

    float volumeOfCap() {
        int cap = capLevel(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        return cap == 0 ? 0f : Math.min(1f, (float) audio.getStreamVolume(AudioManager.STREAM_MUSIC) / cap);
    }

    void enforceVolumeCap() {
        int cap = capLevel(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) > cap) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, cap, 0);
        }
    }

    private int capLevel(int max) { return Math.max(1, Math.round(max * volumeCap)); }

    /** New cap from parent mode: takes effect at once, turning it down if it's above. */
    void setVolumeCap(float f) {
        volumeCap = f;
        enforceVolumeCap();
    }

    /** Pauses playback after ms (0 turns it off). Not saved: a sleep timer is for tonight only. */
    void setSleepTimer(long ms) {
        handler.removeCallbacks(sleep);
        sleepAt = ms > 0 ? android.os.SystemClock.uptimeMillis() + ms : 0;
        if (ms > 0) handler.postDelayed(sleep, ms);
    }

    long sleepRemainingMs() {
        return sleepAt == 0 ? 0 : Math.max(0, sleepAt - android.os.SystemClock.uptimeMillis());
    }

    private final Runnable sleep = new Runnable() {
        @Override public void run() {
            sleepAt = 0;
            Log.i(TAG, "sleep timer: pausing");
            pause();
        }
    };

    private void startTrack(int index, int positionMs, boolean autoplay) {
        releasePlayer();
        chapters = null; // set again below once the file opens
        track = Math.max(0, Math.min(index, item.tracks.size() - 1));
        MediaPlayer mp = new MediaPlayer();
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
        mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override public void onCompletion(MediaPlayer m) { onTrackFinished(); }
        });
        mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override public boolean onError(MediaPlayer m, int what, int extra) {
                Log.w(TAG, "player error what=" + what + " extra=" + extra);
                onTrackFinished(); // skip a bad file rather than get stuck
                return true;
            }
        });
        try {
            mp.setDataSource(item.tracks.get(track).getAbsolutePath());
            mp.prepare();
            if (positionMs > 0 && positionMs < mp.getDuration()) mp.seekTo(positionMs);
        } catch (Exception e) {
            Log.w(TAG, "could not open track index=" + track + " (" + e.getClass().getSimpleName() + ")");
            mp.release();
            player = null;
            if (track + 1 < item.tracks.size()) { // skip the bad file
                startTrack(track + 1, 0, autoplay);
                return;
            }
            playing = false;
            stopForegroundCompat();
            notifyChanged();
            return;
        }
        player = mp;
        trackTitle = readTitle(item.tracks.get(track));
        java.util.List<Chapters.Chapter> ch = item.tracks.size() == 1 ? Chapters.of(item.tracks.get(0)) : null;
        chapters = ch != null && ch.size() >= 2 ? ch : null;
        if (autoplay) resume(); else notifyChanged();
    }

    /** The song's own title tag when it has one (file names are often "0001_Book.mp3"), else a cleaned file name. */
    private static String readTitle(java.io.File f) {
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try {
            r.setDataSource(f.getAbsolutePath());
            String t = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE);
            if (t != null && !t.trim().isEmpty()) return Library.cleanTitle(t.trim());
        } catch (RuntimeException ignored) {
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
        return Library.cleanTrackName(f);
    }

    private void onTrackFinished() {
        if (item != null && track + 1 < item.tracks.size()) {
            startTrack(track + 1, 0, true);
            return;
        }
        // End of the album or book: stop, and start from the top next time.
        playing = false;
        if (item != null) prefs.edit().remove(key(item)).apply();
        releasePlayer();
        stopForegroundCompat();
        notifyChanged();
    }

    private void resume() {
        if (player == null) return;
        int focus = audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        if (focus != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
        HeadphoneAmp.ensureMax(); // the stock app may have reset it since
        enforceVolumeCap();
        player.start();
        playing = true;
        startForegroundCompat();
        handler.removeCallbacks(tick);
        handler.post(tick);
        notifyChanged();
    }

    private void pause() {
        if (player != null && playing) player.pause();
        playing = false;
        savePosition();
        stopForegroundCompat();
        notifyChanged();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!playing) return;
            enforceVolumeCap(); // catches the side volume buttons too
            long now = System.currentTimeMillis();
            if (now - lastSave > SAVE_EVERY_MS) savePosition();
            notifyChanged();
            handler.postDelayed(this, TICK_MS);
        }
    };

    private final AudioManager.OnAudioFocusChangeListener focusListener = new AudioManager.OnAudioFocusChangeListener() {
        @Override public void onAudioFocusChange(int change) {
            if (change == AudioManager.AUDIOFOCUS_GAIN) {
                if (pausedForTransientLoss) { pausedForTransientLoss = false; resume(); }
            } else if (change == AudioManager.AUDIOFOCUS_LOSS) {
                pausedForTransientLoss = false;
                pause();
            } else if (playing) { // transient loss (e.g. a system sound): pause, then come back
                pausedForTransientLoss = true;
                pause();
            }
        }
    };

    /** Headphones pulled out: pause instead of blasting the speaker. */
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (playing) pause(); }
    };

    private void savePosition() {
        lastSave = System.currentTimeMillis();
        if (item == null || player == null) return;
        prefs.edit().putString(key(item), track + ":" + safePosition()).apply();
    }

    private int[] loadPosition(Library.Item it) {
        String v = prefs.getString(key(it), null);
        if (v == null) return new int[]{0, 0};
        try {
            String[] parts = v.split(":");
            return new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
        } catch (RuntimeException e) {
            return new int[]{0, 0};
        }
    }

    private static String key(Library.Item it) { return "pos/" + it.id; }

    private int safePosition() {
        try { return player == null ? 0 : player.getCurrentPosition(); } catch (IllegalStateException e) { return 0; }
    }

    private int safeDuration() {
        try { return player == null ? 0 : player.getDuration(); } catch (IllegalStateException e) { return 0; }
    }

    private void releasePlayer() {
        handler.removeCallbacks(tick);
        if (player != null) {
            try { player.release(); } catch (RuntimeException ignored) {}
            player = null;
        }
    }

    private void notifyChanged() { if (listener != null) listener.onPlayerChanged(); }

    @SuppressWarnings("deprecation")
    private void startForegroundCompat() {
        Intent open = new Intent(this, HomeActivity.class);
        int flags = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, flags);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Playback", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        Notification n = b.setSmallIcon(R.drawable.icon)
                .setContentTitle("Toddler Pod")
                .setContentIntent(pi)
                .setOngoing(true)
                .getNotification();
        startService(new Intent(this, PlayerService.class)); // keep alive while unbound
        startForeground(NOTIFICATION_ID, n);
    }

    private void stopForegroundCompat() { stopForeground(true); }
}
