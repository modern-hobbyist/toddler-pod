package app.toddlerpod;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Chapter markers inside an .m4b/.m4a audiobook. Android 4.2 can't read them, so this walks the
 * MP4 boxes itself. Two formats:
 *  - QuickTime/Apple: a text track the sound track points at (tref/chap); one sample per chapter,
 *    its start time from the sample table and its title in the sample.
 *  - Nero: moov/udta/chpl, a plain list of start times and titles.
 * Reads only box headers and the small tables, never the audio. Anything odd: no chapters.
 */
final class Chapters {

    static final class Chapter {
        final long startMs;
        final String title;
        Chapter(long startMs, String title) { this.startMs = startMs; this.title = title; }
    }

    private static final Map<String, List<Chapter>> cache = new HashMap<>();
    private static final Charset UTF8 = Charset.forName("UTF-8"), UTF16 = Charset.forName("UTF-16");

    private Chapters() {}

    /** Chapters in start order, or an empty list. Cached per file (path + size). */
    static synchronized List<Chapter> of(File f) {
        String n = f.getName().toLowerCase(java.util.Locale.US);
        if (!(n.endsWith(".m4b") || n.endsWith(".m4a") || n.endsWith(".mp4"))) return Collections.emptyList();
        String key = f.getPath() + ":" + f.length();
        List<Chapter> c = cache.get(key);
        if (c == null) {
            try (RandomAccessFile in = new RandomAccessFile(f, "r")) {
                c = read(in);
            } catch (IOException | RuntimeException e) {
                c = Collections.emptyList();
            }
            cache.put(key, c);
        }
        return c;
    }

    // ---- boxes -------------------------------------------------------------------------

    /** A box: where its body starts and ends. */
    private static final class Box {
        final String type; final long body, end;
        Box(String type, long body, long end) { this.type = type; this.body = body; this.end = end; }
    }

    private static List<Box> children(RandomAccessFile in, long start, long end) throws IOException {
        List<Box> out = new ArrayList<>();
        long pos = start;
        while (pos + 8 <= end) {
            in.seek(pos);
            long size = in.readInt() & 0xFFFFFFFFL;
            byte[] t = new byte[4];
            in.readFully(t);
            long header = 8;
            if (size == 1) { size = in.readLong(); header = 16; }
            else if (size == 0) size = end - pos;
            if (size < header || pos + size > end) break; // damaged: stop here
            out.add(new Box(new String(t, "ISO-8859-1"), pos + header, pos + size));
            pos += size;
        }
        return out;
    }

    private static Box child(RandomAccessFile in, Box parent, String type) throws IOException {
        if (parent == null) return null;
        for (Box b : children(in, parent.body, parent.end)) if (b.type.equals(type)) return b;
        return null;
    }

    private static Box path(RandomAccessFile in, Box from, String... types) throws IOException {
        Box b = from;
        for (String t : types) b = child(in, b, t);
        return b;
    }

    private static List<Chapter> read(RandomAccessFile in) throws IOException {
        Box moov = null;
        for (Box b : children(in, 0, in.length())) if (b.type.equals("moov")) moov = b;
        if (moov == null) return Collections.emptyList();

        List<Chapter> qt = quickTime(in, moov);
        if (qt.size() >= 2) return qt;
        List<Chapter> nero = nero(in, path(in, moov, "udta", "chpl"));
        return nero.size() >= 2 ? nero : Collections.<Chapter>emptyList();
    }

    // ---- QuickTime chapter track ----------------------------------------------------------

    private static List<Chapter> quickTime(RandomAccessFile in, Box moov) throws IOException {
        List<Box> traks = new ArrayList<>();
        for (Box b : children(in, moov.body, moov.end)) if (b.type.equals("trak")) traks.add(b);

        // Track ids that a track's tref/chap names as its chapter list.
        List<Integer> chapIds = new ArrayList<>();
        for (Box t : traks) {
            Box chap = path(in, t, "tref", "chap");
            if (chap == null) continue;
            in.seek(chap.body);
            for (long p = chap.body; p + 4 <= chap.end; p += 4) chapIds.add(in.readInt());
        }
        for (Box t : traks) {
            Box tkhd = child(in, t, "tkhd");
            if (tkhd == null) continue;
            in.seek(tkhd.body);
            int version = in.readUnsignedByte();
            in.seek(tkhd.body + (version == 1 ? 20 : 12));
            int id = in.readInt();
            if (!chapIds.contains(id)) continue;
            return textSamples(in, t);
        }
        return Collections.emptyList();
    }

    private static List<Chapter> textSamples(RandomAccessFile in, Box trak) throws IOException {
        Box mdia = child(in, trak, "mdia");
        Box mdhd = child(in, mdia, "mdhd");
        Box stbl = path(in, mdia, "minf", "stbl");
        if (mdhd == null || stbl == null) return Collections.emptyList();

        in.seek(mdhd.body);
        int version = in.readUnsignedByte();
        in.seek(mdhd.body + (version == 1 ? 20 : 12));
        long timescale = in.readInt() & 0xFFFFFFFFL;
        if (timescale == 0) return Collections.emptyList();

        // Start time of every sample, from the time-to-sample runs.
        List<Long> starts = new ArrayList<>();
        Box stts = child(in, stbl, "stts");
        if (stts == null) return Collections.emptyList();
        in.seek(stts.body + 4);
        int runs = in.readInt();
        long t = 0;
        for (int r = 0; r < runs && starts.size() < 10_000; r++) {
            long count = in.readInt() & 0xFFFFFFFFL, delta = in.readInt() & 0xFFFFFFFFL;
            for (long i = 0; i < count && starts.size() < 10_000; i++) { starts.add(t); t += delta; }
        }
        int n = starts.size();

        // Sample sizes.
        Box stsz = child(in, stbl, "stsz");
        if (stsz == null) return Collections.emptyList();
        in.seek(stsz.body + 4);
        int fixed = in.readInt(), sizeCount = in.readInt();
        long[] sizes = new long[n];
        for (int i = 0; i < n; i++) sizes[i] = fixed != 0 ? fixed : (i < sizeCount ? in.readInt() & 0xFFFFFFFFL : 0);

        // Chunk offsets (32 or 64 bit).
        List<Long> chunks = new ArrayList<>();
        Box stco = child(in, stbl, "stco"), co64 = child(in, stbl, "co64");
        Box co = stco != null ? stco : co64;
        if (co == null) return Collections.emptyList();
        in.seek(co.body + 4);
        int chunkCount = in.readInt();
        for (int i = 0; i < chunkCount && i < 10_000; i++) chunks.add(stco != null ? in.readInt() & 0xFFFFFFFFL : in.readLong());

        // Which samples sit in which chunk.
        Box stsc = child(in, stbl, "stsc");
        if (stsc == null) return Collections.emptyList();
        in.seek(stsc.body + 4);
        int entries = in.readInt();
        long[][] map = new long[entries][2];
        for (int i = 0; i < entries; i++) {
            map[i][0] = in.readInt() & 0xFFFFFFFFL; // first chunk (1-based)
            map[i][1] = in.readInt() & 0xFFFFFFFFL; // samples per chunk
            in.readInt();                           // sample description index
        }
        long[] offsets = new long[n];
        int sample = 0;
        for (int c = 0; c < chunks.size() && sample < n; c++) {
            long perChunk = 1;
            for (long[] m : map) if (m[0] <= c + 1) perChunk = m[1];
            long off = chunks.get(c);
            for (long s = 0; s < perChunk && sample < n; s++) { offsets[sample] = off; off += sizes[sample]; sample++; }
        }

        List<Chapter> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String title = "";
            if (sizes[i] >= 2) {
                in.seek(offsets[i]);
                int len = in.readUnsignedShort();
                if (len > 0 && len <= sizes[i] - 2 && len < 1024) {
                    byte[] b = new byte[len];
                    in.readFully(b);
                    boolean utf16 = len >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF;
                    title = new String(b, utf16 ? UTF16 : UTF8).trim();
                }
            }
            out.add(new Chapter(starts.get(i) * 1000 / timescale, title.isEmpty() ? "Chapter " + (i + 1) : title));
        }
        return out;
    }

    // ---- Nero chpl ---------------------------------------------------------------------------

    private static List<Chapter> nero(RandomAccessFile in, Box chpl) throws IOException {
        if (chpl == null) return Collections.emptyList();
        in.seek(chpl.body);
        int version = in.readUnsignedByte();
        in.skipBytes(3);              // flags
        if (version == 1) in.skipBytes(1);
        int count = version == 1 ? in.readInt() : in.readUnsignedByte();
        List<Chapter> out = new ArrayList<>();
        for (int i = 0; i < count && in.getFilePointer() + 9 <= chpl.end; i++) {
            long start100ns = in.readLong();
            int len = in.readUnsignedByte();
            byte[] b = new byte[len];
            in.readFully(b);
            String title = new String(b, UTF8).trim();
            out.add(new Chapter(start100ns / 10_000, title.isEmpty() ? "Chapter " + (i + 1) : title));
        }
        return out;
    }
}
