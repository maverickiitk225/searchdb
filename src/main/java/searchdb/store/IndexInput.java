package searchdb.store;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.util.Objects;
import java.util.zip.CRC32C;

// Reader for one finished file.
// The last 4 bytes are the CRC32C of the bytes before them.
// finishOpen checks that checksum before any read.
// A subclass supplies the bytes.
public abstract class IndexInput implements Closeable {

    private static final int CHECK_BUFFER = 8192;

    private long contentLength;
    private long pos;
    private final byte[] scratch = new byte[8];
    private boolean closed;

    protected IndexInput() {
    }

    protected final void finishOpen(long fileLength) throws IOException {
        setFileLength(fileLength);
        checkChecksum();
    }

    protected final void setFileLength(long fileLength) throws IOException {
        if (fileLength < IndexOutput.CRC_LENGTH) {
            throw new IOException("file is missing a checksum");
        }
        contentLength = fileLength - IndexOutput.CRC_LENGTH;
    }

    public final long length() throws IOException {
        ensureOpen();
        return contentLength;
    }

    public final long position() throws IOException {
        ensureOpen();
        return pos;
    }

    public final void seek(long position) throws IOException {
        ensureOpen();
        if (position < 0) {
            throw new IllegalArgumentException("position cannot be negative");
        }
        if (position > contentLength) {
            throw new EOFException("seek past end");
        }
        pos = position;
    }

    public final void readBytes(byte[] bytes, int offset, int length) throws IOException {
        ensureOpen();
        Objects.requireNonNull(bytes, "bytes");
        Objects.checkFromIndexSize(offset, length, bytes.length);
        if ((long) length > contentLength - pos) {
            throw new EOFException("read past end");
        }

        readAt(pos, bytes, offset, length);
        pos += length;
    }

    public final int readInt() throws IOException {
        readBytes(scratch, 0, 4);
        return ((scratch[0] & 0xFF) << 24)
                | ((scratch[1] & 0xFF) << 16)
                | ((scratch[2] & 0xFF) << 8)
                | (scratch[3] & 0xFF);
    }

    public final long readLong() throws IOException {
        readBytes(scratch, 0, 8);
        return ((scratch[0] & 0xFFL) << 56)
                | ((scratch[1] & 0xFFL) << 48)
                | ((scratch[2] & 0xFFL) << 40)
                | ((scratch[3] & 0xFFL) << 32)
                | ((scratch[4] & 0xFFL) << 24)
                | ((scratch[5] & 0xFFL) << 16)
                | ((scratch[6] & 0xFFL) << 8)
                | (scratch[7] & 0xFFL);
    }

    @Override
    public final void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        closeStore();
    }

    protected abstract void readAt(long position, byte[] bytes, int offset, int length)
            throws IOException;

    protected void closeStore() throws IOException {
    }

    private void checkChecksum() throws IOException {
        CRC32C crc = new CRC32C();
        byte[] buf = new byte[CHECK_BUFFER];
        long offset = 0;
        while (offset < contentLength) {
            int n = (int) Math.min(buf.length, contentLength - offset);
            readAt(offset, buf, 0, n);
            crc.update(buf, 0, n);
            offset += n;
        }

        byte[] footer = new byte[IndexOutput.CRC_LENGTH];
        readAt(contentLength, footer, 0, footer.length);
        requireChecksum((int) crc.getValue(), footer, 0);
    }

    static void requireChecksum(int actual, byte[] file, int footerOffset) throws IOException {
        int expected = ((file[footerOffset] & 0xFF) << 24)
                | ((file[footerOffset + 1] & 0xFF) << 16)
                | ((file[footerOffset + 2] & 0xFF) << 8)
                | (file[footerOffset + 3] & 0xFF);
        if (actual != expected) {
            throw new IOException("checksum mismatch");
        }
    }

    private void ensureOpen() throws IOException {
        if (closed) {
            throw new IOException("IndexInput is closed");
        }
    }
}
