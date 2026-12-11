package app.toddlerpod;

import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Finds the items on the player. The uploader writes this layout to the
 * internal storage or the microSD card:
 *
 *   ToddlerPod/
 *     01 Frozen/            one item = one folder, sorted by folder name
 *       cover.jpg           what she sees (cover.png / folder.jpg also work)
 *       01 Let It Go.mp3    tracks play in file-name order (subfolders like CD1/, CD2/ too)
 *     02 Gruffalo.book/     ".book" suffix = audiobook (book badge on the cover)
 */
final class Library {

    static final String ROOT = "ToddlerPod";
    static final String BOOK_SUFFIX = ".book";
    /** Pictures for the parent-mode Background setting: ToddlerPod/Backgrounds/*.jpg|png. Not an item. */
    static final String BACKGROUNDS = "Backgrounds";

    private static final String[] AUDIO_EXT = {".mp3", ".m4a", ".m4b", ".aac", ".ogg", ".flac", ".wav"};
    private static final String[] COVER_NAMES = {"cover.jpg", "cover.png", "folder.jpg", "folder.png", "cover.jpeg"};

    static final class Item {
        final String id;          // folder name; stable key for resume positions
        final boolean audiobook;
        final File cover;         // may be null: falls back to embedded art, then a color tile
        final List<File> tracks;
        final String title;       // folder name without the "01 " order prefix or ".book"

        Item(String id, boolean audiobook, File cover, List<File> tracks) {
            this.id = id;
            String t = audiobook ? id.substring(0, id.length() - BOOK_SUFFIX.length()) : id;
            this.title = t.replaceFirst("^\\d+[\\s._-]+", "");
            this.audiobook = audiobook;
            this.cover = cover;
            this.tracks = tracks;
        }
    }

    private Library() {}

    static List<Item> scan() {
        List<Item> items = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (File root : candidateRoots()) {
            File[] dirs = root.listFiles();
            if (dirs == null) continue;
            Arrays.sort(dirs, BY_NAME);
            for (File dir : dirs) {
                if (!dir.isDirectory() || dir.getName().startsWith(".")) continue;
                if (dir.getName().equalsIgnoreCase(BACKGROUNDS)) continue;
                if (!seen.add(dir.getName())) continue; // same item on both cards: first wins
                List<File> tracks = tracksIn(dir);
                if (tracks.isEmpty()) continue;
                boolean book = dir.getName().toLowerCase(Locale.US).endsWith(BOOK_SUFFIX);
                items.add(new Item(dir.getName(), book, coverIn(dir), tracks));
            }
        }
        Collections.sort(items, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                return a.id.compareToIgnoreCase(b.id);
            }
        });
        return items;
    }

    /** Background pictures from every card, sorted by name; first card wins on a duplicate name. */
    static List<File> backgrounds() {
        List<File> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (File root : candidateRoots()) {
            File[] files = new File(root, BACKGROUNDS).listFiles();
            if (files == null) continue;
            Arrays.sort(files, BY_NAME);
            for (File f : files) {
                String n = f.getName().toLowerCase(Locale.US);
                if (!f.isFile() || n.startsWith(".")) continue;
                if (!(n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png"))) continue;
                if (seen.add(f.getName())) out.add(f);
            }
        }
        return out;
    }

    /** The ToddlerPod folders that exist (internal storage and microSD). */
    static List<File> roots() { return candidateRoots(); }

    /** Internal storage plus the usual MediaTek microSD mount points. */
    private static List<File> candidateRoots() {
        List<File> roots = new ArrayList<>();
        roots.add(new File(Environment.getExternalStorageDirectory(), ROOT));
        for (String p : new String[]{"/storage/sdcard1", "/storage/sdcard0", "/mnt/sdcard2", "/storage/extSdCard"}) {
            File f = new File(p, ROOT);
            if (!roots.contains(f)) roots.add(f);
        }
        List<File> existing = new ArrayList<>();
        for (File f : roots) if (f.isDirectory()) existing.add(f);
        return existing;
    }

    /** Audio in the folder and its subfolders (CD1/, audio_files/...), in path order. */
    private static List<File> tracksIn(File dir) {
        List<File> out = new ArrayList<>();
        collectTracks(dir, 0, out);
        return out;
    }

    private static void collectTracks(File dir, int depth, List<File> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files, BY_NAME);
        for (File f : files) {
            if (f.getName().startsWith(".")) continue;
            if (f.isFile() && isAudio(f.getName())) out.add(f);
        }
        if (depth >= 2) return;
        for (File f : files) {
            if (f.isDirectory() && !f.getName().startsWith(".")) collectTracks(f, depth + 1, out);
        }
    }

    /**
     * Folders copied straight from a music library rarely say cover.jpg, so: a known cover
     * name here, then any picture here, then the same one level down. Null = embedded art.
     */
    private static File coverIn(File dir) {
        File f = imageIn(dir);
        if (f != null) return f;
        File[] subs = dir.listFiles();
        if (subs == null) return null;
        Arrays.sort(subs, BY_NAME);
        for (File s : subs) {
            if (!s.isDirectory()) continue;
            File named = namedCoverIn(s);
            if (named != null) return named;
        }
        for (File s : subs) {
            if (!s.isDirectory()) continue;
            File any = imageIn(s);
            if (any != null) return any;
        }
        return null;
    }

    private static File imageIn(File dir) {
        File named = namedCoverIn(dir);
        if (named != null) return named;
        File[] files = dir.listFiles();
        if (files == null) return null;
        Arrays.sort(files, BY_NAME);
        for (File f : files) {
            String n = f.getName().toLowerCase(Locale.US);
            if (f.isFile() && !n.startsWith(".") && !n.contains("small")
                    && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png"))) return f;
        }
        return null;
    }

    private static File namedCoverIn(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (String want : COVER_NAMES) {
            for (File f : files) if (f.isFile() && f.getName().equalsIgnoreCase(want)) return f;
        }
        return null;
    }

    /** A readable name from a file name: "01. Let It Go.mp3" becomes "Let It Go". */
    static String cleanTrackName(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        return cleanTitle(n);
    }

    /** Drops a leading track number ("003_", "01. ", "2 - "). */
    static String cleanTitle(String n) {
        String stripped = n.replaceFirst("^\\d+\\s*[._-]?\\s*", "");
        return stripped.isEmpty() ? n : stripped;
    }

    private static boolean isAudio(String name) {
        String lower = name.toLowerCase(Locale.US);
        for (String ext : AUDIO_EXT) if (lower.endsWith(ext)) return true;
        return false;
    }

    private static final Comparator<File> BY_NAME = new Comparator<File>() {
        @Override public int compare(File a, File b) {
            return a.getName().compareToIgnoreCase(b.getName());
        }
    };
}
