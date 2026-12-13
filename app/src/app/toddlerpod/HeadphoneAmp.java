package app.toddlerpod;

import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.BufferedReader;

/**
 * The Y2's headphone jack runs through a Cirrus CS43131 DAC with its own amp gain
 * (0 low, 1 standard, 2 high, 3 maximum). The stock Innioasis app sets it, and
 * restores its own choice at boot; the factory level is quiet enough that even
 * full Android volume is hard to hear. We pin it at maximum and let the parent
 * "Max volume" cap do the limiting. No-op on devices without the driver.
 */
final class HeadphoneAmp {
    private static final String TAG = "ToddlerPodAmp";
    private static final File GAIN = new File("/sys/module/cs43131/parameters/hp_gain");
    static final int MAX_GAIN = 3;

    private HeadphoneAmp() {}

    static void ensureMax() {
        if (!GAIN.exists()) return;
        try {
            BufferedReader r = new BufferedReader(new FileReader(GAIN));
            String cur;
            try { cur = r.readLine(); } finally { r.close(); }
            if (cur != null && cur.trim().equals(String.valueOf(MAX_GAIN))) return;
            FileOutputStream out = new FileOutputStream(GAIN);
            try { out.write(String.valueOf(MAX_GAIN).getBytes("US-ASCII")); } finally { out.close(); }
            Log.i(TAG, "hp_gain " + (cur == null ? "?" : cur.trim()) + " -> " + MAX_GAIN);
        } catch (Exception e) {
            Log.w(TAG, "can't set hp_gain: " + e.getClass().getSimpleName());
        }
    }
}
