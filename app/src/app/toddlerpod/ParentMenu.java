package app.toddlerpod;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parent mode as an iPod-style menu: a stack of text lists. Wheel moves, center picks,
 * Back goes up a level (and out of parent mode from the top). She never sees any of it.
 */
final class ParentMenu {

    static final class Row {
        final String label, value;
        final boolean more;       // draws a chevron: opens another list
        final Runnable action;
        Row(String label, String value, boolean more, Runnable action) {
            this.label = label; this.value = value; this.more = more; this.action = action;
        }
    }

    interface Screen { String title(); List<Row> rows(); }

    /** What the menu needs from the app. HomeActivity implements it. */
    interface Host {
        Prefs prefs();
        List<Library.Item> allItems();          // everything on the card, hidden ones included
        void libraryChanged();                  // favorites or hidden changed: redo the carousel
        void volumeCapChanged();
        int screenTimeoutMs();                  // -1 when unreadable
        void setScreenTimeoutMs(int ms);
        long sleepRemainingMs();                // 0 = off
        void setSleepTimerMs(long ms);
        void backgroundChanged();
        List<Row> systemRows();                 // Android Settings, other home screens, rescan
        void exitParentMode();
        void redraw();
    }

    private final Host host;
    private final List<Screen> stack = new ArrayList<>();
    private final List<Integer> sels = new ArrayList<>();
    private List<Row> rows = Collections.emptyList();

    ParentMenu(Host host) { this.host = host; }

    // ---- navigation -------------------------------------------------------

    void open() {
        stack.clear();
        sels.clear();
        push(root);
    }

    String title() { return stack.isEmpty() ? "" : top().title(); }
    List<Row> rows() { return rows; }
    int selection() { return sels.isEmpty() ? 0 : sels.get(sels.size() - 1); }

    void move(int dir) {
        if (rows.isEmpty()) return;
        setSel(Math.max(0, Math.min(rows.size() - 1, selection() + dir)));
        host.redraw();
    }

    void select() {
        if (rows.isEmpty()) return;
        Row r = rows.get(selection());
        if (r.action != null) r.action.run();
        refresh();
    }

    void back() {
        if (stack.size() <= 1) { host.exitParentMode(); return; }
        stack.remove(stack.size() - 1);
        sels.remove(sels.size() - 1);
        refresh();
    }

    /** Rebuilds the current list after anything changed, keeping the highlight in range. */
    void refresh() {
        if (stack.isEmpty()) return;
        rows = top().rows();
        setSel(Math.max(0, Math.min(rows.size() - 1, selection())));
        host.redraw();
    }

    private void push(Screen s) {
        stack.add(s);
        sels.add(0);
        refresh();
    }

    private Screen top() { return stack.get(stack.size() - 1); }
    private void setSel(int i) { sels.set(sels.size() - 1, i); }

    // ---- screens ------------------------------------------------------------

    private final Screen root = new Screen() {
        @Override public String title() { return "Parent mode"; }
        @Override public List<Row> rows() {
            Prefs p = host.prefs();
            List<Row> r = new ArrayList<>();
            r.add(new Row("Back to kid mode", null, false, new Runnable() {
                @Override public void run() { host.exitParentMode(); }
            }));
            r.add(new Row("Favorites", String.valueOf(liveFavorites().size()), true, pushing(favorites)));
            r.add(new Row("Hidden", String.valueOf(liveHidden().size()), true, pushing(hidden)));
            r.add(new Row("Max volume", pct(p.volumeCap()), true, pushing(maxVolume)));
            r.add(new Row("Display timeout", timeoutLabel(host.screenTimeoutMs()), true, pushing(timeout)));
            final Prefs prefs = p;
            r.add(new Row("Wheel click", p.wheelClick() ? "On" : "Off", false, new Runnable() {
                @Override public void run() { prefs.setWheelClick(!prefs.wheelClick()); }
            }));
            long sleep = host.sleepRemainingMs();
            r.add(new Row("Sleep timer", sleep <= 0 ? "Off" : ((sleep + 59_999) / 60_000) + " min left", true, pushing(sleepTimer)));
            r.add(new Row("Background", backgroundLabel(p.background()), true, pushing(background)));
            r.addAll(host.systemRows());
            return r;
        }
    };

    /** Favorites in carousel order, then a way to add more. A favorite opens move/remove. */
    private final Screen favorites = new Screen() {
        @Override public String title() { return "Favorites"; }
        @Override public List<Row> rows() {
            List<Row> r = new ArrayList<>();
            List<Library.Item> favs = liveFavorites();
            for (int i = 0; i < favs.size(); i++) {
                final Library.Item it = favs.get(i);
                r.add(new Row((i + 1) + ".  " + it.title, null, true, new Runnable() {
                    @Override public void run() { push(favoriteDetail(it)); }
                }));
            }
            r.add(new Row("Add a favorite", null, true, pushing(addFavorite)));
            return r;
        }
    };

    private Screen favoriteDetail(final Library.Item it) {
        return new Screen() {
            @Override public String title() {
                int pos = host.prefs().favorites().indexOf(it.id);
                return it.title + (pos >= 0 ? "  ·  " + (pos + 1) + " of " + liveFavorites().size() : "");
            }
            @Override public List<Row> rows() {
                List<Row> r = new ArrayList<>();
                r.add(new Row("Move up", null, false, new Runnable() {
                    @Override public void run() { shiftFavorite(it.id, -1); }
                }));
                r.add(new Row("Move down", null, false, new Runnable() {
                    @Override public void run() { shiftFavorite(it.id, 1); }
                }));
                r.add(new Row("Remove from favorites", null, false, new Runnable() {
                    @Override public void run() {
                        List<String> f = host.prefs().favorites();
                        f.remove(it.id);
                        host.prefs().setFavorites(f);
                        host.libraryChanged();
                        back();
                    }
                }));
                return r;
            }
        };
    }

    private final Screen addFavorite = new Screen() {
        @Override public String title() { return "Add a favorite"; }
        @Override public List<Row> rows() {
            List<Row> r = new ArrayList<>();
            List<String> favs = host.prefs().favorites();
            Set<String> hide = host.prefs().hidden();
            for (final Library.Item it : byTitle(host.allItems())) {
                if (favs.contains(it.id)) continue;
                r.add(new Row(it.title, hide.contains(it.id) ? "hidden" : kind(it), false, new Runnable() {
                    @Override public void run() {
                        List<String> f = host.prefs().favorites();
                        f.add(it.id);
                        host.prefs().setFavorites(f);
                        host.libraryChanged();
                        back(); // back to the list, which now shows it at the bottom
                    }
                }));
            }
            if (r.isEmpty()) r.add(new Row("Everything is a favorite", null, false, null));
            return r;
        }
    };

    /** Every item with Shown/Hidden; center flips it. */
    private final Screen hidden = new Screen() {
        @Override public String title() { return "Hidden"; }
        @Override public List<Row> rows() {
            List<Row> r = new ArrayList<>();
            final Set<String> hide = host.prefs().hidden();
            for (final Library.Item it : byTitle(host.allItems())) {
                final boolean off = hide.contains(it.id);
                r.add(new Row(it.title, off ? "Hidden" : "Shown", false, new Runnable() {
                    @Override public void run() {
                        Set<String> h = host.prefs().hidden();
                        if (off) h.remove(it.id); else h.add(it.id);
                        host.prefs().setHidden(h);
                        host.libraryChanged();
                    }
                }));
            }
            if (r.isEmpty()) r.add(new Row("No music yet", null, false, null));
            return r;
        }
    };

    private final Screen maxVolume = new Screen() {
        @Override public String title() { return "Max volume"; }
        @Override public List<Row> rows() {
            List<Row> r = new ArrayList<>();
            float cur = host.prefs().volumeCap();
            for (int pct = 20; pct <= 100; pct += 10) {
                final float f = pct / 100f;
                r.add(new Row(pct + "%", Math.abs(f - cur) < 0.05f ? "✓" : null, false, new Runnable() {
                    @Override public void run() { host.prefs().setVolumeCap(f); host.volumeCapChanged(); }
                }));
            }
            return r;
        }
    };

    private static final int[] TIMEOUTS = {15_000, 30_000, 60_000, 120_000, 300_000, 600_000, Integer.MAX_VALUE};

    private final Screen timeout = new Screen() {
        @Override public String title() { return "Display timeout"; }
        @Override public List<Row> rows() {
            List<Row> r = new ArrayList<>();
            int cur = host.screenTimeoutMs();
            for (final int ms : TIMEOUTS) {
                r.add(new Row(timeoutLabel(ms), ms == cur ? "✓" : null, false, new Runnable() {
                    @Override public void run() { host.setScreenTimeoutMs(ms); }
                }));
            }
            return r;
        }
    };

    private final Screen sleepTimer = new Screen() {
        @Override public String title() { return "Sleep timer"; }
        @Override public List<Row> rows() {
            List<Row> r = new ArrayList<>();
            boolean on = host.sleepRemainingMs() > 0;
            r.add(new Row("Off", on ? null : "✓", false, new Runnable() {
                @Override public void run() { host.setSleepTimerMs(0); }
            }));
            for (final int min : new int[]{15, 30, 45, 60, 90}) {
                r.add(new Row(min + " min", null, false, new Runnable() {
                    @Override public void run() { host.setSleepTimerMs(min * 60_000L); }
                }));
            }
            return r;
        }
    };

    static final String[][] COLORS = {
            {"Night", "#20232A"}, {"Ocean", "#1E5F8C"}, {"Forest", "#2E6B3F"},
            {"Sunset", "#B5532E"}, {"Berry", "#7A2F6B"}, {"Sky", "#4A90C8"},
    };

    private final Screen background = new Screen() {
        @Override public String title() { return "Background"; }
        @Override public List<Row> rows() {
            List<Row> r = new ArrayList<>();
            String cur = host.prefs().background();
            r.add(bgRow("Cover color", Prefs.BG_COVER, cur));
            for (String[] c : COLORS) r.add(bgRow(c[0], "color:" + c[1], cur));
            for (File f : Library.backgrounds()) r.add(bgRow(f.getName(), "image:" + f.getName(), cur));
            if (Library.backgrounds().isEmpty()) {
                r.add(new Row("Pictures go in " + Library.ROOT + "/" + Library.BACKGROUNDS, null, false, null));
            }
            return r;
        }
    };

    private Row bgRow(String label, final String value, String cur) {
        return new Row(label, value.equals(cur) ? "✓" : null, false, new Runnable() {
            @Override public void run() { host.prefs().setBackground(value); host.backgroundChanged(); }
        });
    }

    // ---- helpers ------------------------------------------------------------

    private Runnable pushing(final Screen s) {
        return new Runnable() { @Override public void run() { push(s); } };
    }

    /** Favorites that are still on the card, in order. */
    private List<Library.Item> liveFavorites() {
        List<Library.Item> out = new ArrayList<>();
        List<Library.Item> all = host.allItems();
        for (String id : host.prefs().favorites()) {
            for (Library.Item it : all) if (it.id.equals(id)) out.add(it);
        }
        return out;
    }

    private List<Library.Item> liveHidden() {
        List<Library.Item> out = new ArrayList<>();
        Set<String> hide = host.prefs().hidden();
        for (Library.Item it : host.allItems()) if (hide.contains(it.id)) out.add(it);
        return out;
    }

    private void shiftFavorite(String id, int dir) {
        // Move among the favorites that are on the card; ones whose folder is gone stay put.
        List<String> f = host.prefs().favorites();
        List<Library.Item> live = liveFavorites();
        int i = -1;
        for (int k = 0; k < live.size(); k++) if (live.get(k).id.equals(id)) i = k;
        int j = i + dir;
        if (i < 0 || j < 0 || j >= live.size()) return;
        int a = f.indexOf(id), b = f.indexOf(live.get(j).id);
        Collections.swap(f, a, b);
        host.prefs().setFavorites(f);
        host.libraryChanged();
    }

    private static List<Library.Item> byTitle(List<Library.Item> in) {
        List<Library.Item> out = new ArrayList<>(in);
        Collections.sort(out, new Comparator<Library.Item>() {
            @Override public int compare(Library.Item a, Library.Item b) { return a.title.compareToIgnoreCase(b.title); }
        });
        return out;
    }

    private static String kind(Library.Item it) { return it.audiobook ? "book" : null; }

    private static String pct(float f) { return Math.round(f * 100) + "%"; }

    static String timeoutLabel(int ms) {
        if (ms < 0) return "?";
        if (ms >= 86_400_000) return "Never"; // Android stores "never" as a huge number
        if (ms < 60_000) return (ms / 1000) + " sec";
        if (ms % 60_000 == 0) return (ms / 60_000) + " min";
        return String.format(Locale.US, "%.1f min", ms / 60_000f);
    }

    private static String backgroundLabel(String bg) {
        if (bg.startsWith("color:")) {
            for (String[] c : COLORS) if (bg.equals("color:" + c[1])) return c[0];
            return "Color";
        }
        if (bg.startsWith("image:")) {
            for (File f : Library.backgrounds()) if (f.getName().equals(bg.substring(6))) return f.getName();
            return "Cover color"; // picture deleted: that's what is showing
        }
        return "Cover color";
    }
}
