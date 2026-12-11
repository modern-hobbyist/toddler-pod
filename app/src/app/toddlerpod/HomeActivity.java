package app.toddlerpod;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Home screen replacement. Owns the key handling; PodView draws, PlayerService plays.
 * Grown-up escape hatch, either of:
 *  - hold both volume buttons for 3 seconds (the Y2's Android 4.2 lets apps see that combo);
 *  - hold Volume Up and press Back (top of the wheel) twice. Android 8+ reserves both-volume for its
 *    accessibility shortcut, so this is the one that works on the API 30 emulator.
 */
public final class HomeActivity extends Activity implements PlayerService.Listener, ParentMenu.Host {

    private static final String KEY_TAG = "ToddlerPodKeys";

    private PodView view;
    private PlayerService player;

    // Parent mode: Volume Up held while Back is pressed twice. Two hands and an order; a toddler mashing won't get here.
    private boolean volUpHeld, backConsumed;
    private int backWhileVolUp;
    private boolean parentMode;
    private String parentInfo = "";
    private ParentMenu menu;
    private Prefs prefs;
    private List<Library.Item> allItems = new ArrayList<>(); // everything on the card; the carousel shows prefs.kidOrder(allItems)

    // Both volume buttons held for HOLD_MS toggles parent mode. A single press waits CHORD_MS before it
    // changes the volume, so pressing the two a moment apart doesn't nudge the volume first.
    private static final long HOLD_MS = 3000, CHORD_MS = 150;
    private boolean volUpDown, volDownDown, chord;
    private int pendingVolume;
    private final Runnable applyVolume = new Runnable() {
        @Override public void run() {
            int dir = pendingVolume;
            pendingVolume = 0;
            if (dir != 0) handle(dir > 0 ? KeyMap.Action.VOLUME_UP : KeyMap.Action.VOLUME_DOWN);
        }
    };
    private final Runnable holdDone = new Runnable() {
        @Override public void run() {
            view.setHold(0, 0);
            setParentMode(!parentMode);
        }
    };

    /**
     * The wheel on the playing screen only highlights a song; center starts it. With no press for
     * this long the highlight slides back, so fiddling with the wheel never changes the song.
     */
    private static final long SONG_PICK_MS = 3000;
    private final android.os.Handler handler = new android.os.Handler();
    private int pendingTrack = -1;
    private final Runnable startPendingSong = new Runnable() { // name kept for the existing callers: it now reverts
        @Override public void run() { clearPendingSong(); }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        menu = new ParentMenu(this);
        view = new PodView(this);
        view.setInput(new PodView.Input() {
            @Override public void onAction(KeyMap.Action a) { handle(a); }
        });
        setContentView(view);
        bindService(new Intent(this, PlayerService.class), connection, BIND_AUTO_CREATE);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_MEDIA_MOUNTED);
        f.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
        f.addDataScheme("file");
        registerReceiver(storageChanged, f);
        IntentFilter wake = new IntentFilter(Intent.ACTION_SCREEN_ON);
        wake.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(comeBack, wake);

        boxLink = new BoxLink(new BoxLink.Listener() {
            @Override public String onCard(String uid) { return playCard(uid); }
            @Override public void onRemoved() {
                boolean was = player != null && player.isPlaying();
                if (was) player.togglePause();
                Log.i("ToddlerPod", "card removed: " + (was ? "paused" : "was not playing"));
            }
        });
        boxLink.start();

        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
        }
    }

    /** A key-up lost while we were away would leave a volume button "held" forever. */
    private void resetKeyState() {
        handler.removeCallbacks(holdDone);
        handler.removeCallbacks(applyVolume);
        pendingVolume = 0;
        volUpDown = volDownDown = chord = volUpHeld = backConsumed = false;
        backWhileVolUp = 0;
        view.setHold(0, 0);
    }

    @Override protected void onPause() {
        resetKeyState();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (parentMode) setParentMode(false); // coming back from Settings or another app lands in kid mode
        hideSystemBars();
        rescan(); // picks up anything copied over USB while we were away
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars(); else resetKeyState();
    }

    /** Full screen, no nav bar. The immersive flag is ignored on Android 4.2, which has no nav bar to hide. */
    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        view.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | 0x00001000 /* SYSTEM_UI_FLAG_IMMERSIVE_STICKY, API 19 */);
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(startPendingSong);
        handler.removeCallbacks(applyVolume);
        handler.removeCallbacks(holdDone);
        unregisterReceiver(storageChanged);
        unregisterReceiver(comeBack);
        if (boxLink != null) boxLink.stop();
        if (wheelClick != null) wheelClick.release();
        if (player != null) player.setListener(null);
        unbindService(connection);
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        rescan();
    }

    private void rescan() {
        allItems = Library.scan();
        showKidItems();
        applyBackground(); // a picture on the card may have just appeared or gone
        Log.i("ToddlerPod", "library items=" + allItems.size());
        if (parentMode) { parentInfo = parentInfo(); menu.refresh(); }
    }

    /** Favorites first, hidden ones out, keeping the highlight on the same cover. */
    private void showKidItems() {
        Library.Item current = view.selectedItem();
        String keep = current != null ? current.id : (player != null && player.item() != null ? player.item().id : null);
        List<Library.Item> shown = prefs.kidOrder(allItems);
        view.setItems(shown, keep);
        // The item playing was just hidden: stop it and go back to the covers, so the screen never
        // shows one cover while another plays.
        boolean playingShown = false;
        if (player != null && player.item() != null) {
            for (Library.Item it : shown) if (it.id.equals(player.item().id)) playingShown = true;
        }
        if (player != null && player.item() != null && !playingShown) {
            clearPendingSong();
            if (player.isPlaying()) player.togglePause();
            view.showPlaying(false);
        }
    }

    /**
     * Something else on top when the screen wakes or the cable comes out (the stock app, Android's
     * "USB connected" screen): come back to the front. A grown-up in Android Settings is left alone,
     * and so is the USB storage screen while the cable is still in.
     */
    private final BroadcastReceiver comeBack = new BroadcastReceiver() {
        @Override public void onReceive(Context c, final Intent i) {
            // Wait a moment: plugging in wakes the screen just before Android shows its USB screen,
            // and checking too early would put Toddler Pod on top of it.
            handler.postDelayed(new Runnable() {
                @Override public void run() { comeBackNow(i); }
            }, 2000);
        }
    };

    private void comeBackNow(Intent i) {
        {
            String top = topPackage();
            boolean unplugged = Intent.ACTION_POWER_DISCONNECTED.equals(i.getAction());
            if (top == null || top.equals(getPackageName()) || top.equals("com.android.settings")) return;
            if (!unplugged && top.equals("com.android.systemui")) return;
            Log.i("ToddlerPod", "back to front over " + top + " (" + i.getAction() + ")");
            startActivity(new Intent(HomeActivity.this, HomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        }
    }

    @SuppressWarnings("deprecation")
    private String topPackage() {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            java.util.List<android.app.ActivityManager.RunningTaskInfo> t = am.getRunningTasks(1);
            return t.isEmpty() ? null : t.get(0).topActivity.getPackageName();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private final BroadcastReceiver storageChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { rescan(); }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            player = ((PlayerService.LocalBinder) b).service();
            player.setListener(HomeActivity.this);
            onPlayerChanged();
        }
        @Override public void onServiceDisconnected(ComponentName n) { player = null; }
    };

    @Override public void onPlayerChanged() {
        if (player == null) return;
        Library.Item it = player.item();
        view.setPlayer(it != null ? it.id : null, it != null ? it.title : "", player.isPlaying(), player.progress(),
                player.trackIndex(), player.trackCount(), player.trackTitle());
    }

    // ---- keys ------------------------------------------------------------

    /** Every key comes here first, before view focus handling can swallow the center button. */
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        if (KeyMap.of(code) == KeyMap.Action.NONE) return super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_DOWN) return onKeyDown(code, event);
        if (event.getAction() == KeyEvent.ACTION_UP) return onKeyUp(code, event);
        return true;
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        // Key codes and repeat counts only: enough to map the wheel, nothing personal.
        Log.d(KEY_TAG, "down code=" + keyCode + " scan=" + event.getScanCode() + " repeat=" + event.getRepeatCount());

        KeyMap.Action a = KeyMap.of(keyCode);
        if (a == KeyMap.Action.PARENT) { if (event.getRepeatCount() == 0) setParentMode(!parentMode); return true; }
        if (a == KeyMap.Action.VOLUME_UP || a == KeyMap.Action.VOLUME_DOWN) {
            if (event.getRepeatCount() > 0) return true; // holding a volume button doesn't ramp
            boolean up = a == KeyMap.Action.VOLUME_UP;
            if (up) { volUpDown = true; volUpHeld = true; backWhileVolUp = 0; } else volDownDown = true;
            if (volUpDown && volDownDown) {
                // Both down: drop the waiting single press and start the hold.
                chord = true;
                handler.removeCallbacks(applyVolume);
                pendingVolume = 0;
                handler.removeCallbacks(holdDone);
                handler.postDelayed(holdDone, HOLD_MS);
                view.setHold(SystemClock.uptimeMillis(), HOLD_MS);
                return true;
            }
            if (chord) return true; // letting go of a combo: no volume change
            handler.removeCallbacks(applyVolume);
            pendingVolume = up ? 1 : -1;
            handler.postDelayed(applyVolume, CHORD_MS);
            return true;
        }
        if (a == KeyMap.Action.BACK) {
            if (event.getRepeatCount() == 0 && volUpHeld) {
                backConsumed = true;
                if (++backWhileVolUp >= 2) { backWhileVolUp = 0; setParentMode(!parentMode); }
            }
            return true; // acted on at key up
        }
        if (event.getRepeatCount() > 0 && a == KeyMap.Action.SELECT) return true; // ignore held center
        return handle(a) || super.onKeyDown(keyCode, event);
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        KeyMap.Action a = KeyMap.of(keyCode);
        if (a == KeyMap.Action.VOLUME_UP || a == KeyMap.Action.VOLUME_DOWN) {
            if (a == KeyMap.Action.VOLUME_UP) { volUpDown = false; volUpHeld = false; backWhileVolUp = 0; }
            else volDownDown = false;
            handler.removeCallbacks(holdDone); // let go early: no parent mode
            view.setHold(0, 0);
            if (!volUpDown && !volDownDown) chord = false;
            return true;
        }
        if (a == KeyMap.Action.BACK) {
            if (backConsumed) backConsumed = false; // part of the parent combo, not a real Back
            else handle(KeyMap.Action.BACK);
            return true;
        }
        return KeyMap.of(keyCode) != KeyMap.Action.NONE || super.onKeyUp(keyCode, event);
    }

    @Override public void onBackPressed() { /* never leave the home screen */ }

    private boolean handle(KeyMap.Action a) {
        if (a == KeyMap.Action.NONE) return false;
        if (parentMode) {
            switch (a) {
                case WHEEL_FORWARD: case NEXT: menu.move(1); click(); return true;
                case WHEEL_BACK: case PREVIOUS: menu.move(-1); click(); return true;
                case SELECT: menu.select(); return true;
                case BACK: menu.back(); return true;
                case PLAY_PAUSE: // pause/resume only; never start an album hidden behind the menu
                    if (player != null && player.item() != null) player.togglePause();
                    return true;
                default: break; // volume and play/pause still work
            }
        }
        boolean playingScreen = view.inPlayingMode();

        switch (a) {
            case WHEEL_FORWARD:
            case WHEEL_BACK: {
                int dir = a == KeyMap.Action.WHEEL_FORWARD ? 1 : -1;
                if (!playingScreen) { view.move(dir); click(); }
                else if (player != null && player.trackCount() > 1) { pickSong(dir); click(); }
                else volume(dir); // one long file (Pooh, Gruffalo): nothing to pick, so the wheel is volume
                return true;
            }
            case VOLUME_UP: volume(1); return true;
            case VOLUME_DOWN: volume(-1); return true;
            case SELECT:
                if (playingScreen && player != null && pendingTrack >= 0 && pendingTrack != player.trackIndex()) {
                    int t = pendingTrack;
                    clearPendingSong();
                    player.jumpTo(t); // a highlighted song: center plays it
                } else if (playingScreen) {
                    clearPendingSong();
                    if (player != null) player.togglePause();
                } else openSelected();
                return true;
            case PLAY_PAUSE:
                if (player != null && player.item() != null) player.togglePause();
                else openSelected();
                return true;
            case NEXT:
                clearPendingSong();
                if (playingScreen) { if (player != null) player.next(); } else view.move(1);
                return true;
            case PREVIOUS:
                clearPendingSong();
                if (playingScreen) { if (player != null) player.previous(); } else view.move(-1);
                return true;
            case BACK:
                clearPendingSong();
                if (playingScreen) {
                    view.showPlaying(false);
                    if (player != null && player.item() != null) view.selectById(player.item().id);
                }
                return true;
            default:
                return false;
        }
    }

    /** Wheel on an album's playing screen: move the highlight along the songs; center starts it, a 3 s rest reverts it. */
    private void pickSong(int dir) {
        int count = player.trackCount();
        int from = pendingTrack >= 0 ? pendingTrack : player.trackIndex();
        int to = Math.max(0, Math.min(count - 1, from + dir));
        pendingTrack = to;
        view.setPendingTrack(to, player.titleOf(to));
        handler.removeCallbacks(startPendingSong);
        handler.postDelayed(startPendingSong, SONG_PICK_MS);
    }

    private void clearPendingSong() {
        handler.removeCallbacks(startPendingSong);
        pendingTrack = -1;
        view.setPendingTrack(-1, null);
    }

    // ---- parent mode -----------------------------------------------------

    private void setParentMode(boolean on) {
        parentMode = on;
        Log.i("ToddlerPod", "parent mode=" + on);
        if (on) {
            allItems = Library.scan();
            parentInfo = parentInfo();
            menu.open(); // redraws through redraw()
        } else {
            view.setParent(false, "", java.util.Collections.<ParentMenu.Row>emptyList(), 0, "");
        }
    }

    private String parentInfo() {
        java.io.File ext = android.os.Environment.getExternalStorageDirectory();
        long free = ext.getUsableSpace() / (1024 * 1024);
        int hidden = 0;
        java.util.Set<String> h = prefs.hidden();
        for (Library.Item it : allItems) if (h.contains(it.id)) hidden++;
        return allItems.size() + " items" + (hidden > 0 ? "  \u00B7  " + hidden + " hidden" : "")
                + "  \u00B7  " + String.format(java.util.Locale.US, "%.1f GB free", free / 1024f);
    }

    // ParentMenu.Host

    @Override public Prefs prefs() { return prefs; }
    @Override public List<Library.Item> allItems() { return allItems; }

    @Override public void libraryChanged() {
        showKidItems();
        parentInfo = parentInfo();
    }

    @Override public void volumeCapChanged() {
        if (player == null) return;
        player.setVolumeCap(prefs.volumeCap());
        view.flashVolume(player.volumeOfCap());
    }

    @Override public int screenTimeoutMs() {
        return Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, -1);
    }

    /** System-wide screen timeout. Android 6+ wants a one-time "modify system settings" grant first. */
    @Override public void setScreenTimeoutMs(int ms) {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.System.canWrite(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName())));
            return;
        }
        try {
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, ms);
        } catch (SecurityException e) {
            Log.w("ToddlerPod", "screen timeout not writable");
        }
    }

    @Override public long sleepRemainingMs() { return player == null ? 0 : player.sleepRemainingMs(); }
    @Override public void setSleepTimerMs(long ms) { if (player != null) player.setSleepTimer(ms); }

    @Override public void backgroundChanged() { applyBackground(); }

    /** Rescan, Android Settings, and any other home screen installed (the stock Innioasis UI). */
    @Override public List<ParentMenu.Row> systemRows() {
        List<ParentMenu.Row> r = new ArrayList<>();
        r.add(new ParentMenu.Row("USB storage (copy music)", null, false, new Runnable() {
            @Override public void run() { openUsbStorage(); }
        }));
        android.bluetooth.BluetoothAdapter bt = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        String addr = bt == null ? "no Bluetooth" : bt.isEnabled() ? bt.getAddress() : "Bluetooth off";
        // The card box firmware needs this address (firmware/toddlerpod-box/y2_address.h).
        r.add(new ParentMenu.Row("Card box address", addr, false, null));
        r.add(new ParentMenu.Row("Rescan library", null, false, new Runnable() {
            @Override public void run() { rescan(); }
        }));
        r.add(new ParentMenu.Row("Android Settings", null, false, new Runnable() {
            @Override public void run() { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        }));
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (android.content.pm.ResolveInfo ri : getPackageManager().queryIntentActivities(home, 0)) {
            final String pkg = ri.activityInfo.packageName, cls = ri.activityInfo.name;
            if (pkg.equals(getPackageName()) || cls.endsWith("FallbackHome")) continue;
            r.add(new ParentMenu.Row("Open " + ri.loadLabel(getPackageManager()), null, false, new Runnable() {
                @Override public void run() {
                    startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                            .setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
            }));
        }
        return r;
    }

    /**
     * Android's "USB connected" screen, where "Turn on USB storage" shows the Y2 as drives on a computer.
     * Ordinary apps may not open it on the Y2, so ask the root helper in the patched boot partition
     * (tools/y2/toddlerpod-helper.sh) by leaving a request file; without the helper, Storage settings.
     */
    private void openUsbStorage() {
        try {
            startActivity(new Intent().setClassName("com.android.systemui", "com.android.systemui.usb.UsbStorageActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        } catch (RuntimeException e) {
            Log.i("ToddlerPod", "USB storage screen not openable directly; asking the helper");
        }
        final java.io.File req = new java.io.File(getFilesDir(), "open-usb");
        try { new java.io.FileOutputStream(req).close(); } catch (java.io.IOException ignored) {}
        req.setReadable(true, false);
        getFilesDir().setExecutable(true, false);
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (req.exists()) { // no helper picked it up
                    req.delete();
                    startActivity(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
            }
        }, 2500);
    }

    @Override public void exitParentMode() { setParentMode(false); }

    @Override public void redraw() {
        if (parentMode) view.setParent(true, menu.title(), menu.rows(), menu.selection(), parentInfo);
    }

    /** Cover color (default), a fixed color, or a picture from ToddlerPod/Backgrounds. */
    private void applyBackground() {
        String bg = prefs.background();
        if (bg.startsWith("color:")) {
            try { view.setBackground(android.graphics.Color.parseColor(bg.substring(6)), null); return; }
            catch (IllegalArgumentException ignored) {}
        } else if (bg.startsWith("image:")) {
            String name = bg.substring(6);
            for (java.io.File f : Library.backgrounds()) {
                if (f.getName().equals(name)) {
                    android.graphics.Bitmap b = decodeForScreen(f);
                    if (b != null) { view.setBackground(null, b); return; }
                }
            }
        }
        view.setBackground(null, null); // cover color, or the picture went missing
    }

    /** Decodes at about screen size; a phone photo at full size would not fit in this device's memory. */
    private android.graphics.Bitmap decodeForScreen(java.io.File f) {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int sample = 1;
        while (o.outWidth / (sample * 2) >= dm.widthPixels && o.outHeight / (sample * 2) >= dm.heightPixels) sample *= 2;
        o = new android.graphics.BitmapFactory.Options();
        o.inSampleSize = sample;
        try { return android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o); }
        catch (OutOfMemoryError e) { return null; }
    }

    private BoxLink boxLink;
    private WheelClick wheelClick;

    private void click() {
        if (!prefs.wheelClick()) return;
        if (wheelClick == null) wheelClick = new WheelClick();
        wheelClick.tick();
    }

    /** A card went into the box: play its item. Returns the item id, or null if the card isn't paired. */
    private String playCard(String uid) {
        String id = BoxLink.loadCards().get(uid);
        Log.i("ToddlerPod", "card " + uid + " -> " + id);
        if (id == null || player == null) return null;
        for (Library.Item it : allItems) {
            if (!it.id.equals(id)) continue;
            if (parentMode) setParentMode(false);
            clearPendingSong();
            view.selectById(id);
            player.play(it);
            view.showPlaying(true);
            return id;
        }
        return null;
    }

    private void openSelected() {
        Library.Item it = view.selectedItem();
        if (it == null || player == null) return;
        player.play(it);
        view.showPlaying(true);
    }

    private void volume(int dir) {
        if (player == null) return;
        view.flashVolume(player.stepVolume(dir));
    }
}
