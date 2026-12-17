package searchdb.codec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import searchdb.store.FSDirectory;
import searchdb.store.IndexInput;
import searchdb.store.IndexOutput;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class CodecHeaderTest {

    @TempDir
    Path folder;

    @Test
    void testReadReturnsTheSegmentId() throws IOException {
        writeHeader("terms", 7L);

        try (FSDirectory directory = new FSDirectory(folder);
                IndexInput in = directory.openInput("header")) {
            assertEquals(7L, CodecHeader.read(in, "terms"));
            assertEquals(25L, in.position());
            assertEquals(in.length(), in.position());
        }
    }

    @Test
    void testMagicIsBigEndianSdb1() throws IOException {
        writeHeader("terms", 7L);

        byte[] file = Files.readAllBytes(folder.resolve("header"));
        assertEquals(0x53, file[0]);
        assertEquals(0x44, file[1]);
        assertEquals(0x42, file[2]);
        assertEquals(0x31, file[3]);
        assertEquals(0x53444231, CodecHeader.MAGIC);
        assertEquals(1, CodecHeader.VERSION);
    }

    @Test
    void testZeroSegmentIdRoundTrips() throws IOException {
        assertSegmentIdRoundTrips(0L);
    }

    @Test
    void testNegativeSegmentIdRoundTrips() throws IOException {
        assertSegmentIdRoundTrips(-1L);
    }

    @Test
    void testMaxSegmentIdRoundTrips() throws IOException {
        assertSegmentIdRoundTrips(Long.MAX_VALUE);
    }

    @Test
    void testPostingsHeaderIs28Bytes() throws IOException {
        writeHeader("postings", 3L);

        try (FSDirectory directory = new FSDirectory(folder);
                IndexInput in = directory.openInput("header")) {
            assertEquals(3L, CodecHeader.read(in, "postings"));
            assertEquals(28L, in.position());
        }
    }

    @Test
    void testEmptyFormatThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("header");
            try {
                IllegalArgumentException ex = assertThrows(
                        IllegalArgumentException.class,
                        () -> CodecHeader.write(out, "", 1L)
                );
                assertEquals("format cannot be empty", ex.getMessage());
            } finally {
                out.close();
            }
        }
    }

    @Test
    void testNullFormatThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            try (IndexOutput out = directory.createOutput("header")) {
                NullPointerException ex = assertThrows(
                        NullPointerException.class,
                        () -> CodecHeader.write(out, null, 1L)
                );
                assertEquals("format", ex.getMessage());
            }
            try (IndexInput in = directory.openInput("header")) {
                NullPointerException ex = assertThrows(
                        NullPointerException.class,
                        () -> CodecHeader.read(in, null)
                );
                assertEquals("format", ex.getMessage());
            }
        }
    }

    @Test
    void testNullOutputThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> CodecHeader.write(null, "terms", 1L)
        );
        assertEquals("out", ex.getMessage());
    }

    @Test
    void testNullInputThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> CodecHeader.read(null, "terms")
        );
        assertEquals("in", ex.getMessage());
    }

    @Test
    void testEmptyFormatOnReadThrows() throws IOException {
        writeHeader("terms", 1L);

        try (FSDirectory directory = new FSDirectory(folder);
                IndexInput in = directory.openInput("header")) {
            IllegalArgumentException ex = assertThrows(
                    IllegalArgumentException.class,
                    () -> CodecHeader.read(in, "")
            );
            assertEquals("format cannot be empty", ex.getMessage());
        }
    }

    @Test
    void testBadMagicThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            try (IndexOutput out = directory.createOutput("header")) {
                out.writeInt(0);
            }
            try (IndexInput in = directory.openInput("header")) {
                IOException ex = assertThrows(
                        IOException.class,
                        () -> CodecHeader.read(in, "terms")
                );
                assertEquals("bad magic", ex.getMessage());
            }
        }
    }

    @Test
    void testFormatMismatchThrows() throws IOException {
        writeHeader("postings", 1L);

        try (FSDirectory directory = new FSDirectory(folder);
                IndexInput in = directory.openInput("header")) {
            IOException ex = assertThrows(
                    IOException.class,
                    () -> CodecHeader.read(in, "terms")
            );
            assertEquals("format mismatch", ex.getMessage());
        }
    }

    @Test
    void testUnsupportedVersionThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            try (IndexOutput out = directory.createOutput("header")) {
                out.writeInt(CodecHeader.MAGIC);
                byte[] name = "terms".getBytes(StandardCharsets.UTF_8);
                out.writeInt(name.length);
                out.writeBytes(name, 0, name.length);
                out.writeInt(2);
                out.writeLong(1L);
            }
            try (IndexInput in = directory.openInput("header")) {
                IOException ex = assertThrows(
                        IOException.class,
                        () -> CodecHeader.read(in, "terms")
                );
                assertEquals("unsupported version: 2", ex.getMessage());
            }
        }
    }

    @Test
    void testFlippedByteFailsTheChecksum() throws IOException {
        writeHeader("terms", 7L);
        Path path = folder.resolve("header");
        byte[] file = Files.readAllBytes(path);
        file[4] = (byte) (file[4] ^ 0xFF);
        Files.write(path, file);

        try (FSDirectory directory = new FSDirectory(folder)) {
            IOException ex = assertThrows(
                    IOException.class,
                    () -> directory.openInput("header")
            );
            assertEquals("checksum mismatch", ex.getMessage());
        }
    }

    private void assertSegmentIdRoundTrips(long segmentId) throws IOException {
        writeHeader("terms", segmentId);
        try (FSDirectory directory = new FSDirectory(folder);
                IndexInput in = directory.openInput("header")) {
            assertEquals(segmentId, CodecHeader.read(in, "terms"));
        }
    }

    private void writeHeader(String format, long segmentId) throws IOException {
        try (FSDirectory directory = new FSDirectory(folder);
                IndexOutput out = directory.createOutput("header")) {
            CodecHeader.write(out, format, segmentId);
        }
    }
}
