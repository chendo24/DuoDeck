package nl.duodeck;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.zip.CRC32;
import static nl.duodeck.Net.*;

/** Large and irregular reads without an account, a ROM or a test server. */
final class StreamChecks {
    private static final int SIZE = 12 * 1024 * 1024 + 97;
    private static final String NAME = "probe.gba";
    final Checks t;
    StreamChecks(Checks t) { this.t = t; }

    private static final class Pattern extends InputStream {
        final Set<byte[]> buffers = Collections.newSetFromMap(new IdentityHashMap<>());
        final CRC32 crc = new CRC32();
        final int length, step;
        int offset;
        Pattern(int n, int step) { length = n; this.step = step; }
        @Override public int read(byte[] b, int start, int count) {
            if (count == 0) return 0;
            if (offset >= length) return -1;
            if (buffers.size() < 12) buffers.add(b);
            int n = Math.min(Math.min(step, count), length - offset);
            for (int i = 0; i < n; i++)
                b[start+i] = (byte)((offset + i) * 73 + ((offset + i) >>> 15));
            crc.update(b, start, n);
            offset += n;
            return n;
        }
        @Override public int read() {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
        }
        Reply reply(long declared) { return new Reply(200, null, null, declared, this); }
    }

    private static class Sink extends OutputStream {
        final CRC32 crc = new CRC32();
        int received;
        @Override public void write(int v) { crc.update(v); received++; }
        @Override public void write(byte[] b, int pos, int n) throws IOException {
            crc.update(b, pos, n);
            received += n;
        }
    }

    void run() throws Exception {
        for (int step : new int[]{524288, 66341, 4093}) {
            Pattern p = new Pattern(SIZE, step);
            Sink sink = new Sink();
            long expected = step == 524288 ? SIZE : -1;
            int[] percent = {-1};
            Files.copy(p.reply(expected), expected, sink, n -> {
                if (n < percent[0] || n < 0 || n > 100) throw new AssertionError("progress order");
                percent[0] = n;
            }, NAME);
            t.ok(sink.received == SIZE && sink.crc.getValue() == p.crc.getValue()
                    && percent[0] == (expected > 0 ? 100 : -1), "complete stream, CRC and progress, read step " + step);
            // Six data buffers plus the buffered input used for the header.
            t.ok(p.buffers.size() <= 7, "bounded read buffers " + p.buffers.size() + " for " + SIZE + " bytes");
        }
        t.rejected("reject early end if only the response promised the total",
                () -> Files.copy(new Pattern(300, 127).reply(400), -1, new Sink(), p -> {}, NAME));
        t.rejected("an advertised response length cannot bypass an unknown-size cap",
                () -> Files.copy(new Pattern(400, 127).reply(400), -1, 200, new Sink(), p -> {}, NAME));
        t.rejected("reject a short final chunk in a large response",
                () -> Files.copy(new Pattern(SIZE-2, 17077).reply(SIZE), SIZE, new Sink(), p -> {}, NAME));
        t.rejected("SD card write error reaches the caller even when the pipe is full", () -> {
            Sink broken = new Sink() {
                @Override public void write(byte[] b, int pos, int n) throws IOException {
                    throw new IOException("test sink is full");
                }
            };
            Files.copy(new Pattern(SIZE, 6421).reply(SIZE), SIZE, broken, p -> {}, NAME);
        });
        AtomicBoolean finalFlush = new AtomicBoolean();
        AtomicBoolean finished = new AtomicBoolean();
        Sink busy = new Sink() {
            @Override public void write(byte[] b, int pos, int n) throws IOException {
                finalFlush.set(true);
                try { Thread.sleep(5000); }
                catch (InterruptedException stopped) { throw new InterruptedIOException(); }
                finally { finished.set(true); }
            }
        };
        long start = SystemClock.elapsedRealtime();
        t.rejected("cancel while draining the last unknown-size block", () ->
                Files.copy(new Pattern(18003, 553).reply(-1), -1, busy, new Files.Progress() {
                    public void update(int n) {}
                    public void check() throws Exception {
                        if (finalFlush.get()) throw new InterruptedIOException();
                    }
                }, NAME));
        t.ok(finished.get() && SystemClock.elapsedRealtime()-start < 3500, "last SD writer stopped before returning");
    }

    void storage(ContentResolver cr, Uri tree) throws Exception {
        String name = "test-" + UUID.randomUUID() + ".gba";
        Pattern p = new Pattern(SIZE, 10393);
        Uri saved = Files.saveAs(cr, tree, name, -1, p.reply(-1), n -> {});
        try (InputStream stream = cr.openInputStream(saved)) {
            CRC32 crc = new CRC32();
            byte[] b = new byte[96 * 1024];
            int total = 0;
            for (int n; (n = stream.read(b)) != -1; ) {
                crc.update(b, 0, n);
                total += n;
            }
            t.ok(total == SIZE && crc.getValue() == p.crc.getValue(), "SAF real readback of 12 MiB and 97 bytes");
        } finally {
            DocumentsContract.deleteDocument(cr, saved);
        }
        for (String invalid : Arrays.asList("../" + name, "." + name, name + ".apk", name + ".cmd")) {
            t.rejected("unsafe target rejected before creating a document", () -> Files.saveAs(cr, tree, invalid,
                    4, Checks.bytes("TEST"), new Files.Progress() {
                        public void update(int n) {}
                        public void prepare(Uri u, String filename) { throw new AssertionError("unexpected write"); }
                    }));
        }
    }
}
