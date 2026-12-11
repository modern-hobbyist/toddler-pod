package app.toddlerpod;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Bluetooth serial (SPP) link to the NFC card box. The Y2 listens; the box connects when a card
 * goes in or comes out, sends one line, reads the reply, and disconnects.
 *
 * Box to Y2:  "CARD <uid>"   a card was inserted (uid = the tag's factory UID, hex)
 *             "REMOVED"      the card was pulled out
 * Y2 to box:  "OK <item>"    playing that item
 *             "UNKNOWN <uid>" no item paired with this card
 *             "OK"           (after REMOVED) paused
 *
 * Card pairings live in ToddlerPod/cards.txt, one per line: "04A1B2C3D4E5F6 = 03 Moana"
 * (the item is the folder name). Lines starting with # are comments.
 */
final class BoxLink {

    static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final String TAG = "ToddlerPodBox";

    interface Listener {
        /** Main thread. Return the item id now playing, or null if the uid is not paired. */
        String onCard(String uid);
        void onRemoved();
    }

    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private volatile BluetoothServerSocket server;
    private Thread thread;

    BoxLink(Listener listener) { this.listener = listener; }

    void start() {
        final BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
        if (bt == null) { Log.w(TAG, "no Bluetooth adapter"); return; }
        running = true;
        thread = new Thread(new Runnable() {
            @Override public void run() { loop(bt); }
        }, "BoxLink");
        thread.start();
    }

    void stop() {
        running = false;
        BluetoothServerSocket s = server;
        if (s != null) try { s.close(); } catch (IOException ignored) {}
        if (thread != null) thread.interrupt();
    }

    private void loop(BluetoothAdapter bt) {
        while (running) {
            try {
                if (!bt.isEnabled()) { Thread.sleep(5000); continue; }
                server = bt.listenUsingInsecureRfcommWithServiceRecord("ToddlerPod", SPP);
                Log.i(TAG, "listening on " + bt.getAddress());
                while (running) {
                    BluetoothSocket s = server.accept();
                    handle(s);
                }
            } catch (InterruptedException e) {
                return;
            } catch (IOException e) {
                if (!running) return;
                Log.w(TAG, "server: " + e.getMessage());
                try { Thread.sleep(3000); } catch (InterruptedException ie) { return; }
            } finally {
                BluetoothServerSocket s = server;
                server = null;
                if (s != null) try { s.close(); } catch (IOException ignored) {}
            }
        }
    }

    private void handle(BluetoothSocket s) {
        String who = s.getRemoteDevice() != null ? s.getRemoteDevice().getAddress() : "?";
        Log.i(TAG, "connected " + who);
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            OutputStream out = s.getOutputStream();
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                Log.i(TAG, "got " + line);
                String reply = dispatch(line);
                out.write((reply + "\n").getBytes("UTF-8"));
                out.flush();
            }
        } catch (IOException e) {
            Log.i(TAG, "closed " + who + ": " + e.getMessage());
        } finally {
            try { s.close(); } catch (IOException ignored) {}
        }
    }

    /** Runs the command on the main thread and waits for its answer. */
    private String dispatch(String line) {
        final String[] parts = line.split("\\s+", 2);
        final String cmd = parts[0].toUpperCase();
        final String[] result = {"ERROR unknown command"};
        final Object done = new Object();
        final boolean[] finished = {false};
        main.post(new Runnable() {
            @Override public void run() {
                try {
                    if (cmd.equals("CARD") && parts.length == 2) {
                        String uid = parts[1].trim().toUpperCase();
                        String item = listener.onCard(uid);
                        result[0] = item != null ? "OK " + item : "UNKNOWN " + uid;
                    } else if (cmd.equals("REMOVED")) {
                        listener.onRemoved();
                        result[0] = "OK";
                    } else if (cmd.equals("PING")) {
                        result[0] = "PONG";
                    }
                } finally {
                    synchronized (done) { finished[0] = true; done.notifyAll(); }
                }
            }
        });
        synchronized (done) {
            long end = System.currentTimeMillis() + 3000;
            while (!finished[0]) {
                long left = end - System.currentTimeMillis();
                if (left <= 0) return "ERROR timeout";
                try { done.wait(left); } catch (InterruptedException e) { return "ERROR interrupted"; }
            }
        }
        return result[0];
    }

    /** uid (upper-case hex) to item folder name, read fresh from each library root's cards.txt. */
    static Map<String, String> loadCards() {
        Map<String, String> map = new HashMap<>();
        for (File root : Library.roots()) {
            File f = new File(root, "cards.txt");
            if (!f.isFile()) continue;
            BufferedReader r = null;
            try {
                r = new BufferedReader(new FileReader(f));
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String uid = line.substring(0, eq).trim().replace(":", "").replace(" ", "").toUpperCase();
                    String item = line.substring(eq + 1).trim();
                    if (!uid.isEmpty() && !item.isEmpty()) map.put(uid, item);
                }
            } catch (IOException e) {
                Log.w(TAG, "cards.txt: " + e.getMessage());
            } finally {
                if (r != null) try { r.close(); } catch (IOException ignored) {}
            }
        }
        return map;
    }
}
