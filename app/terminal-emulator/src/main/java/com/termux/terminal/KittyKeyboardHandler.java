package com.termux.terminal;

import android.view.KeyEvent;

import java.util.ArrayDeque;

/**
 * Kitty Keyboard Protocol (progressive enhancement) — Phase 1.
 * Supports separate flag stacks for main and alternate screens:
 *  - CSI > flags u         push flags
 *  - CSI < n u             pop n entries (default 1)
 *  - CSI ? u                  query current flags (replies CSI ? flags u)
 *  - CSI = flags ; mode u     set (1), OR (2), or clear (3) flags
 * And flag 1 (disambiguate escape codes) encoding for key events.
 */
public final class KittyKeyboardHandler {
    public static final int FLAG_DISAMBIGUATE = 1;
    public static final int FLAG_REPORT_EVENTS = 2;
    public static final int FLAG_REPORT_ALTERNATE = 4;
    public static final int FLAG_REPORT_ALL_KEYS = 8;
    public static final int FLAG_REPORT_TEXT = 16;

    private static final int SUPPORTED_MASK = FLAG_DISAMBIGUATE;
    private static final int MAX_STACK_DEPTH = 32;

    private final ArrayDeque<Integer> mMainStack = new ArrayDeque<>();
    private final ArrayDeque<Integer> mAltStack = new ArrayDeque<>();

    private ArrayDeque<Integer> activeStack(boolean isAltScreen) {
        return isAltScreen ? mAltStack : mMainStack;
    }

    public void reset() {
        mMainStack.clear();
        mAltStack.clear();
    }

    public int getFlags(boolean isAltScreen) {
        Integer top = activeStack(isAltScreen).peek();
        return top != null ? top : 0;
    }

    public void push(boolean isAltScreen, int flags) {
        ArrayDeque<Integer> s = activeStack(isAltScreen);
        if (s.size() >= MAX_STACK_DEPTH) s.removeLast();
        s.push(flags & SUPPORTED_MASK);
    }

    public void pop(boolean isAltScreen, int count) {
        ArrayDeque<Integer> s = activeStack(isAltScreen);
        int n = count > 0 ? count : 1;
        while (n-- > 0 && !s.isEmpty()) s.pop();
    }

    public void set(boolean isAltScreen, int flags, int mode) {
        ArrayDeque<Integer> s = activeStack(isAltScreen);
        int cur = s.isEmpty() ? 0 : s.pop();
        int masked = flags & SUPPORTED_MASK;
        int next;
        switch (mode) {
            case 2:  next = cur | masked; break;
            case 3:  next = cur & ~masked; break;
            default: next = masked; break; // mode 1 (or omitted)
        }
        s.push(next);
    }

    public String queryResponse(boolean isAltScreen) {
        return "\033[?" + getFlags(isAltScreen) + "u";
    }

    /**
     * Encode a key event according to active Kitty keyboard flags.
     * Returns null when legacy Termux encoding should be used.
     */
    public String encodeKey(boolean isAltScreen, int keyCode, int keyMod) {
        int flags = getFlags(isAltScreen);
        if ((flags & FLAG_DISAMBIGUATE) == 0) return null;

        boolean shift = (keyMod & KeyHandler.KEYMOD_SHIFT) != 0;
        boolean alt = (keyMod & KeyHandler.KEYMOD_ALT) != 0;
        boolean ctrl = (keyMod & KeyHandler.KEYMOD_CTRL) != 0;
        int mod = 1 + (shift ? 1 : 0) + (alt ? 2 : 0) + (ctrl ? 4 : 0);

        switch (keyCode) {
            case KeyEvent.KEYCODE_ESCAPE:
                return mod > 1 ? "\033[27;" + mod + "u" : "\033[27u";
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                return mod > 1 ? "\033[13;" + mod + "u" : null;
            case KeyEvent.KEYCODE_TAB:
                return mod > 1 ? "\033[9;" + mod + "u" : null;
            case KeyEvent.KEYCODE_DEL:
                return mod > 1 ? "\033[127;" + mod + "u" : null;
            default:
                return null;
        }
    }

    /**
     * Disambiguate Ctrl+i / Ctrl+m / Ctrl+[ (or Ctrl+Alt+char) when flag 1 is active.
     */
    public String encodeCodePoint(boolean isAltScreen, int codePoint, boolean ctrl, boolean alt, boolean shift) {
        int flags = getFlags(isAltScreen);
        if ((flags & FLAG_DISAMBIGUATE) == 0) return null;
        if (!ctrl && !alt) return null;

        int mod = 1 + (shift ? 1 : 0) + (alt ? 2 : 0) + (ctrl ? 4 : 0);
        if (codePoint == 'i' || codePoint == 'm' || codePoint == '[' || (ctrl && alt)) {
            return "\033[" + codePoint + ";" + mod + "u";
        }
        return null;
    }
}
