package app.toddlerpod;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaMetadataRetriever;
import android.util.LruCache;

/** Loads square cover bitmaps at screen size, with a fallback for items that have no art. */
final class Covers {

    private static final int[] FALLBACK = {0xFFE76F51, 0xFF2A9D8F, 0xFFE9C46A, 0xFF8E7DBE, 0xFF5FA8D3, 0xFFF4A261};

    private final int size;
    private final LruCache<String, Bitmap> cache;
    private final LruCache<String, Integer> tints = new LruCache<>(64);

    Covers(int sizePx) {
        size = sizePx;
        cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
            @Override protected int sizeOf(String k, Bitmap b) { return b.getRowBytes() * b.getHeight(); }
        };
    }

    Bitmap get(Library.Item item, int index) {
        Bitmap b = cache.get(item.id);
        if (b == null) {
            b = load(item);
            if (b == null) b = fallback(index);
            cache.put(item.id, b);
        }
        return b;
    }

    /** A soft background color taken from the cover, so each item has its own mood. */
    int tint(Library.Item item, int index) {
        Integer c = tints.get(item.id);
        if (c == null) {
            int px = dominant(get(item, index));
            float[] hsv = new float[3];
            Color.colorToHSV(px, hsv);
            hsv[1] = Math.min(hsv[1] * 0.9f, 0.6f);
            hsv[2] = 0.62f;
            c = Color.HSVToColor(hsv);
            tints.put(item.id, c);
        }
        return c;
    }

    /**
     * The most common color, favoring colorful ones. An average turns an orange-on-blue
     * cover into mud; the most common bucket keeps the cover's own feel.
     */
    private static int dominant(Bitmap b) {
        Bitmap small = Bitmap.createScaledBitmap(b, 16, 16, true);
        // Bucket = 3 bits per channel. Per bucket: [weight, pixel count, r sum, g sum, b sum].
        java.util.HashMap<Integer, float[]> buckets = new java.util.HashMap<>();
        float[] hsv = new float[3];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int px = small.getPixel(x, y);
                int r = (px >> 16) & 255, g = (px >> 8) & 255, bl = px & 255;
                int key = (r >> 5) << 6 | (g >> 5) << 3 | (bl >> 5);
                Color.colorToHSV(px, hsv);
                float[] acc = buckets.get(key);
                if (acc == null) buckets.put(key, acc = new float[5]);
                acc[0] += 0.25f + hsv[1];
                acc[1] += 1;
                acc[2] += r;
                acc[3] += g;
                acc[4] += bl;
            }
        }
        float[] best = null;
        for (float[] acc : buckets.values()) if (best == null || acc[0] > best[0]) best = acc;
        if (best == null) return 0xFF808080;
        return Color.rgb((int) (best[2] / best[1]), (int) (best[3] / best[1]), (int) (best[4] / best[1]));
    }

    private Bitmap load(Library.Item item) {
        try {
            if (item.cover != null) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(item.cover.getAbsolutePath(), o);
                o.inSampleSize = sample(o.outWidth, o.outHeight);
                o.inJustDecodeBounds = false;
                Bitmap raw = BitmapFactory.decodeFile(item.cover.getAbsolutePath(), o);
                if (raw != null) return square(raw);
            }
            // No cover file: try the art embedded in the first track.
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(item.tracks.get(0).getAbsolutePath());
                byte[] art = r.getEmbeddedPicture();
                if (art != null) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(art, 0, art.length, o);
                    o.inSampleSize = sample(o.outWidth, o.outHeight);
                    o.inJustDecodeBounds = false;
                    Bitmap raw = BitmapFactory.decodeByteArray(art, 0, art.length, o);
                    if (raw != null) return square(raw);
                }
            } finally {
                try { r.release(); } catch (Exception ignored) {} // throws IOException on newer SDKs
            }
        } catch (RuntimeException ignored) {
            // A broken image just gets the fallback tile.
        }
        return null;
    }

    private int sample(int w, int h) {
        int s = 1;
        while (Math.min(w, h) / (s * 2) >= size) s *= 2;
        return s;
    }

    /** Center-crops to a square at the target size. */
    private Bitmap square(Bitmap raw) {
        int side = Math.min(raw.getWidth(), raw.getHeight());
        int x = (raw.getWidth() - side) / 2, y = (raw.getHeight() - side) / 2;
        Bitmap cropped = Bitmap.createBitmap(raw, x, y, side, side);
        return Bitmap.createScaledBitmap(cropped, size, size, true);
    }

    private Bitmap fallback(int index) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(FALLBACK[Math.abs(index) % FALLBACK.length]);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x55FFFFFF);
        c.drawCircle(size / 2f, size / 2f, size * 0.3f, p);
        return b;
    }
}
