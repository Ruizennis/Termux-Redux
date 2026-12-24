package com.termux.terminal;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.Inflater;

/**
 * Kitty Graphics Protocol MVP handler (ESC _ G ... ESC \).
 * Supports t=d (PNG f=100, RGBA f=32, RGB f=24), t=f/t=t (sandbox/storage restricted),
 * chunked m=1/m=0, 48 MB LRU cache (4096px max dim), a=q/q=0/1/2 replies,
 * and a=T / a=t / a=p / a=d with c=/r=/C=.
 */
public final class KittyGraphicsHandler {
    private static final long MAX_CACHE_BYTES = 48L * 1024L * 1024L;
    private static final int MAX_DIMENSION = 4096;


    private final TerminalEmulator mEmulator;
    private final ByteArrayOutputStream mApcBuf = new ByteArrayOutputStream(8192);
    private boolean mInKitty = false;
    private boolean mDecided = false;

    // Chunked transfer state
    private boolean mChunkActive = false;
    private final Map<String, String> mChunkParams = new HashMap<>();
    private final ByteArrayOutputStream mChunkPayload = new ByteArrayOutputStream(65536);
    private final byte[] mB64Rem = new byte[4];
    private int mB64RemLen = 0;

    // 48 MB LRU image cache keyed by Kitty image id
    private long mCacheBytes = 0;
    private final LinkedHashMap<Integer, Bitmap> mImageCache =
        new LinkedHashMap<>(16, 0.75f, true);
    // Maps Kitty image id -> active TerminalBuffer bitmapNum
    private final Map<Integer, Integer> mIdToBitmapNum = new HashMap<>();
    private final Map<Integer, int[]> mVirtualOrigins = new HashMap<>();
    private boolean mLastWasPlaceholder = false;
    private int mNextAutoId = 1;

    KittyGraphicsHandler(TerminalEmulator emulator) {
        mEmulator = emulator;
    }

    /** Returns true if this APC byte was consumed by Kitty Graphics. */
    boolean acceptByte(int b) {
        if (!mDecided) {
            mDecided = true;
            if (b == 'G') {
                mInKitty = true;
                mApcBuf.reset();
                return true;
            }
            return false;
        }
        if (!mInKitty) return false;
        if (mApcBuf.size() < MAX_CACHE_BYTES) {
            mApcBuf.write(b & 0xFF);
        }
        return true;
    }

    /** Fast-path check: true once ESC_G has been seen for the active APC sequence. */
    boolean isActive() {
        return mDecided && mInKitty;
    }

    /** Bulk-append raw APC payload bytes without per-byte parsing or lock overhead. */
    void acceptBytes(byte[] src, int off, int len) {
        if (!mInKitty || len <= 0) return;
        int avail = (int) (MAX_CACHE_BYTES - mApcBuf.size());
        if (avail > 0) {
            mApcBuf.write(src, off, Math.min(len, avail));
        }
    }

    void finish() {
        boolean wasKitty = mInKitty;
        mInKitty = false;
        mDecided = false;
        if (!wasKitty) {
            mApcBuf.reset();
            return;
        }
        byte[] raw = mApcBuf.toByteArray();
        mApcBuf.reset();
        handleCommand(raw);
    }

    void reset() {
        mInKitty = false;
        mDecided = false;
        mApcBuf.reset();
        mChunkActive = false;
        mChunkParams.clear();
        mChunkPayload.reset();
        mB64RemLen = 0;
    }

    private void handleCommand(byte[] raw) {
        int semi = -1;
        for (int i = 0; i < raw.length; i++) {
            if (raw[i] == ';') { semi = i; break; }
        }
        String header = semi >= 0
            ? new String(raw, 0, semi, StandardCharsets.US_ASCII)
            : new String(raw, StandardCharsets.US_ASCII);
        int pOff = semi >= 0 ? semi + 1 : raw.length;
        int pLen = raw.length - pOff;

        Map<String, String> params = new HashMap<>();
        if (!header.isEmpty()) {
            String[] parts = header.split(",");
            for (String p : parts) {
                int eq = p.indexOf('=');
                if (eq > 0) {
                    params.put(p.substring(0, eq).trim(), p.substring(eq + 1).trim());
                }
            }
        }

        int more = parseInt(params, "m", 0);
        if (mChunkActive) {
            if (pLen > 0) appendBase64(raw, pOff, pLen);
            if (more == 1) return;
            flushBase64Rem();
            Map<String, String> merged = new HashMap<>(mChunkParams);
            merged.putAll(params);
            byte[] decoded = mChunkPayload.toByteArray();
            mChunkActive = false;
            mChunkParams.clear();
            mChunkPayload.reset();
            mB64RemLen = 0;
            execute(merged, decoded);
            return;
        }

        if (more == 1) {
            mChunkActive = true;
            mChunkParams.clear();
            mChunkParams.putAll(params);
            mChunkPayload.reset();
            mB64RemLen = 0;
            if (pLen > 0) appendBase64(raw, pOff, pLen);
            return;
        }

        byte[] decoded;
        try {
            decoded = pLen > 0 ? Base64.decode(raw, pOff, pLen, Base64.DEFAULT) : new byte[0];
        } catch (Throwable t) {
            decoded = new byte[0];
        }
        execute(params, decoded);
    }

    private void appendBase64(byte[] src, int off, int len) {
        if (mChunkPayload.size() >= MAX_CACHE_BYTES * 2) return;
        int end = off + len;
        int i = off;
        // Fill carry buffer if partial quartet exists
        while (mB64RemLen > 0 && mB64RemLen < 4 && i < end) {
            byte b = src[i++];
            if (b == '\n' || b == '\r' || b == ' ' || b == '\t') continue;
            mB64Rem[mB64RemLen++] = b;
        }
        if (mB64RemLen == 4) {
            try {
                byte[] d = Base64.decode(mB64Rem, 0, 4, Base64.DEFAULT);
                if (d.length > 0) mChunkPayload.write(d, 0, d.length);
            } catch (Throwable ignored) {}
            mB64RemLen = 0;
        }
        // Fast bulk decode when remaining slice has no whitespace
        int rem = end - i;
        if (rem <= 0) return;
        boolean hasWs = false;
        for (int k = i; k < end; k++) {
            byte b = src[k];
            if (b == '\n' || b == '\r' || b == ' ' || b == '\t') { hasWs = true; break; }
        }
        if (!hasWs) {
            int bulk = (rem / 4) * 4;
            if (bulk > 0) {
                try {
                    byte[] d = Base64.decode(src, i, bulk, Base64.DEFAULT);
                    if (d.length > 0) mChunkPayload.write(d, 0, d.length);
                } catch (Throwable ignored) {}
                i += bulk;
            }
        }
        // Buffer leftover bytes (or whitespace-mixed tail)
        while (i < end) {
            byte b = src[i++];
            if (b == '\n' || b == '\r' || b == ' ' || b == '\t') continue;
            mB64Rem[mB64RemLen++] = b;
            if (mB64RemLen == 4) {
                try {
                    byte[] d = Base64.decode(mB64Rem, 0, 4, Base64.DEFAULT);
                    if (d.length > 0) mChunkPayload.write(d, 0, d.length);
                } catch (Throwable ignored) {}
                mB64RemLen = 0;
            }
        }
    }

    private void flushBase64Rem() {
        if (mB64RemLen <= 0) return;
        try {
            byte[] d = Base64.decode(mB64Rem, 0, mB64RemLen, Base64.DEFAULT);
            if (d.length > 0) mChunkPayload.write(d, 0, d.length);
        } catch (Throwable ignored) {}
        mB64RemLen = 0;
    }

    private void execute(Map<String, String> params, byte[] decodedPayload) {
        String action = params.getOrDefault("a", "T");
        int imageId = parseInt(params, "i", 0);
        int quiet = parseInt(params, "q", 0);

        if ("d".equals(action)) {
            handleDelete(params);
            return;
        }

        if ("p".equals(action)) {
            Bitmap bmp = mImageCache.get(imageId);
            if (bmp == null) {
                reply(imageId, quiet, "ENOENT:image not found");
                return;
            }
            placeBitmap(imageId, bmp, params);
            reply(imageId, quiet, "OK");
            return;
        }

        if ("q".equals(action)) {
            Bitmap bmp = decodePayload(params, decodedPayload);
            if (bmp != null) {
                bmp.recycle();
                reply(imageId, quiet, "OK");
            } else {
                reply(imageId, quiet, "EINVAL:decode failed");
            }
            return;
        }

        // a=T (transmit+display) or a=t (transmit only)
        Bitmap bmp = decodePayload(params, decodedPayload);
        if (bmp == null) {
            reply(imageId, quiet, "EINVAL:decode failed");
            return;
        }
        int id = imageId > 0 ? imageId : mNextAutoId++;
        if ("T".equals(action) && (parseInt(params, "c", 0) > 0 || parseInt(params, "r", 0) > 0)) {
            Bitmap cached = placeBitmap(id, bmp, params);
            if (cached != bmp) bmp.recycle();
            putCachedBitmap(id, cached);
        } else {
            putCachedBitmap(id, bmp);
            if ("T".equals(action)) placeBitmap(id, bmp, params);
        }
        reply(id, quiet, "OK");
    }

    private Bitmap decodePayload(Map<String, String> params, byte[] decodedPayload) {
        try {
            String transmission = params.getOrDefault("t", "d");
            int format = parseInt(params, "f", 32);
            int width = parseInt(params, "s", 0);
            int height = parseInt(params, "v", 0);

            byte[] rawBytes;
            if ("d".equals(transmission)) {
                rawBytes = decodedPayload;
            } else if ("f".equals(transmission) || "t".equals(transmission)) {
                String path = new String(decodedPayload, StandardCharsets.UTF_8).trim();
                File f = new File(path);
                if (!isAllowedPath(f)) return null;
                if (!f.exists() || !f.isFile()) return null;
                if (f.length() > MAX_CACHE_BYTES * 2) return null;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                try (FileInputStream fis = new FileInputStream(f)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
                }
                if ("t".equals(transmission)) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
                rawBytes = bos.toByteArray();
            } else {
                return null;
            }

            if (rawBytes == null || rawBytes.length == 0) return null;
            if ("z".equals(params.get("o"))) {
                rawBytes = inflateZlib(rawBytes);
                if (rawBytes == null || rawBytes.length == 0) return null;
            }

            Bitmap bmp;
            if (format == 100) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.length, bounds);
                int sample = 1;
                while (bounds.outWidth / sample > MAX_DIMENSION || bounds.outHeight / sample > MAX_DIMENSION) {
                    sample *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.length, opts);
            } else if (format == 32 && width > 0 && height > 0) {
                int need = width * height * 4;
                if (rawBytes.length < need) return null;
                bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                bmp.copyPixelsFromBuffer(ByteBuffer.wrap(rawBytes, 0, need));
            } else if (format == 24 && width > 0 && height > 0) {
                int pixels = width * height;
                if (rawBytes.length < pixels * 3) return null;
                int[] argb = new int[pixels];
                for (int i = 0; i < pixels; i++) {
                    int off = i * 3;
                    int r = rawBytes[off] & 0xFF;
                    int g = rawBytes[off + 1] & 0xFF;
                    int b = rawBytes[off + 2] & 0xFF;
                    argb[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
                bmp = Bitmap.createBitmap(argb, width, height, Bitmap.Config.RGB_565);
            } else {
                return null;
            }

            if (bmp == null) return null;
            if (bmp.getWidth() > MAX_DIMENSION || bmp.getHeight() > MAX_DIMENSION) {
                float scale = Math.min(MAX_DIMENSION / (float) bmp.getWidth(), MAX_DIMENSION / (float) bmp.getHeight());
                int nw = Math.max(1, Math.round(bmp.getWidth() * scale));
                int nh = Math.max(1, Math.round(bmp.getHeight() * scale));
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true);
                if (scaled != bmp) bmp.recycle();
                bmp = scaled;
            }
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] inflateZlib(byte[] src) {
        Inflater inf = new Inflater();
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(src.length * 4, 1024 * 1024));
        byte[] buf = new byte[16384];
        try {
            inf.setInput(src);
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0) {
                    if (inf.needsInput() || inf.needsDictionary()) break;
                    continue;
                }
                if (out.size() + n > MAX_CACHE_BYTES * 2) return null;
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            inf.end();
        }
    }

    private boolean isAllowedPath(File f) {
        try {
            String cp = f.getCanonicalPath();
            return cp.startsWith("/data/data/com.reduxD/")
                || cp.startsWith("/data/data/com.reduxT/")
                || cp.startsWith("/data/user/0/com.reduxD/")
                || cp.startsWith("/data/user/0/com.reduxT/")
                || cp.startsWith("/sdcard/")
                || cp.startsWith("/storage/emulated/0/");
        } catch (Throwable t) {
            return false;
        }
    }

    private void putCachedBitmap(int id, Bitmap bmp) {
        Bitmap old = mImageCache.remove(id);
        if (old != null) mCacheBytes -= old.getAllocationByteCount();
        mImageCache.put(id, bmp);
        mCacheBytes += bmp.getAllocationByteCount();
        Iterator<Map.Entry<Integer, Bitmap>> it = mImageCache.entrySet().iterator();
        while (mCacheBytes > MAX_CACHE_BYTES && it.hasNext()) {
            Map.Entry<Integer, Bitmap> e = it.next();
            if (e.getKey() == id) break;
            mCacheBytes -= e.getValue().getAllocationByteCount();
            mIdToBitmapNum.remove(e.getKey());
            it.remove();
        }
    }

    private Bitmap placeBitmap(int kittyId, Bitmap bmp, Map<String, String> params) {
        int cellW = mEmulator.getCellWidthPixels();
        int cellH = mEmulator.getCellHeightPixels();
        if (cellW <= 0) cellW = 11;
        if (cellH <= 0) cellH = 21;

        int cols = parseInt(params, "c", 0);
        int rows = parseInt(params, "r", 0);
        int noMove = parseInt(params, "C", 0);
        int virtualPlacement = parseInt(params, "U", 0);

        Bitmap renderBmp = bmp;
        if (cols > 0 || rows > 0) {
            int targetW = cols > 0 ? cols * cellW : bmp.getWidth();
            int targetH = rows > 0 ? rows * cellH : bmp.getHeight();
            if (targetW > 0 && targetH > 0 && (targetW != bmp.getWidth() || targetH != bmp.getHeight())) {
                renderBmp = Bitmap.createScaledBitmap(bmp, Math.min(targetW, MAX_DIMENSION), Math.min(targetH, MAX_DIMENSION), true);
            }
        }

        if (virtualPlacement == 1) {
            int bnum = mEmulator.getKittyScreen().addKittyBitmapOnly(renderBmp, cellW, cellH);
            if (bnum >= 0) {
                mIdToBitmapNum.put(kittyId, bnum);
                mVirtualOrigins.remove(kittyId);
            }
            return renderBmp;
        }
        int bitmapNum = mEmulator.getKittyScreen().addKittyBitmap(
            renderBmp, mEmulator.getCursorCol(), mEmulator.getCursorRow(), cellW, cellH
        );
        if (bitmapNum >= 0) {
            mIdToBitmapNum.put(kittyId, bitmapNum);
            int spanRows = Math.max(1, (renderBmp.getHeight() + cellH - 1) / cellH);
            if (noMove == 0) {
                int newRow = Math.min(mEmulator.mRows - 1, mEmulator.getCursorRow() + spanRows);
                mEmulator.setKittyCursorPosition(0, newRow);
            }
        }
        return renderBmp;
    }

    private void handleDelete(Map<String, String> params) {
        String d = params.getOrDefault("d", "a");
        if ("a".equalsIgnoreCase(d)) {
            mEmulator.getKittyScreen().clearTerminalBitmaps();
            if ("A".equals(d)) {
                mImageCache.clear();
                mCacheBytes = 0;
            }
            mIdToBitmapNum.clear();
            mVirtualOrigins.clear();
        } else if ("i".equalsIgnoreCase(d)) {
            int id = parseInt(params, "i", 0);
            Integer bnum = mIdToBitmapNum.remove(id);
            mVirtualOrigins.remove(id);
            if (bnum != null) mEmulator.getKittyScreen().removeTerminalBitmapByNum(bnum);
            if ("I".equals(d)) {
                Bitmap old = mImageCache.remove(id);
                if (old != null) mCacheBytes -= old.getAllocationByteCount();
            }
        } else if ("c".equalsIgnoreCase(d) || "p".equalsIgnoreCase(d)) {
            int x = "p".equalsIgnoreCase(d) ? Math.max(0, parseInt(params, "x", 1) - 1) : mEmulator.getCursorCol();
            int y = "p".equalsIgnoreCase(d) ? Math.max(0, parseInt(params, "y", 1) - 1) : mEmulator.getCursorRow();
            mEmulator.getKittyScreen().removeTerminalBitmapAtCell(x, y);
        }
    }

    private void reply(int id, int quiet, String msg) {
        if (quiet == 2) return;
        if (quiet == 1 && "OK".equals(msg)) return;
        String resp = id > 0 ? ("\033_Gi=" + id + ";" + msg + "\033\\") : ("\033_G;" + msg + "\033\\");
        mEmulator.sendKittyResponse(resp);
    }

    /** Returns true if codePoint was consumed as a Kitty Unicode placeholder (U+10EEEE) or its diacritic. */
    boolean handlePlaceholder(int codePoint, int foreColor, int col, int row) {
        if (codePoint == 0x10EEEE) {
            int id = foreColor & 0x00FFFFFF;
            Integer bnum = mIdToBitmapNum.get(id);
            if (bnum == null) {
                mLastWasPlaceholder = true;
                return true; // swallow placeholder + trailing diacritics even if not cached
            }
            int[] origin = mVirtualOrigins.get(id);
            if (origin == null || col < origin[0] || row < origin[1]) {
                origin = new int[] { col, row };
                mVirtualOrigins.put(id, origin);
            }
            int bx = col - origin[0];
            int by = row - origin[1];
            mEmulator.getKittyScreen().setKittyPlaceholderCell(col, row, bnum, bx, by);
            mLastWasPlaceholder = true;
            return true;
        }
        if (mLastWasPlaceholder && isKittyDiacritic(codePoint)) {
            return true; // swallow Kitty row/col combining diacritic
        }
        mLastWasPlaceholder = false;
        return false;
    }


    private static boolean isKittyDiacritic(int cp) {
        int t = Character.getType(cp);
        return t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK
            || (cp >= 0x0300 && cp <= 0x036F)
            || (cp >= 0x20D0 && cp <= 0x20FF)
            || (cp >= 0xFE20 && cp <= 0xFE2F);
    }

    private static int parseInt(Map<String, String> map, String key, int def) {
        String v = map.get(key);
        if (v == null || v.isEmpty()) return def;
        try { return Integer.parseInt(v); } catch (NumberFormatException e) { return def; }
    }
}
