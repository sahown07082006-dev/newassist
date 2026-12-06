package dev.minimalide.compat.jdt;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public final class InputStreamCompat {

    private InputStreamCompat() {}

    private static final int CHUNK = 8192;

    public static byte[] readAllBytes(InputStream input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(CHUNK, input.available()));
        byte[] buffer = new byte[CHUNK];
        int read;
        while ((read = input.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    public static byte[] readNBytes(InputStream input, int length) throws IOException {
        if (length < 0) throw new IllegalArgumentException("length < 0: " + length);
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(16, Math.min(length, CHUNK)));
        byte[] buffer = new byte[Math.min(length, CHUNK)];
        int remaining = length;
        while (remaining > 0) {
            int read = input.read(buffer, 0, Math.min(remaining, buffer.length));
            if (read == -1) break;
            out.write(buffer, 0, read);
            remaining -= read;
        }
        return out.toByteArray();
    }

    public static int readNBytes(InputStream input, byte[] buffer, int offset, int length) throws IOException {
        checkBounds(buffer.length, offset, length);
        int total = 0;
        while (total < length) {
            int read = input.read(buffer, offset + total, length - total);
            if (read == -1) break;
            total += read;
        }
        return total;
    }

    public static long transferTo(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[CHUNK];
        long transferred = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
            transferred += read;
        }
        return transferred;
    }

    public static InputStream nullInputStream() {
        return new InputStream() {
            private volatile boolean closed;

            @Override
            public int read() throws IOException {
                ensureOpen(closed);
                return -1;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                checkBounds(buffer.length, offset, length);
                ensureOpen(closed);
                return length == 0 ? 0 : -1;
            }

            @Override
            public int available() throws IOException {
                ensureOpen(closed);
                return 0;
            }

            @Override
            public long skip(long count) throws IOException {
                ensureOpen(closed);
                return 0L;
            }

            @Override
            public void close() {
                closed = true;
            }
        };
    }

    public static OutputStream nullOutputStream() {
        return new OutputStream() {
            private volatile boolean closed;

            @Override
            public void write(int b) throws IOException {
                ensureOpen(closed);
            }

            @Override
            public void write(byte[] buffer, int offset, int length) throws IOException {
                checkBounds(buffer.length, offset, length);
                ensureOpen(closed);
            }

            @Override
            public void close() {
                closed = true;
            }
        };
    }

    private static void ensureOpen(boolean closed) throws IOException {
        if (closed) throw new IOException("Stream closed");
    }

    private static void checkBounds(int size, int offset, int length) {
        if (offset < 0 || length < 0 || length > size - offset) {
            throw new IndexOutOfBoundsException("offset " + offset + ", length " + length + ", size " + size);
        }
    }
}