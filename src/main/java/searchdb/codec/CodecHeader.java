package searchdb.codec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

import searchdb.store.IndexInput;
import searchdb.store.IndexOutput;

// Shared header for every segment file.
// Layout: magic, UTF-8 format name, version, segment id.
// Each format carries its own version. IndexOutput.close appends the CRC32C.
// This class does not.
public final class CodecHeader {

    public static final int MAGIC = 0x53444231;

    private CodecHeader() {
    }

    public static void write(
            IndexOutput out,
            String format,
            int version,
            long segmentId
    ) throws IOException {
        Objects.requireNonNull(out, "out");
        byte[] name = formatBytes(format);
        out.writeInt(MAGIC);
        out.writeInt(name.length);
        out.writeBytes(name, 0, name.length);
        out.writeInt(version);
        out.writeLong(segmentId);
    }

    public static long read(IndexInput in, String format, int expectedVersion)
            throws IOException {
        Objects.requireNonNull(in, "in");
        byte[] expected = formatBytes(format);

        int magic = in.readInt();
        if (magic != MAGIC) {
            throw new IOException("bad magic");
        }

        int length = in.readInt();
        if (length != expected.length) {
            throw new IOException("format mismatch");
        }

        byte[] name = new byte[length];
        if (length > 0) {
            in.readBytes(name, 0, length);
        }
        if (!Arrays.equals(name, expected)) {
            throw new IOException("format mismatch");
        }

        int version = in.readInt();
        if (version != expectedVersion) {
            throw new IOException("unsupported version: " + version);
        }

        return in.readLong();
    }

    private static byte[] formatBytes(String format) {
        Objects.requireNonNull(format, "format");
        if (format.isEmpty()) {
            throw new IllegalArgumentException("format cannot be empty");
        }
        return format.getBytes(StandardCharsets.UTF_8);
    }
}
