package searchdb.store;

import java.io.Closeable;
import java.io.IOException;
import java.util.Arrays;
import java.util.Objects;
import java.util.zip.CRC32C;

// Writes one file into a byte array.
// close appends the CRC32C of those bytes as 4 big-endian bytes.
public class IndexOutput implements Closeable {

    private static final int INITIAL_CAPACITY = 16;
    static final int CRC_LENGTH = 4;

    private byte[] buf = new byte[INITIAL_CAPACITY];
    private int size;
    private final CRC32C crc = new CRC32C();
    private final byte[] scratch = new byte[8];
    private boolean closed;

    public void writeBytes(byte[] bytes, int offset, int length) throws IOException {
        ensureOpen();
        Objects.requireNonNull(bytes, "bytes");
        Objects.checkFromIndexSize(offset, length, bytes.length);

        crc.update(bytes, offset, length);
        append(bytes, offset, length);
    }

    public void writeInt(int value) throws IOException {
        scratch[0] = (byte) (value >>> 24);
        scratch[1] = (byte) (value >>> 16);
        scratch[2] = (byte) (value >>> 8);
        scratch[3] = (byte) value;
        writeBytes(scratch, 0, 4);
    }

    public void writeLong(long value) throws IOException {
        scratch[0] = (byte) (value >>> 56);
        scratch[1] = (byte) (value >>> 48);
        scratch[2] = (byte) (value >>> 40);
        scratch[3] = (byte) (value >>> 32);
        scratch[4] = (byte) (value >>> 24);
        scratch[5] = (byte) (value >>> 16);
        scratch[6] = (byte) (value >>> 8);
        scratch[7] = (byte) value;
        writeBytes(scratch, 0, 8);
    }

    // The checksum covers the bytes passed to writeBytes. It does not cover itself.
    @Override
    public void close() throws IOException {
        if (closed) {
            return;
        }
        int value = (int) crc.getValue();
        scratch[0] = (byte) (value >>> 24);
        scratch[1] = (byte) (value >>> 16);
        scratch[2] = (byte) (value >>> 8);
        scratch[3] = (byte) value;
        append(scratch, 0, CRC_LENGTH);
        closed = true;
    }

    public byte[] toByteArray() throws IOException {
        if (!closed) {
            throw new IOException("IndexOutput is not closed");
        }
        return Arrays.copyOf(buf, size);
    }

    private void append(byte[] bytes, int offset, int length) throws IOException {
        int end;
        try {
            end = Math.addExact(size, length);
        } catch (ArithmeticException ex) {
            throw new IOException("file is too large");
        }

        if (end > buf.length) {
            int cap = buf.length;
            while (cap < end) {
                if (cap > Integer.MAX_VALUE / 2) {
                    cap = end;
                    break;
                }
                cap *= 2;
            }
            buf = Arrays.copyOf(buf, cap);
        }

        System.arraycopy(bytes, offset, buf, size, length);
        size = end;
    }

    private void ensureOpen() throws IOException {
        if (closed) {
            throw new IOException("IndexOutput is closed");
        }
    }
}
