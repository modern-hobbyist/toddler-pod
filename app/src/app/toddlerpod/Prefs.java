package app.toddlerpod;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Everything parent mode can change, kept in one SharedPreferences file.
 * Items are keyed by folder name (Library.Item.id), the same key resume positions use.
 */
final class Prefs {

    static final float DEFAULT_VOLUME_CAP = 0.6f;
    static final String BG_COVER = "cover";   // background follows the cover's color (the default)

    private final SharedPreferences p;

    Prefs(Context c) { p = c.getSharedPreferences("settings", Context.MODE_PRIVATE); }

    // ---- favorites: ordered, shown first in the carousel --------------------

    List<String> favorites() { return split(p.getString("favorites", "")); }

    void setFavorites(List<String> ids) { p.edit().putString("favorites", join(ids)).apply(); }

    // ---- hidden: on the card, never in the carousel -------------------------

    Set<String> hidden() { return new HashSet<>(split(p.getString("hidden", ""))); }

    void setHidden(Set<String> ids) { p.edit().putString("hidden", join(new ArrayList<>(ids))).apply(); }

    // ---- volume cap, background, display timeout -----------------------------

    boolean wheelClick() { return p.getBoolean("wheelClick", true); }
    void setWheelClick(boolean on) { p.edit().putBoolean("wheelClick", on).apply(); }

    float volumeCap() { return p.getFloat("volumeCap", DEFAULT_VOLUME_CAP); }

    void setVolumeCap(float f) { p.edit().putFloat("volumeCap", f).apply(); }

    /** BG_COVER, "color:#RRGGBB", or "image:<file name in ToddlerPod/Backgrounds>". */
    String background() { return p.getString("background", BG_COVER); }

    void setBackground(String s) { p.edit().putString("background", s).apply(); }

    /** What she sees: favorites first in their order, then the rest by folder name, minus hidden ones. */
    List<Library.Item> kidOrder(List<Library.Item> all) {
        Set<String> hide = hidden();
        List<Library.Item> out = new ArrayList<>();
        for (String id : favorites()) {
            for (Library.Item it : all) if (it.id.equals(id) && !hide.contains(id)) out.add(it);
        }
        for (Library.Item it : all) if (!out.contains(it) && !hide.contains(it.id)) out.add(it);
        return out;
    }

    // Folder names can't contain a newline, so it is a safe separator.
    private static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        out.addAll(Arrays.asList(s.split("\n")));
        out.remove("");
        return out;
    }

    private static String join(List<String> ids) {
        StringBuilder b = new StringBuilder();
        for (String id : ids) { if (b.length() > 0) b.append('\n'); b.append(id); }
        return b.toString();
    }
}
