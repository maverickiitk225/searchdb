package searchdb.store;

import java.io.Closeable;
import java.io.IOException;
import java.util.Objects;
import java.util.zip.CRC32C;

// Writer for one new file.
// writeInt and writeLong are built on writeBytes.
// close appends the CRC32C of those bytes as 4 big-endian bytes.
// A subclass stores the bytes.
public abstract class IndexOutput implements Closeable {

    static final int CRC_LENGTH = 4;

    private final CRC32C crc = new CRC32C();
    private final byte[] scratch = new byte[8];
    private boolean closed;

    public final void writeBytes(byte[] bytes, int offset, int length) throws IOException {
        ensureOpen();
        Objects.requireNonNull(bytes, "bytes");
        Objects.checkFromIndexSize(offset, length, bytes.length);

        crc.update(bytes, offset, length);
        writeRaw(bytes, offset, length);
    }

    public final void writeInt(int value) throws IOException {
        scratch[0] = (byte) (value >>> 24);
        scratch[1] = (byte) (value >>> 16);
        scratch[2] = (byte) (value >>> 8);
        scratch[3] = (byte) value;
        writeBytes(scratch, 0, 4);
    }

    public final void writeLong(long value) throws IOException {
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
    public final void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        int value = (int) crc.getValue();
        scratch[0] = (byte) (value >>> 24);
        scratch[1] = (byte) (value >>> 16);
        scratch[2] = (byte) (value >>> 8);
        scratch[3] = (byte) value;
        IOException failure = null;
        try {
            writeRaw(scratch, 0, CRC_LENGTH);
        } catch (IOException ex) {
            failure = ex;
        }
        try {
            closeStore();
        } catch (IOException ex) {
            if (failure == null) {
                failure = ex;
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    protected abstract void writeRaw(byte[] bytes, int offset, int length) throws IOException;

    protected void closeStore() throws IOException {
    }

    protected final boolean isClosed() {
        return closed;
    }

    private void ensureOpen() throws IOException {
        if (closed) {
            throw new IOException("IndexOutput is closed");
        }
    }
}
