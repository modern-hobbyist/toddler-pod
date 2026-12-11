#!/usr/bin/env python3
"""
A click wheel for the emulator: open http://127.0.0.1:8737 to see the emulator's screen live
with a Y2-style wheel and side volume buttons under it.

  python3 tools/wheel/server.py

Screen: adb screenrecord (h264) piped through ffmpeg into an MJPEG stream.
Buttons: raw key events written to the emulator's keyboard device, so presses can be held (press-and-hold and combos behave like real buttons). Needs adb on PATH or the
Homebrew SDK location, ffmpeg, and one running emulator. Stdlib only.
"""
import os
import shutil
import struct
import subprocess
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

PORT = 8737
HERE = os.path.dirname(os.path.abspath(__file__))
ADB = shutil.which("adb") or "/opt/homebrew/share/android-commandlinetools/platform-tools/adb"
FFMPEG = shutil.which("ffmpeg") or "/opt/homebrew/bin/ffmpeg"

# Linux key codes the emulator's keyboard (qwerty.kl) turns into these Android keys.
KEYS = {
    "wheel_forward": 108,  # DPAD_DOWN
    "wheel_back": 103,     # DPAD_UP
    "center": 28,          # ENTER (the emulator keyboard drops 232 DPAD_CENTER); KeyMap treats both as select
    "menu": 158,           # BACK
    "next": 163,           # MEDIA_NEXT
    "previous": 165,       # MEDIA_PREVIOUS
    "play_pause": 164,     # MEDIA_PLAY_PAUSE
    "vol_up": 115,
    "vol_down": 114,
    "parent": 50,          # M: emulator-only parent mode toggle
}


class Keys:
    """
    Writes key events straight to the emulator's keyboard device (qwerty2) through one long-lived
    adb exec-in stream. Real press and release, so holds and combos work. (The emulator console's
    `event send` answers OK but delivers nothing on this emulator.) Needs adb as root, which the
    google_apis/userdebug emulator image gives.
    """

    def __init__(self):
        self.lock = threading.Lock()
        self.sh = None
        self.dev = None

    def _find_device(self):
        out = subprocess.run(
            [ADB, "shell", "for d in /sys/class/input/event*; do echo $d $(cat $d/device/name); done"],
            capture_output=True, text=True).stdout
        for line in out.splitlines():
            parts = line.split(" ", 1)
            if len(parts) == 2 and parts[1].strip() == "qwerty2":
                return "/dev/input/" + parts[0].rsplit("/", 1)[1]
        return None

    def _shell(self):
        if self.sh is None or self.sh.poll() is not None:
            self.dev = self._find_device()
            if not self.dev:
                print("no qwerty2 keyboard found on the emulator")
                return None
            # Raw input_event structs straight into the device: one write per press, no process
            # per event (sendevent took ~27 ms each and backed up when the wheel spun fast).
            self.sh = subprocess.Popen([ADB, "exec-in", f"cat > {self.dev}"], stdin=subprocess.PIPE,
                                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        return self.sh

    def send(self, name, action):
        code = KEYS[name]
        ups = {"tap": [1, 0], "down": [1], "up": [0]}[action]
        # struct input_event on 64-bit Android: timeval (2 x int64), type u16, code u16, value s32.
        data = b"".join(struct.pack("<qqHHi", 0, 0, 1, code, v) + struct.pack("<qqHHi", 0, 0, 0, 0, 0) for v in ups)
        with self.lock:
            for _ in range(2):  # a restarted emulator leaves a dead shell: reconnect and resend once
                sh = self._shell()
                if sh is None:
                    return
                try:
                    sh.stdin.write(data)
                    sh.stdin.flush()
                    return
                except (BrokenPipeError, OSError):
                    self.sh = None


KEYS_OUT = Keys()


def send_key(name, action):
    KEYS_OUT.send(name, action)


class Frames:
    """Latest JPEG of the screen, refreshed by a screenrecord -> ffmpeg pipeline that restarts itself."""

    def __init__(self):
        self.frame = None
        self.seq = 0
        self.cond = threading.Condition()
        threading.Thread(target=self._run, daemon=True).start()

    def _run(self):
        while True:
            rec = subprocess.Popen(
                [ADB, "exec-out", "screenrecord", "--output-format=h264", "--bit-rate", "6000000", "-"],
                stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
            ff = subprocess.Popen(
                # Single-threaded decode, every frame passed straight through, flushed per packet:
                # frame threading would hold the last frames of an animation until the screen changes
                # again. (-flags low_delay and a tiny -probesize both make ffmpeg emit nothing here.)
                [FFMPEG, "-v", "error", "-threads", "1",
                 "-f", "h264", "-i", "-", "-fps_mode", "passthrough",
                 "-f", "image2pipe", "-c:v", "mjpeg", "-pix_fmt", "yuvj420p", "-q:v", "3",
                 "-flush_packets", "1", "-"],
                stdin=rec.stdout, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
            rec.stdout.close()
            buf = b""
            while True:
                chunk = ff.stdout.read1(65536) if hasattr(ff.stdout, "read1") else ff.stdout.read(4096)
                if not chunk:
                    break
                buf += chunk
                while True:
                    start = buf.find(b"\xff\xd8")
                    end = buf.find(b"\xff\xd9", start + 2)
                    if start < 0 or end < 0:
                        break
                    with self.cond:
                        self.frame = buf[start:end + 2]
                        self.seq += 1
                        self.cond.notify_all()
                    buf = buf[end + 2:]
            ff.wait()
            rec.wait()
            time.sleep(0.3)  # screenrecord stops after 3 minutes; start again

    def after(self, seq, timeout=1.0):
        """Long poll: the first frame newer than seq, or the current one after the timeout."""
        with self.cond:
            self.cond.wait_for(lambda: self.frame is not None and self.seq != seq, timeout=timeout)
            return self.seq, self.frame

    def wait_next(self, last):
        with self.cond:
            self.cond.wait_for(lambda: self.frame is not None and self.frame is not last, timeout=5)
            return self.frame


FRAMES = None


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        if os.environ.get("WHEEL_LOG"):  # paths and status codes only
            with open(os.environ["WHEEL_LOG"], "a") as f:
                f.write("%s %s\n" % (time.strftime("%H:%M:%S"), fmt % args))

    def do_GET(self):
        path = urlparse(self.path).path
        if path == "/":
            with open(os.path.join(HERE, "index.html"), "rb") as f:
                body = f.read()
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif path == "/frame":
            # The page fetches frames one by one; Chrome's <img> MJPEG support wasn't reliable.
            q = parse_qs(urlparse(self.path).query)
            seq, frame = FRAMES.after(int(q.get("after", ["-1"])[0]))
            if frame is None:
                self.send_response(204)
                self.end_headers()
                return
            self.send_response(200)
            self.send_header("Content-Type", "image/jpeg")
            self.send_header("Content-Length", str(len(frame)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Seq", str(seq))
            self.end_headers()
            self.wfile.write(frame)
        elif path == "/stream":
            self.send_response(200)
            self.send_header("Content-Type", "multipart/x-mixed-replace; boundary=frame")
            self.send_header("Cache-Control", "no-cache")
            self.end_headers()
            last = None
            try:
                while True:
                    frame = FRAMES.wait_next(last)
                    if frame is None or frame is last:
                        continue
                    last = frame
                    self.wfile.write(b"--frame\r\nContent-Type: image/jpeg\r\nContent-Length: "
                                     + str(len(frame)).encode() + b"\r\n\r\n" + frame + b"\r\n")
            except (BrokenPipeError, ConnectionResetError):
                pass
        else:
            self.send_error(404)

    def do_POST(self):
        q = parse_qs(urlparse(self.path).query)
        name, action = q.get("key", [""])[0], q.get("action", ["tap"])[0]
        if name not in KEYS or action not in ("tap", "down", "up"):
            self.send_error(400)
            return
        send_key(name, action)
        self.send_response(204)
        self.end_headers()


if __name__ == "__main__":
    FRAMES = Frames()
    print(f"Toddler Pod wheel: http://127.0.0.1:{PORT}")
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
