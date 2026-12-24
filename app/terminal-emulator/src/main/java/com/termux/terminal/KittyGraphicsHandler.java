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
    private static final class FastBuf extends ByteArrayOutputStream {
        FastBuf(int cap) { super(cap); }
        byte[] rawBuf() { return buf; }
        int rawLen() { return count; }
        void ensureCapacity(int minCap) {
            if (minCap > buf.length) {
                buf = java.util.Arrays.copyOf(buf, minCap);
            }
        }
    }

    private final FastBuf mApcBuf = new FastBuf(8192);
    private boolean mInKitty = false;
    private boolean mDecided = false;

    // Chunked transfer state
    private boolean mChunkActive = false;
    private final Map<String, String> mChunkParams = new HashMap<>();
    private final FastBuf mChunkPayload = new FastBuf(65536);
    private final byte[] mB64Rem = new byte[4];
    private final byte[] mB64Out3 = new byte[3];
    private int mB64RemLen = 0;

    // 48 MB LRU image cache keyed by Kitty image id
    private long mCacheBytes = 0;
    private final LinkedHashMap<Integer, Bitmap> mImageCache =
        new LinkedHashMap<>(16, 0.75f, true);
    // Maps Kitty image id -> active TerminalBuffer bitmapNum
    private final Map<Integer, Integer> mIdToBitmapNum = new HashMap<>();
    private final Map<Long, Integer> mPlacementToBitmapNum = new HashMap<>();
    private final Map<Long, Integer> mPlacementZ = new HashMap<>();
    private static long pKey(int id, int pid) { return (((long) id) << 32) | (pid & 0xFFFFFFFFL); }
    private final Map<Integer, int[]> mVirtualOrigins = new HashMap<>();
    private boolean mLastWasPlaceholder = false;
    private int mPhId = 0, mPhCol = 0, mPhRow = 0, mPhIdx = 0, mPhRowVal = 0, mPhColVal = 0;
    private boolean mPhHasRow = false, mPhHasCol = false;
    private static final int[] KITTY_DIACRITICS = {
        0x0305, 0x030D, 0x030E, 0x0310, 0x0312, 0x033D, 0x033E, 0x033F, 0x0346, 0x034A, 0x034B, 0x034C,
        0x0350, 0x0351, 0x0352, 0x0357, 0x035B, 0x0363, 0x0364, 0x0365, 0x0366, 0x0367, 0x0368, 0x0369,
        0x036A, 0x036B, 0x036C, 0x036D, 0x036E, 0x036F, 0x0483, 0x0484, 0x0485, 0x0486, 0x0487, 0x0592,
        0x0593, 0x0594, 0x0595, 0x0597, 0x0598, 0x0599, 0x059C, 0x059D, 0x059E, 0x059F, 0x05A0, 0x05A1,
        0x05A8, 0x05A9, 0x05AB, 0x05AC, 0x05AF, 0x05C4, 0x0610, 0x0611, 0x0612, 0x0613, 0x0614, 0x0615,
        0x0616, 0x0617, 0x0657, 0x0658, 0x0659, 0x065A, 0x065B, 0x065D, 0x065E, 0x06D6, 0x06D7, 0x06D8,
        0x06D9, 0x06DA, 0x06DB, 0x06DC, 0x06DF, 0x06E0, 0x06E1, 0x06E2, 0x06E4, 0x06E7, 0x06E8, 0x06EB,
        0x06EC, 0x0730, 0x0732, 0x0733, 0x0735, 0x0736, 0x073A, 0x073D, 0x073F, 0x0740, 0x0741, 0x0743,
        0x0745, 0x0747, 0x0749, 0x074A, 0x07EB, 0x07EC, 0x07ED, 0x07EE, 0x07EF, 0x07F0, 0x07F1, 0x07F3,
        0x0816, 0x0817, 0x0818, 0x0819, 0x081B, 0x081C, 0x081D, 0x081E, 0x081F, 0x0820, 0x0821, 0x0822,
        0x0823, 0x0825, 0x0826, 0x0827, 0x0829, 0x082A, 0x082B, 0x082C, 0x082D, 0x0951, 0x0953, 0x0954,
        0x0F82, 0x0F83, 0x0F86, 0x0F87, 0x135D, 0x135E, 0x135F, 0x17DD, 0x193A, 0x1A17, 0x1A75, 0x1A76,
        0x1A77, 0x1A78, 0x1A79, 0x1A7A, 0x1A7B, 0x1A7C, 0x1B6B, 0x1B6D, 0x1B6E, 0x1B6F, 0x1B70, 0x1B71,
        0x1B72, 0x1B73, 0x1CD0, 0x1CD1, 0x1CD2, 0x1CDA, 0x1CDB, 0x1CE0, 0x1DC0, 0x1DC1, 0x1DC3, 0x1DC4,
        0x1DC5, 0x1DC6, 0x1DC7, 0x1DC8, 0x1DC9, 0x1DCB, 0x1DCC, 0x1DD1, 0x1DD2, 0x1DD3, 0x1DD4, 0x1DD5,
        0x1DD6, 0x1DD7, 0x1DD8, 0x1DD9, 0x1DDA, 0x1DDB, 0x1DDC, 0x1DDD, 0x1DDE, 0x1DDF, 0x1DE0, 0x1DE1,
        0x1DE2, 0x1DE3, 0x1DE4, 0x1DE5, 0x1DE6, 0x1DFE, 0x20D0, 0x20D1, 0x20D4, 0x20D5, 0x20D6, 0x20D7,
        0x20DB, 0x20DC, 0x20E1, 0x20E7, 0x20E9, 0x20F0, 0x2CEF, 0x2CF0, 0x2CF1, 0x2DE0, 0x2DE1, 0x2DE2,
        0x2DE3, 0x2DE4, 0x2DE5, 0x2DE6, 0x2DE7, 0x2DE8, 0x2DE9, 0x2DEA, 0x2DEB, 0x2DEC, 0x2DED, 0x2DEE,
        0x2DEF, 0x2DF0, 0x2DF1, 0x2DF2, 0x2DF3, 0x2DF4, 0x2DF5, 0x2DF6, 0x2DF7, 0x2DF8, 0x2DF9, 0x2DFA,
        0x2DFB, 0x2DFC, 0x2DFD, 0x2DFE, 0x2DFF, 0xA66F, 0xA67C, 0xA67D, 0xA6F0, 0xA6F1, 0xA8E0, 0xA8E1,
        0xA8E2, 0xA8E3, 0xA8E4, 0xA8E5, 0xA8E6, 0xA8E7, 0xA8E8, 0xA8E9, 0xA8EA, 0xA8EB, 0xA8EC, 0xA8ED,
        0xA8EE, 0xA8EF, 0xA8F0, 0xA8F1, 0xAAB0, 0xAAB2, 0xAAB3, 0xAAB7, 0xAAB8, 0xAABE, 0xAABF, 0xAAC1,
        0xFE20, 0xFE21, 0xFE22, 0xFE23, 0xFE24, 0xFE25, 0xFE26, 0x10A0F, 0x10A38, 0x1D185, 0x1D186, 0x1D187,
        0x1D188, 0x1D189, 0x1D1AA, 0x1D1AB, 0x1D1AC, 0x1D1AD, 0x1D242, 0x1D243, 0x1D244
    };
    private static final Map<Integer, Integer> DIACRITIC_INDEX = new HashMap<>(KITTY_DIACRITICS.length * 2);
    static {
        for (int i = 0; i < KITTY_DIACRITICS.length; i++) {
            DIACRITIC_INDEX.put(KITTY_DIACRITICS[i], i);
        }
    }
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
        handleCommand(mApcBuf.rawBuf(), mApcBuf.rawLen());
        mApcBuf.reset();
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

    private static int scanMoreFlag(byte[] raw, int hLen) {
        for (int i = 0; i + 2 < hLen; i++) {
            if (raw[i] == 'm' && raw[i + 1] == '=' && (i == 0 || raw[i - 1] == ',' || raw[i - 1] == ' ')) {
                return raw[i + 2] == '1' ? 1 : 0;
            }
        }
        return 0;
    }

    private void handleCommand(byte[] raw, int rawLen) {
        int semi = -1;
        for (int i = 0; i < rawLen; i++) {
            if (raw[i] == ';') { semi = i; break; }
        }
        int hLen = semi >= 0 ? semi : rawLen;
        int pOff = semi >= 0 ? semi + 1 : rawLen;
        int pLen = rawLen - pOff;

        // Zero-alloc fast path for middle continuation chunks (m=1)
        if (mChunkActive) {
            int more = scanMoreFlag(raw, hLen);
            if (more == 1) {
                if (pLen > 0) appendBase64(raw, pOff, pLen);
                return;
            }
        }

        String header = new String(raw, 0, hLen, StandardCharsets.US_ASCII);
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
            int sw = parseInt(params, "s", 0);
            int sh = parseInt(params, "v", 0);
            if (sw > 0 && sh > 0 && !"z".equals(params.get("o"))) {
                int bpp = parseInt(params, "f", 32) == 24 ? 3 : 4;
                long est = (long) sw * sh * bpp;
                if (est > 0 && est <= MAX_CACHE_BYTES) {
                    mChunkPayload.ensureCapacity((int) est);
                }
            }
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
        if (mB64RemLen == 4) decodeRem4();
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

    private static int b64Val(byte b) {
        if (b >= 'A' && b <= 'Z') return b - 'A';
        if (b >= 'a' && b <= 'z') return b - 'a' + 26;
        if (b >= '0' && b <= '9') return b - '0' + 52;
        if (b == '+' || b == '-') return 62;
        if (b == '/' || b == '_') return 63;
        return -1;
    }

    private void decodeRem4() {
        int v0 = b64Val(mB64Rem[0]), v1 = b64Val(mB64Rem[1]);
        if (v0 >= 0 && v1 >= 0) {
            int out = 0;
            mB64Out3[out++] = (byte) ((v0 << 2) | (v1 >> 4));
            int v2 = mB64Rem[2] == '=' ? -1 : b64Val(mB64Rem[2]);
            int v3 = mB64Rem[3] == '=' ? -1 : b64Val(mB64Rem[3]);
            if (v2 >= 0) {
                mB64Out3[out++] = (byte) (((v1 & 0x0F) << 4) | (v2 >> 2));
                if (v3 >= 0) mB64Out3[out++] = (byte) (((v2 & 0x03) << 6) | v3);
            }
            mChunkPayload.write(mB64Out3, 0, out);
        }
        mB64RemLen = 0;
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
            int evId = e.getKey();
            mCacheBytes -= e.getValue().getAllocationByteCount();
            Integer evBnum = mIdToBitmapNum.remove(evId);
            mVirtualOrigins.remove(evId);
            if (evBnum != null) mEmulator.getKittyScreen().removeTerminalBitmapByNum(evBnum);
            java.util.ArrayList<Long> evKeys = new java.util.ArrayList<>();
            for (long pk : mPlacementToBitmapNum.keySet()) {
                if ((int) (pk >>> 32) == evId) evKeys.add(pk);
            }
            for (long pk : evKeys) {
                Integer pb = mPlacementToBitmapNum.remove(pk);
                mPlacementZ.remove(pk);
                if (pb != null) mEmulator.getKittyScreen().removeTerminalBitmapByNum(pb);
            }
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
        int pid = parseInt(params, "p", 0);
        int zIndex = parseInt(params, "z", 0);
        int offX = Math.max(0, Math.min(cellW - 1, parseInt(params, "X", 0)));
        int offY = Math.max(0, Math.min(cellH - 1, parseInt(params, "Y", 0)));

        Bitmap renderBmp = bmp;
        int sx = Math.max(0, parseInt(params, "x", 0));
        int sy = Math.max(0, parseInt(params, "y", 0));
        int sw = parseInt(params, "w", 0);
        int sh = parseInt(params, "h", 0);
        if (sx > 0 || sy > 0 || sw > 0 || sh > 0) {
            int bw = bmp.getWidth(), bh = bmp.getHeight();
            if (sx < bw && sy < bh) {
                int cw = sw > 0 ? Math.min(sw, bw - sx) : (bw - sx);
                int ch = sh > 0 ? Math.min(sh, bh - sy) : (bh - sy);
                if (cw > 0 && ch > 0 && (sx > 0 || sy > 0 || cw < bw || ch < bh)) {
                    renderBmp = Bitmap.createBitmap(bmp, sx, sy, cw, ch);
                }
            }
        }
        if (cols > 0 || rows > 0) {
            int rw = renderBmp.getWidth(), rh = renderBmp.getHeight();
            int targetW = cols > 0 ? cols * cellW : rw;
            int targetH = rows > 0 ? rows * cellH : rh;
            if (targetW > 0 && targetH > 0 && (targetW != rw || targetH != rh)) {
                Bitmap scaled = Bitmap.createScaledBitmap(renderBmp, Math.min(targetW, MAX_DIMENSION), Math.min(targetH, MAX_DIMENSION), true);
                if (renderBmp != bmp && scaled != renderBmp) renderBmp.recycle();
                renderBmp = scaled;
            }
        }
        if (offX > 0 || offY > 0) {
            int nw = Math.min(MAX_DIMENSION, renderBmp.getWidth() + offX);
            int nh = Math.min(MAX_DIMENSION, renderBmp.getHeight() + offY);
            Bitmap padded = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888);
            new android.graphics.Canvas(padded).drawBitmap(renderBmp, offX, offY, null);
            if (renderBmp != bmp) renderBmp.recycle();
            renderBmp = padded;
        }

        if (virtualPlacement == 1) {
            int bnum = mEmulator.getKittyScreen().addKittyBitmapOnly(renderBmp, cellW, cellH);
            if (bnum >= 0) {
                long pk = pKey(kittyId, pid);
                mIdToBitmapNum.put(kittyId, bnum);
                mPlacementToBitmapNum.put(pk, bnum);
                mPlacementZ.put(pk, zIndex);
                mVirtualOrigins.remove(kittyId);
            }
            return renderBmp;
        }
        int bitmapNum = mEmulator.getKittyScreen().addKittyBitmap(
            renderBmp, mEmulator.getCursorCol(), mEmulator.getCursorRow(), cellW, cellH
        );
        if (bitmapNum >= 0) {
            long pk = pKey(kittyId, pid);
            mIdToBitmapNum.put(kittyId, bitmapNum);
            mPlacementToBitmapNum.put(pk, bitmapNum);
            mPlacementZ.put(pk, zIndex);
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
            mPlacementToBitmapNum.clear();
            mPlacementZ.clear();
            mVirtualOrigins.clear();
        } else if ("i".equalsIgnoreCase(d)) {
            int id = parseInt(params, "i", 0);
            int pid = parseInt(params, "p", 0);
            if (pid > 0) {
                long pk = pKey(id, pid);
                Integer bnum = mPlacementToBitmapNum.remove(pk);
                mPlacementZ.remove(pk);
                if (bnum != null) mEmulator.getKittyScreen().removeTerminalBitmapByNum(bnum);
            } else {
                Integer bnum = mIdToBitmapNum.remove(id);
                mVirtualOrigins.remove(id);
                if (bnum != null) mEmulator.getKittyScreen().removeTerminalBitmapByNum(bnum);
                java.util.ArrayList<Long> drop = new java.util.ArrayList<>();
                for (long pk : mPlacementToBitmapNum.keySet()) {
                    if ((int) (pk >>> 32) == id) drop.add(pk);
                }
                for (long pk : drop) {
                    Integer pb = mPlacementToBitmapNum.remove(pk);
                    mPlacementZ.remove(pk);
                    if (pb != null) mEmulator.getKittyScreen().removeTerminalBitmapByNum(pb);
                }
            }
            if ("I".equals(d)) {
                Bitmap old = mImageCache.remove(id);
                if (old != null) mCacheBytes -= old.getAllocationByteCount();
            }
        } else if ("z".equalsIgnoreCase(d)) {
            int targetZ = parseInt(params, "z", 0);
            java.util.ArrayList<Long> drop = new java.util.ArrayList<>();
            for (Map.Entry<Long, Integer> e : mPlacementZ.entrySet()) {
                if (e.getValue() == targetZ) drop.add(e.getKey());
            }
            for (long pk : drop) {
                Integer pb = mPlacementToBitmapNum.remove(pk);
                mPlacementZ.remove(pk);
                if (pb != null) mEmulator.getKittyScreen().removeTerminalBitmapByNum(pb);
            }
        } else if ("c".equalsIgnoreCase(d) || "p".equalsIgnoreCase(d)) {
            int x = "p".equalsIgnoreCase(d) ? Math.max(0, parseInt(params, "x", 1) - 1) : mEmulator.getCursorCol();
            int y = "p".equalsIgnoreCase(d) ? Math.max(0, parseInt(params, "y", 1) - 1) : mEmulator.getCursorRow();
            mEmulator.getKittyScreen().removeTerminalBitmapAtCell(x, y);
        } else if ("x".equalsIgnoreCase(d)) {
            int col = Math.max(0, parseInt(params, "x", 1) - 1);
            mEmulator.getKittyScreen().removeTerminalBitmapsInCol(col);
        } else if ("y".equalsIgnoreCase(d)) {
            int row = Math.max(0, parseInt(params, "y", 1) - 1);
            mEmulator.getKittyScreen().removeTerminalBitmapsInRow(row);
        } else if ("r".equalsIgnoreCase(d)) {
            int startId = parseInt(params, "x", 0);
            int endId = parseInt(params, "y", 0);
            boolean delData = "R".equals(d);
            if (endId >= startId && startId > 0) {
                java.util.ArrayList<Integer> hit = new java.util.ArrayList<>();
                for (int id : mIdToBitmapNum.keySet()) {
                    if (id >= startId && id <= endId) hit.add(id);
                }
                for (int id : hit) {
                    Integer bnum = mIdToBitmapNum.remove(id);
                    mVirtualOrigins.remove(id);
                    if (bnum != null) mEmulator.getKittyScreen().removeTerminalBitmapByNum(bnum);
                    if (delData) {
                        Bitmap old = mImageCache.remove(id);
                        if (old != null) mCacheBytes -= old.getAllocationByteCount();
                    }
                }
            }
        }
    }

    private void reply(int id, int quiet, String msg) {
        if (quiet == 2) return;
        if (quiet == 1 && "OK".equals(msg)) return;
        String resp = id > 0 ? ("\033_Gi=" + id + ";" + msg + "\033\\") : ("\033_G;" + msg + "\033\\");
        mEmulator.sendKittyResponse(resp);
    }

    /** Returns true if codePoint was consumed as a Kitty Unicode placeholder (U+10EEEE) or its diacritic. */
    private void applyPlaceholderCell(int id, int col, int row, boolean hasRow, int rVal, boolean hasCol, int cVal) {
        Integer bnum = mIdToBitmapNum.get(id);
        if (bnum == null) return;
        int[] origin = mVirtualOrigins.get(id);
        if (origin == null || col < origin[0] || row < origin[1]) {
            origin = new int[] { col, row };
            mVirtualOrigins.put(id, origin);
        }
        int bx = hasCol ? cVal : (col - origin[0]);
        int by = hasRow ? rVal : (row - origin[1]);
        mEmulator.getKittyScreen().setKittyPlaceholderCell(col, row, bnum, bx, by);
    }

    boolean handlePlaceholder(int codePoint, int foreColor, int col, int row) {
        if (codePoint == 0x10EEEE) {
            mPhId = foreColor & 0x00FFFFFF;
            mPhCol = col;
            mPhRow = row;
            mPhIdx = 0;
            mPhHasRow = false;
            mPhHasCol = false;
            mLastWasPlaceholder = true;
            applyPlaceholderCell(mPhId, mPhCol, mPhRow, false, 0, false, 0);
            return true;
        }
        if (mLastWasPlaceholder && isKittyDiacritic(codePoint)) {
            Integer v = DIACRITIC_INDEX.get(codePoint);
            if (v != null) {
                if (mPhIdx == 0) { mPhRowVal = v; mPhHasRow = true; }
                else if (mPhIdx == 1) { mPhColVal = v; mPhHasCol = true; }
                else if (mPhIdx == 2) { mPhId = (mPhId & 0x00FFFFFF) | (v << 24); }
                applyPlaceholderCell(mPhId, mPhCol, mPhRow, mPhHasRow, mPhRowVal, mPhHasCol, mPhColVal);
            }
            mPhIdx++;
            return true;
        }
        mLastWasPlaceholder = false;
        return false;
    }


    private static boolean isKittyDiacritic(int cp) {
        if (DIACRITIC_INDEX.containsKey(cp)) return true;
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
