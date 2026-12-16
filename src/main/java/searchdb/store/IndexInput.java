package searchdb.store;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.util.Objects;
import java.util.zip.CRC32C;

// Reads one file from a byte array.
// The last 4 bytes are the CRC32C of the bytes before them.
// The constructor checks that checksum before any read.
public class IndexInput implements Closeable {

    private final byte[] file;
    private final int contentLength;
    private int pos;
    private final byte[] scratch = new byte[8];
    private boolean closed;

    public IndexInput(byte[] file) throws IOException {
        Objects.requireNonNull(file, "file");
        if (file.length < IndexOutput.CRC_LENGTH) {
            throw new IOException("file is missing a checksum");
        }

        this.file = file.clone();
        this.contentLength = this.file.length - IndexOutput.CRC_LENGTH;
        checkChecksum();
    }

    public long length() throws IOException {
        ensureOpen();
        return contentLength;
    }

    public long position() throws IOException {
        ensureOpen();
        return pos;
    }

    public void seek(long position) throws IOException {
        ensureOpen();
        if (position < 0) {
            throw new IllegalArgumentException("position cannot be negative");
        }
        if (position > contentLength) {
            throw new EOFException("seek past end");
        }
        pos = (int) position;
    }

    public void readBytes(byte[] bytes, int offset, int length) throws IOException {
        ensureOpen();
        Objects.requireNonNull(bytes, "bytes");
        Objects.checkFromIndexSize(offset, length, bytes.length);
        if (length > contentLength - pos) {
            throw new EOFException("read past end");
        }

        System.arraycopy(file, pos, bytes, offset, length);
        pos += length;
    }

    public int readInt() throws IOException {
        readBytes(scratch, 0, 4);
        return ((scratch[0] & 0xFF) << 24)
                | ((scratch[1] & 0xFF) << 16)
                | ((scratch[2] & 0xFF) << 8)
                | (scratch[3] & 0xFF);
    }

    public long readLong() throws IOException {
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
    public void close() {
        closed = true;
    }

    private void checkChecksum() throws IOException {
        CRC32C crc = new CRC32C();
        crc.update(file, 0, contentLength);

        int expected = ((file[contentLength] & 0xFF) << 24)
                | ((file[contentLength + 1] & 0xFF) << 16)
                | ((file[contentLength + 2] & 0xFF) << 8)
                | (file[contentLength + 3] & 0xFF);
        int actual = (int) crc.getValue();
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
