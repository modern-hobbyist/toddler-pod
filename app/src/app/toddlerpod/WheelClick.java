package app.toddlerpod;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;

/**
 * A soft tick on each wheel step, like the original iPod's click wheel: it tells her the wheel did
 * something. Made in code (a 6 ms decaying 2.2 kHz blip), so there's no sound file, and played quietly
 * on the music stream so it follows the volume and its cap.
 */
final class WheelClick {
    private static final int RATE = 22050;
    private static final float LEVEL = 0.22f; // relative to the current music volume
    /**
     * A static track that has played its clip still counts as playing on the Y2, which keeps the
     * audio mixer (and the CPU) awake until the battery dies. Stop it once the click is over.
     */
    private static final long STOP_AFTER_MS = 80;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable stop = new Runnable() {
        @Override public void run() {
            AudioTrack t = track;
            if (t == null) return;
            try { if (t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) t.stop(); }
            catch (IllegalStateException ignored) {}
        }
    };
    private AudioTrack track;

    WheelClick() {
        int n = RATE * 6 / 1000;
        short[] pcm = new short[n];
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            double env = Math.exp(-t * 900);           // fast decay: a tick, not a beep
            pcm[i] = (short) (Math.sin(2 * Math.PI * 2200 * t) * env * 12000);
        }
        try {
            track = new AudioTrack(AudioManager.STREAM_MUSIC, RATE, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, n * 2, AudioTrack.MODE_STATIC);
            track.write(pcm, 0, n);
            setLevel(track, LEVEL);
        } catch (RuntimeException e) {
            track = null; // no click is fine
        }
    }

    @SuppressWarnings("deprecation")
    private static void setLevel(AudioTrack t, float v) { t.setStereoVolume(v, v); }

    void tick() {
        AudioTrack t = track;
        if (t == null || t.getState() != AudioTrack.STATE_INITIALIZED) return;
        try {
            if (t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) t.stop();
            t.reloadStaticData();
            t.play();
        } catch (IllegalStateException ignored) {}
        handler.removeCallbacks(stop);
        handler.postDelayed(stop, STOP_AFTER_MS);
    }

    void release() {
        handler.removeCallbacks(stop);
        if (track != null) { track.release(); track = null; }
    }
}
