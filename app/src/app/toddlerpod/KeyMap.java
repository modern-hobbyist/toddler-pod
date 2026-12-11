package app.toddlerpod;

import android.view.KeyEvent;

/**
 * Translates raw key codes into the player's few actions.
 *
 * Verified on a real Y2, 2026-12-09 (`adb logcat -s ToddlerPodKeys`):
 * wheel clockwise = DPAD_DOWN, counterclockwise = DPAD_UP, center = ENTER,
 * top = BACK, bottom = MEDIA_PLAY_PAUSE, right = DPAD_RIGHT, left = DPAD_LEFT,
 * side buttons = VOLUME_UP / VOLUME_DOWN. Power never reaches the app.
 * Extra codes keep the emulator usable with a keyboard.
 */
final class KeyMap {

    enum Action { WHEEL_FORWARD, WHEEL_BACK, SELECT, BACK, NEXT, PREVIOUS, PLAY_PAUSE, VOLUME_UP, VOLUME_DOWN, PARENT, NONE }

    private KeyMap() {}

    static Action of(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_RIGHT: // Y2 right button: navigates like the wheel; center plays
                return Action.WHEEL_FORWARD;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_LEFT: // Y2 left button
                return Action.WHEEL_BACK;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                return Action.SELECT;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_ESCAPE:
                return Action.BACK;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_PAGE_DOWN:
            case KeyEvent.KEYCODE_N: // emulator keyboard
                return Action.NEXT;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_P: // emulator keyboard
                return Action.PREVIOUS;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_SPACE:
                return Action.PLAY_PAUSE;
            case KeyEvent.KEYCODE_VOLUME_UP:
                return Action.VOLUME_UP;
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                return Action.VOLUME_DOWN;
            case KeyEvent.KEYCODE_M: // emulator keyboard only: toggle parent mode in one key
                return Action.PARENT;
            default:
                return Action.NONE;
        }
    }
}
