package searchdb.store;

import java.io.IOException;
import java.util.Objects;
import java.util.zip.CRC32C;

// IndexInput that reads a file kept in a byte array.
public final class ByteArrayIndexInput extends IndexInput {

    private final byte[] file;

    public ByteArrayIndexInput(byte[] file) throws IOException {
        byte[] copy = Objects.requireNonNull(file, "file").clone();
        if (copy.length < IndexOutput.CRC_LENGTH) {
            throw new IOException("file is missing a checksum");
        }
        CRC32C crc = new CRC32C();
        int contentLength = copy.length - IndexOutput.CRC_LENGTH;
        crc.update(copy, 0, contentLength);
        requireChecksum((int) crc.getValue(), copy, contentLength);

        this.file = copy;
        setFileLength(copy.length);
    }

    @Override
    protected void readAt(long position, byte[] bytes, int offset, int length) {
        System.arraycopy(file, (int) position, bytes, offset, length);
    }
}
