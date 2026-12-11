package app.toddlerpod;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Collections;
import java.util.List;

/**
 * The whole UI in one view. Two modes that blend into each other:
 *  - Home: a ring of big covers. The wheel slides it (it wraps around, so there's no dead end), the center button plays.
 *  - Playing: the chosen cover grows, the others fade, a progress bar appears.
 * No words anywhere a 3-year-old would need to read.
 */
final class PodView extends View {

    private final float dp;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private Covers covers;
    private List<Library.Item> items = Collections.emptyList();

    // Animated state: each "shown" value eases toward its target every frame.
    // target counts wheel steps without wrapping, so the slide from the last cover to the first
    // animates one step forward; selected is that wrapped into the item list.
    private int selected;
    private int target;
    private float shownPos;
    private boolean playingMode;
    private float shownMode;          // 0 = home, 1 = playing
    private float bounce;             // nudge when there's only one cover and nowhere to go
    private int bgColor = 0xFF20232A;
    private int shownBg = 0xFF20232A;

    // Fed from the player service.
    private String playingId;
    private boolean isPlaying;
    private float progress;
    private int trackIndex, trackCount;
    private String trackTitle = "";
    private String playingAlbum = "";

    // Now-playing line for grown-ups. In place above the cover while you're looking at what plays;
    // when you browse another album or highlight another song it slides up into a bar at the top,
    // and what you're looking at takes its place.
    private float shownBar;            // 0 = in place, 1 = up in the bar
    private String pendingTitle = "";  // kept after the highlight clears, so it can fade out

    // Parent mode: titles get bright and an iPod-style list sits on top. She never sees this.
    private boolean parentMode;
    private String parentTitle = "";
    private List<ParentMenu.Row> parentRows = Collections.emptyList();
    private int parentSel;
    private float parentScroll;       // first visible row, eased
    private String parentInfo = "";

    // Grown-up holding both volume buttons: a ring fills, parent mode opens when it closes.
    private long holdStart, holdMs;

    // Background: follow the cover (default), a fixed color, or a picture.
    private Integer fixedBg;
    private Bitmap bgImage;
    private int pendingTrack = -1;      // song the wheel is pointing at, before it starts
    private float shownTrack;           // eases toward the highlighted song, so the dot row slides
    private float volume;
    private long volumeShownAt = -10_000;
    private long lastFrame;

    /** Touch turned into the same actions as the wheel. The Y1/Y2 have no touchscreen; this is for the emulator. */
    interface Input { void onAction(KeyMap.Action a); }

    private Input input;
    private float downX, downY, lastStepX;
    private boolean dragged;

    void setInput(Input i) { input = i; }

    @Override public boolean onTouchEvent(android.view.MotionEvent e) {
        if (input == null) return false;
        float step = 60 * dp;
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                downX = lastStepX = e.getX();
                downY = e.getY();
                dragged = false;
                return true;
            case android.view.MotionEvent.ACTION_MOVE:
                // Dragging left shows the next cover, like flicking through records.
                while (e.getX() - lastStepX <= -step) { input.onAction(KeyMap.Action.WHEEL_FORWARD); lastStepX -= step; dragged = true; }
                while (e.getX() - lastStepX >= step) { input.onAction(KeyMap.Action.WHEEL_BACK); lastStepX += step; dragged = true; }
                return true;
            case android.view.MotionEvent.ACTION_UP: {
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (!dragged && dy > 50 * dp && Math.abs(dy) > Math.abs(dx)) input.onAction(KeyMap.Action.BACK);
                else if (!dragged && Math.abs(dx) < 12 * dp && Math.abs(dy) < 12 * dp) {
                    // On the playing screen the edges act like the wheel's next/previous buttons.
                    if (playingMode && e.getX() < getWidth() * 0.22f) input.onAction(KeyMap.Action.PREVIOUS);
                    else if (playingMode && e.getX() > getWidth() * 0.78f) input.onAction(KeyMap.Action.NEXT);
                    else input.onAction(KeyMap.Action.SELECT);
                }
                return true;
            }
            default:
                return true;
        }
    }

    PodView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        text.setColor(0xCCFFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(15 * dp);
        small.setColor(0xFFFFFFFF);
        small.setTextAlign(Paint.Align.CENTER);
        small.setTextSize(11 * dp);
        setFocusable(true);
        setKeepScreenOn(false);
    }

    // ---- inputs ----------------------------------------------------------

    void setItems(List<Library.Item> list, String keepId) {
        items = list;
        int idx = 0;
        if (keepId != null) {
            for (int i = 0; i < list.size(); i++) if (list.get(i).id.equals(keepId)) idx = i;
        }
        selected = Math.min(idx, Math.max(0, list.size() - 1));
        target = selected;
        shownPos = target;
        updateBg();
        invalidate();
    }

    Library.Item selectedItem() { return items.isEmpty() ? null : items.get(selected); }

    void move(int dir) {
        if (items.isEmpty()) return;
        if (items.size() == 1) {
            bounce = dir * 0.18f; // nothing else to show: wiggle
        } else {
            target += dir;
            selected = wrap(target);
            updateBg();
        }
        invalidate();
    }

    private int wrap(int i) { int n = items.size(); return n == 0 ? 0 : ((i % n) + n) % n; }

    void showPlaying(boolean on) { playingMode = on; invalidate(); }
    boolean inPlayingMode() { return playingMode; }

    void setParent(boolean on, String title, List<ParentMenu.Row> rows, int sel, String info) {
        if (on && (!parentMode || !title.equals(parentTitle))) parentScroll = -1; // new list: no scroll animation
        parentMode = on;
        parentTitle = title;
        parentRows = rows;
        parentSel = sel;
        parentInfo = info;
        invalidate();
    }

    /** start = uptime the hold began (0 = not holding); ms = how long until parent mode opens. */
    void setHold(long start, long ms) { holdStart = start; holdMs = ms; invalidate(); }

    /** null color and image = follow the cover. */
    void setBackground(Integer color, Bitmap image) {
        fixedBg = color;
        bgImage = image;
        updateBg();
        invalidate();
    }

    void setPlayer(String id, String album, boolean playing, float prog, int track, int count, String title) {
        trackTitle = title == null ? "" : title;
        playingAlbum = album == null ? "" : album;
        if (count != trackCount || !String.valueOf(id).equals(String.valueOf(playingId))) shownTrack = track;
        playingId = id;
        isPlaying = playing;
        progress = prog;
        trackIndex = track;
        trackCount = count;
        invalidate();
    }

    /** The song the wheel is on, or -1 once it has started. */
    void setPendingTrack(int t, String title) {
        pendingTrack = t;
        if (title != null) pendingTitle = title;
        invalidate();
    }

    private boolean picking() { return pendingTrack >= 0 && pendingTrack != trackIndex; }

    /** The now-playing line goes up to the bar whenever the screen is showing something else. */
    private float barTarget() {
        if (playingId == null || trackTitle.isEmpty()) return 0f;
        return !playingMode || picking() ? 1f : 0f;
    }

    void flashVolume(float level) {
        volume = level;
        volumeShownAt = SystemClock.uptimeMillis();
        invalidate();
    }

    void selectById(String id) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(id)) {
                int n = items.size(), d = ((i - selected) % n + n) % n;
                if (d > n / 2) d -= n; // the short way round
                target += d;
                selected = i;
                updateBg();
            }
        }
        invalidate();
    }

    private void updateBg() {
        if (fixedBg != null) bgColor = fixedBg;
        else if (bgImage != null) bgColor = 0xFF000000;
        else if (covers != null && !items.isEmpty()) bgColor = covers.tint(items.get(selected), selected);
    }

    // ---- drawing ---------------------------------------------------------

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        covers = new Covers((int) (h * 0.70f));
        updateBg();
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        boolean animating = step(dt);

        int w = getWidth(), h = getHeight();
        drawBackground(c, w, h);

        if (items.isEmpty()) {
            // Empty card, or every item hidden: parent mode and the hold ring still have to show.
            drawEmpty(c, w, h);
            boolean moving = false;
            if (parentMode) moving = drawParentMenu(c, w, h);
            if (holdStart > 0) { drawHold(c, w, h, now); moving = true; }
            if (moving) postInvalidateOnAnimation(); else lastFrame = 0;
            return;
        }

        float homeSize = h * 0.58f, playSize = h * 0.58f;
        float centerSize = lerp(homeSize, playSize, shownMode);
        float cy = lerp(h * 0.46f, h * 0.50f, shownMode); // room above for the quiet album/song titles
        float spacing = w * 0.34f;
        float pos = shownPos + bounce;

        // Slots around the current position, each showing item (slot mod n). With only a few
        // items the same cover could land in two slots; the nearer slot keeps it.
        final float p = pos;
        java.util.List<Integer> slots = new java.util.ArrayList<>();
        for (int k = (int) Math.floor(pos) - 2; k <= (int) Math.ceil(pos) + 2; k++) slots.add(k);
        java.util.Collections.sort(slots, new java.util.Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                return Float.compare(Math.abs(a - p), Math.abs(b - p)); // nearest first
            }
        });
        java.util.Set<Integer> used = new java.util.HashSet<>();
        java.util.List<Integer> keep = new java.util.ArrayList<>();
        for (int k : slots) {
            int idx = items.size() == 1 ? (k == 0 ? 0 : -1) : wrap(k);
            if (idx >= 0 && used.add(idx)) keep.add(k);
        }
        // Draw far to near, so the center cover lands on top.
        for (int n = keep.size() - 1; n >= 0; n--) {
            int k = keep.get(n), i = items.size() == 1 ? 0 : wrap(k);
            float off = k - pos;
            float dist = Math.abs(off);
            float scale = 1f - Math.min(dist, 2f) * 0.22f;
            float alpha = (1f - Math.min(dist, 2f) * 0.33f) * (i == selected ? 1f : 1f - shownMode);
            if (alpha <= 0.01f) continue;
            drawCover(c, items.get(i), i, w / 2f + off * spacing, cy, centerSize * scale, alpha);
        }

        Library.Item center = items.get(selected);
        boolean centerIsCurrent = center.id.equals(playingId);
        float cx = w / 2f + ((items.size() == 1 ? 0 : target) - pos) * spacing;

        // Little badges on the center cover: a book for audiobooks, dancing bars when it's the one playing.
        float cornerX = cx + centerSize / 2f, cornerY = cy - centerSize / 2f;
        if (center.audiobook) drawBookBadge(c, cx - centerSize / 2f + 16 * dp, cornerY + 16 * dp, 1f - shownMode);
        if (centerIsCurrent && isPlaying && shownMode < 0.99f) drawBars(c, cornerX - 18 * dp, cornerY + 18 * dp, 1f - shownMode, now);

        // Playing mode extras. The progress bar steps aside while the volume pill is up.
        float volAge = (now - volumeShownAt) / 1000f;
        if (shownMode > 0.01f && centerIsCurrent) {
            if (!isPlaying) drawPlayGlyph(c, cx, cy, centerSize * 0.30f, shownMode);
            if (volAge >= 1.4f) drawProgress(c, w, cy + centerSize / 2f + 16 * dp, shownMode);
            if (volAge >= 1.4f) drawSongs(c, w, h - 16 * dp, shownMode);
        }

        // Home mode: dots showing where she is in the row.
        if (shownMode < 0.99f) drawDots(c, w, h - 18 * dp, 1f - shownMode);

        // Quiet titles for grown-ups: item name under the cover at home, album and song above it when playing.
        int quiet = parentMode ? 235 : 105;
        if (shownMode < 0.99f) {
            drawLine(c, center.title, w / 2f, cy + centerSize / 2f + 22 * dp, w * 0.8f, quiet * (1f - shownMode));
        }
        float line2Y = cy - centerSize / 2f - 7 * dp;
        if (shownMode > 0.01f && centerIsCurrent) {
            // The counter follows the highlight, so "6/18" names the song you're about to pick.
            int shownIdx = picking() ? pendingTrack : trackIndex;
            String head = center.title + (trackCount > 1 ? "  \u00B7  " + (shownIdx + 1) + "/" + trackCount : "");
            drawLine(c, head, w / 2f, cy - centerSize / 2f - 20 * dp, w * 0.9f, quiet * shownMode * 0.8f);
            // The highlighted song fades in where the playing one was.
            drawLine(c, pendingTitle, w / 2f, line2Y, w * 0.9f, quiet * shownMode * shownBar);
        }
        drawNowPlaying(c, w, line2Y, quiet, centerIsCurrent);

        if (parentMode) { if (drawParentMenu(c, w, h)) animating = true; }
        if (holdStart > 0) { drawHold(c, w, h, now); animating = true; }

        if (volAge < 1.4f) {
            drawVolume(c, w, h, volAge < 1.1f ? 1f : (1.4f - volAge) / 0.3f);
            animating = true;
        }
        if (isPlaying && centerIsCurrent) animating = true; // bars and progress keep moving

        if (animating) postInvalidateOnAnimation(); else lastFrame = 0;
    }

    /** Eases the animated values; returns true while anything is still moving. */
    private boolean step(float dt) {
        float k = 1f - (float) Math.pow(0.0001, dt); // ~same feel at any frame rate
        float posTarget = items.size() == 1 ? 0 : target;
        shownPos += (posTarget - shownPos) * k;
        shownMode += ((playingMode ? 1f : 0f) - shownMode) * k;
        float barGoal = barTarget();
        shownBar += (barGoal - shownBar) * k;
        if (Math.abs(barGoal - shownBar) < 0.002f) shownBar = barGoal;
        bounce += (0f - bounce) * k;
        float trackTarget = pendingTrack >= 0 ? pendingTrack : trackIndex;
        shownTrack += (trackTarget - shownTrack) * k;
        if (Math.abs(trackTarget - shownTrack) < 0.002f) shownTrack = trackTarget;
        shownBg = mix(shownBg, bgColor, k);
        boolean moving = Math.abs(posTarget - shownPos) > 0.002f
                || Math.abs((playingMode ? 1f : 0f) - shownMode) > 0.002f
                || Math.abs(bounce) > 0.002f
                || shownTrack != (pendingTrack >= 0 ? pendingTrack : trackIndex)
                || shownBg != bgColor
                || shownBar != barGoal;
        if (!moving) { shownPos = posTarget; shownMode = playingMode ? 1f : 0f; bounce = 0f; }
        return moving;
    }

    private void drawBackground(Canvas c, int w, int h) {
        if (bgImage != null) {
            // Center-crop the picture, then darken the bottom so dots and titles stay readable.
            float s = Math.max((float) w / bgImage.getWidth(), (float) h / bgImage.getHeight());
            matrix.setScale(s, s);
            matrix.postTranslate((w - bgImage.getWidth() * s) / 2f, (h - bgImage.getHeight() * s) / 2f);
            paint.setShader(null);
            paint.setAlpha(255);
            c.drawBitmap(bgImage, matrix, paint);
            paint.setShader(new LinearGradient(0, 0, 0, h, 0x22000000, 0x99000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            return;
        }
        paint.setShader(new LinearGradient(0, 0, 0, h, lighten(shownBg, 1.2f), darken(shownBg, 0.55f), Shader.TileMode.CLAMP));
        paint.setAlpha(255);
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private void drawCover(Canvas c, Library.Item item, int index, float cx, float cy, float size, float alpha) {
        Bitmap b = covers.get(item, index);
        float r = 12 * dp * (size / (getHeight() * 0.6f));
        rect.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);

        // Shadow
        paint.setShader(null);
        paint.setColor(0xFF000000);
        paint.setAlpha((int) (90 * alpha));
        c.drawRoundRect(new RectF(rect.left + 3 * dp, rect.top + 6 * dp, rect.right + 3 * dp, rect.bottom + 6 * dp), r, r, paint);

        // Cover, scaled into a rounded rect
        BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        matrix.setScale(size / b.getWidth(), size / b.getHeight());
        matrix.postTranslate(rect.left, rect.top);
        s.setLocalMatrix(matrix);
        paint.setShader(s);
        paint.setAlpha((int) (255 * alpha));
        c.drawRoundRect(rect, r, r, paint);
        paint.setShader(null);
    }

    /**
     * The playing song: above the cover when that's what you're looking at, sliding up into a
     * thin bar at the top (with the album name added) when you're looking at something else.
     */
    private void drawNowPlaying(Canvas c, int w, float line2Y, int quiet, boolean centerIsCurrent) {
        if (playingId == null || trackTitle.isEmpty()) return;
        // Visible in place only on its own playing screen; elsewhere it only exists as the bar.
        float inPlace = centerIsCurrent ? shownMode : 0f;
        float alpha = quiet * Math.max(shownBar, inPlace * (1f - shownBar));
        if (alpha < 2) return;
        float barH = 18 * dp;
        paint.setShader(null);
        paint.setColor(0xFF000000);
        paint.setAlpha((int) (70 * shownBar));
        c.drawRect(0, 0, w, barH, paint);
        float y = lerp(line2Y, barH * 0.7f, shownBar);
        String s = trackTitle;
        if (shownBar > 0.5f) {
            s = (isPlaying ? "\u266A  " : "") + trackTitle;
            if (!playingMode && !playingAlbum.isEmpty()) s += "  \u00B7  " + playingAlbum;
        }
        drawLine(c, s, w / 2f, y, w * 0.9f, alpha);
    }

    private void drawPlayGlyph(Canvas c, float cx, float cy, float radius, float alpha) {
        paint.setColor(0xFF000000);
        paint.setAlpha((int) (110 * alpha));
        c.drawCircle(cx, cy, radius, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha((int) (240 * alpha));
        float t = radius * 0.5f;
        path.reset();
        path.moveTo(cx - t * 0.6f, cy - t);
        path.lineTo(cx + t, cy);
        path.lineTo(cx - t * 0.6f, cy + t);
        path.close();
        c.drawPath(path, paint);
    }

    private void drawProgress(Canvas c, int w, float y, float alpha) {
        float left = w * 0.22f, right = w * 0.78f, th = 6 * dp;
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha((int) (60 * alpha));
        rect.set(left, y, right, y + th);
        c.drawRoundRect(rect, th / 2, th / 2, paint);
        paint.setAlpha((int) (230 * alpha));
        rect.set(left, y, left + (right - left) * Math.max(0.02f, progress), y + th);
        c.drawRoundRect(rect, th / 2, th / 2, paint);
    }

    /**
     * Same look as the song dots: the row slides with the covers so the selected dot stays in
     * the middle, and fades at the edges. It wraps like the carousel, so there is no first or last.
     */
    private void drawDots(Canvas c, int w, float y, float alpha) {
        int n = items.size();
        if (n <= 1) return;
        float gap = 16 * dp, half = w * 0.30f;
        int reach = (int) (half / gap) + 1;
        for (int k = (int) Math.floor(shownPos) - reach; k <= (int) Math.ceil(shownPos) + reach; k++) {
            float x = w / 2f + (k - shownPos) * gap;
            float edge = Math.abs(x - w / 2f) / half;
            if (edge >= 1f) continue;
            float fade = edge < 0.7f ? 1f : (1f - edge) / 0.3f;
            boolean on = k == target;
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha((int) ((on ? 240 : 85) * alpha * fade));
            c.drawCircle(x, y, (on ? 5f : 3.2f) * dp, paint);
        }
    }

    /**
     * One dot per song, sliding so the highlighted one stays in the middle. The playing song is
     * a solid dot; while the wheel is choosing, the chosen one gets a ring. Dots fade at the edges.
     */
    private void drawSongs(Canvas c, int w, float y, float alpha) {
        if (trackCount <= 1) return;
        float gap = 16 * dp, half = w * 0.30f;
        for (int i = 0; i < trackCount; i++) {
            float x = w / 2f + (i - shownTrack) * gap;
            float edge = Math.abs(x - w / 2f) / half;
            if (edge >= 1f) continue;
            float fade = edge < 0.7f ? 1f : (1f - edge) / 0.3f;
            boolean playingDot = i == trackIndex;
            paint.setColor(0xFFFFFFFF);
            paint.setStyle(Paint.Style.FILL);
            paint.setAlpha((int) ((playingDot ? 240 : 85) * alpha * fade));
            c.drawCircle(x, y, (playingDot ? 5f : 3.2f) * dp, paint);
            if (i == pendingTrack && pendingTrack != trackIndex) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * dp);
                paint.setAlpha((int) (240 * alpha * fade));
                c.drawCircle(x, y, 8 * dp, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
    }

    private void drawBars(Canvas c, float x, float y, float alpha, long now) {
        float r = 14 * dp;
        paint.setColor(0xFF000000);
        paint.setAlpha((int) (120 * alpha));
        c.drawCircle(x, y, r, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha((int) (240 * alpha));
        float bw = 3 * dp, gap = 2 * dp;
        for (int i = 0; i < 3; i++) {
            float phase = (now % 900) / 900f * 6.283f + i * 1.7f;
            float bh = (0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(phase))) * r * 0.9f;
            float bx = x - (bw * 1.5f + gap) + i * (bw + gap);
            c.drawRect(bx, y + r * 0.45f - bh, bx + bw, y + r * 0.45f, paint);
        }
    }

    private void drawBookBadge(Canvas c, float x, float y, float alpha) {
        if (alpha <= 0.01f) return;
        float r = 14 * dp;
        paint.setColor(0xFF000000);
        paint.setAlpha((int) (120 * alpha));
        c.drawCircle(x, y, r, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha((int) (240 * alpha));
        // An open book: two pages meeting at a spine.
        float pw = r * 0.55f, ph = r * 0.6f;
        path.reset();
        path.moveTo(x, y - ph * 0.55f);
        path.lineTo(x - pw, y - ph * 0.8f);
        path.lineTo(x - pw, y + ph * 0.6f);
        path.lineTo(x, y + ph * 0.85f);
        path.lineTo(x + pw, y + ph * 0.6f);
        path.lineTo(x + pw, y - ph * 0.8f);
        path.close();
        c.drawPath(path, paint);
        paint.setColor(0xFF000000);
        paint.setAlpha((int) (140 * alpha));
        c.drawRect(x - 0.6f * dp, y - ph * 0.55f, x + 0.6f * dp, y + ph * 0.85f, paint);
    }

    /** Speaker plus a row of growing bars; no numbers. */
    private void drawVolume(Canvas c, int w, int h, float alpha) {
        float bw = w * 0.56f, bh = 46 * dp;
        rect.set((w - bw) / 2f, h - bh - 14 * dp, (w + bw) / 2f, h - 14 * dp);
        paint.setColor(0xFF000000);
        paint.setAlpha((int) (170 * alpha));
        c.drawRoundRect(rect, bh / 2, bh / 2, paint);

        paint.setColor(0xFFFFFFFF);
        paint.setAlpha((int) (240 * alpha));
        float sx = rect.left + 22 * dp, sy = rect.centerY(), s = 7 * dp;
        path.reset();
        path.moveTo(sx - s, sy - s * 0.5f);
        path.lineTo(sx - s * 0.2f, sy - s * 0.5f);
        path.lineTo(sx + s * 0.7f, sy - s * 1.2f);
        path.lineTo(sx + s * 0.7f, sy + s * 1.2f);
        path.lineTo(sx - s * 0.2f, sy + s * 0.5f);
        path.lineTo(sx - s, sy + s * 0.5f);
        path.close();
        c.drawPath(path, paint);

        int bars = 8;
        float left = sx + 22 * dp, right = rect.right - 20 * dp;
        float step = (right - left) / bars, barW = step * 0.6f;
        int lit = Math.round(volume * bars);
        for (int i = 0; i < bars; i++) {
            float bhI = (0.3f + 0.7f * (i + 1f) / bars) * bh * 0.55f;
            paint.setAlpha((int) ((i < lit ? 240 : 60) * alpha));
            float x = left + i * step;
            c.drawRect(x, sy + bh * 0.25f - bhI, x + barW, sy + bh * 0.25f, paint);
        }
    }

    /** One line of small text, cut with an ellipsis to fit. */
    private void drawLine(Canvas c, String s, float x, float y, float maxW, float alpha) {
        if (s == null || s.isEmpty() || alpha < 2) return;
        String fit = s;
        if (small.measureText(fit) > maxW) {
            int n = small.breakText(s, true, maxW - small.measureText("\u2026"), null);
            fit = s.substring(0, Math.max(0, n)) + "\u2026";
        }
        small.setAlpha((int) Math.min(255, alpha));
        c.drawText(fit, x, y, small);
    }

    /**
     * The iPod-style list: title bar, rows with a value on the right and a chevron when they
     * open another list, the highlighted row as a solid bar. Long lists scroll. Returns true while scrolling.
     */
    private boolean drawParentMenu(Canvas c, int w, int h) {
        paint.setShader(null);
        paint.setColor(0xFF000000);
        paint.setAlpha(242);
        c.drawRect(0, 0, w, h, paint);

        float headH = 24 * dp, footH = parentInfo.isEmpty() ? 6 * dp : 20 * dp, rowH = 24 * dp;
        float pad = 12 * dp;

        // Title bar
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(28);
        c.drawRect(0, 0, w, headH, paint);
        text.setTextSize(13 * dp);
        text.setAlpha(235);
        text.setFakeBoldText(true);
        c.drawText(ellipsize(text, parentTitle, w - 2 * pad), w / 2f, headH * 0.68f, text);
        text.setFakeBoldText(false);

        // Rows, scrolled so the highlight stays on screen.
        int visible = Math.max(1, (int) ((h - headH - footH) / rowH));
        float want = Math.max(0, Math.min(parentRows.size() - visible, parentSel - visible / 2));
        if (parentScroll < 0) parentScroll = want;
        parentScroll += (want - parentScroll) * 0.35f;
        boolean scrolling = Math.abs(want - parentScroll) > 0.01f;
        if (!scrolling) parentScroll = want;

        c.save();
        c.clipRect(0, headH, w, h - footH);
        text.setTextAlign(Paint.Align.LEFT);
        Paint right = small;
        right.setTextAlign(Paint.Align.RIGHT);
        right.setTextSize(12 * dp);
        for (int i = 0; i < parentRows.size(); i++) {
            float top = headH + (i - parentScroll) * rowH;
            if (top + rowH < headH || top > h) continue;
            ParentMenu.Row r = parentRows.get(i);
            boolean on = i == parentSel;
            if (on) {
                paint.setColor(0xFF3D8BFF);
                paint.setAlpha(255);
                c.drawRect(0, top, w, top + rowH, paint);
            }
            float base = top + rowH * 0.68f;
            float rightEdge = w - pad;
            if (r.more) {
                drawChevron(c, rightEdge - 3 * dp, top + rowH / 2f, on ? 255 : 150);
                rightEdge -= 14 * dp;
            }
            float valueW = 0;
            if (r.value != null) {
                right.setAlpha(on ? 255 : 150);
                String v = ellipsize(right, r.value, w * 0.4f);
                c.drawText(v, rightEdge, base, right);
                valueW = right.measureText(v) + 10 * dp;
            }
            text.setTextSize(13 * dp);
            text.setAlpha(on ? 255 : (r.action == null ? 120 : 215));
            c.drawText(ellipsize(text, r.label, rightEdge - valueW - pad), pad, base, text);
        }
        c.restore();
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(15 * dp);
        text.setAlpha(204);
        right.setTextAlign(Paint.Align.CENTER);
        right.setTextSize(11 * dp);

        // Scroll hint: a thin bar on the right when the list is longer than the screen.
        if (parentRows.size() > visible) {
            float trackTop = headH + 2 * dp, trackH = h - headH - footH - 4 * dp;
            float barH = trackH * visible / parentRows.size();
            float barTop = trackTop + (trackH - barH) * (parentScroll / (parentRows.size() - visible));
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(90);
            c.drawRect(w - 3 * dp, barTop, w - 1 * dp, barTop + barH, paint);
        }

        if (!parentInfo.isEmpty()) drawLine(c, parentInfo, w / 2f, h - 6 * dp, w - 2 * pad, 140);
        return scrolling;
    }

    private void drawChevron(Canvas c, float x, float y, int alpha) {
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(alpha);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * dp);
        paint.setStrokeCap(Paint.Cap.ROUND);
        float s = 4 * dp;
        path.reset();
        path.moveTo(x - s * 0.6f, y - s);
        path.lineTo(x + s * 0.4f, y);
        path.lineTo(x - s * 0.6f, y + s);
        c.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Both volume buttons held: a ring fills around a small lock until parent mode opens. */
    private void drawHold(Canvas c, int w, int h, long now) {
        float t = Math.max(0f, Math.min(1f, (now - holdStart) / (float) holdMs));
        float r = 34 * dp, cx = w / 2f, cy = h / 2f;
        paint.setShader(null);
        paint.setColor(0xFF000000);
        paint.setAlpha(170);
        c.drawCircle(cx, cy, r + 10 * dp, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5 * dp);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(50);
        c.drawCircle(cx, cy, r, paint);
        paint.setAlpha(240);
        rect.set(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(rect, -90, 360 * t, false, paint);
        // Lock: shackle arc over a body.
        paint.setStrokeWidth(2.5f * dp);
        float bw = 16 * dp, bh = 12 * dp, top = cy - 2 * dp;
        rect.set(cx - bw * 0.32f, top - bh * 0.95f, cx + bw * 0.32f, top + bh * 0.3f);
        c.drawArc(rect, 180, 180, false, paint);
        paint.setStyle(Paint.Style.FILL);
        c.drawRoundRect(new RectF(cx - bw / 2f, top, cx + bw / 2f, top + bh), 2 * dp, 2 * dp, paint);
    }

    private static String ellipsize(Paint p, String s, float maxW) {
        if (s == null) return "";
        if (p.measureText(s) <= maxW) return s;
        int n = p.breakText(s, true, Math.max(0, maxW - p.measureText("\u2026")), null);
        return s.substring(0, Math.max(0, n)) + "\u2026";
    }

    private void drawEmpty(Canvas c, int w, int h) {
        // Only a grown-up ever sees this, so words are fine here.
        c.drawText("No music yet", w / 2f, h / 2f - 8 * dp, text);
        text.setTextSize(12 * dp);
        c.drawText("Copy folders into " + Library.ROOT + "/ on the player", w / 2f, h / 2f + 14 * dp, text);
        text.setTextSize(15 * dp);
    }

    // ---- small helpers ---------------------------------------------------

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static int mix(int a, int b, float t) {
        if (a == b) return b;
        int r = (int) lerp((a >> 16) & 255, (b >> 16) & 255, t);
        int g = (int) lerp((a >> 8) & 255, (b >> 8) & 255, t);
        int bl = (int) lerp(a & 255, b & 255, t);
        int out = 0xFF000000 | (r << 16) | (g << 8) | bl;
        // Snap when close, or the integer lerp never quite arrives.
        if (Math.abs(r - ((b >> 16) & 255)) <= 1 && Math.abs(g - ((b >> 8) & 255)) <= 1 && Math.abs(bl - (b & 255)) <= 1) return b;
        return out;
    }

    private static int lighten(int c, float f) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * f));
        int g = Math.min(255, (int) (((c >> 8) & 255) * f));
        int b = Math.min(255, (int) ((c & 255) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int darken(int c, float f) { return lighten(c, f); }
}
