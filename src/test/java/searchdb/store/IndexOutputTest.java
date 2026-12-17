package searchdb.store;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32C;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class IndexOutputTest {

    @TempDir
    Path folder;

    @Test
    void testWriteIntUsesBigEndian() throws IOException {
        byte[] file = write("terms", out -> out.writeInt(0x01020304));

        assertEquals(8, file.length);
        assertEquals(0x01, file[0]);
        assertEquals(0x02, file[1]);
        assertEquals(0x03, file[2]);
        assertEquals(0x04, file[3]);
        assertChecksum(file, 4);
    }

    @Test
    void testWriteLongUsesBigEndian() throws IOException {
        byte[] file = write("terms", out -> out.writeLong(0x0102030405060708L));

        assertEquals(12, file.length);
        assertEquals(0x01, file[0]);
        assertEquals(0x02, file[1]);
        assertEquals(0x03, file[2]);
        assertEquals(0x04, file[3]);
        assertEquals(0x05, file[4]);
        assertEquals(0x06, file[5]);
        assertEquals(0x07, file[6]);
        assertEquals(0x08, file[7]);
        assertChecksum(file, 8);
    }

    @Test
    void testWriteNegativeIntIsAllOnes() throws IOException {
        byte[] file = write("terms", out -> out.writeInt(-1));

        assertEquals((byte) 0xFF, file[0]);
        assertEquals((byte) 0xFF, file[1]);
        assertEquals((byte) 0xFF, file[2]);
        assertEquals((byte) 0xFF, file[3]);
        assertChecksum(file, 4);
    }

    @Test
    void testWriteBytesWritesTheChosenSlice() throws IOException {
        byte[] file = write("terms", out -> out.writeBytes(new byte[] {9, 1, 2, 3, 4}, 1, 3));

        assertEquals(1, file[0]);
        assertEquals(2, file[1]);
        assertEquals(3, file[2]);
        assertChecksum(file, 3);
    }

    @Test
    void testWriteBytesRoundTripsFortyBytes() throws IOException {
        byte[] bytes = new byte[40];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) i;
        }
        byte[] file = write("terms", out -> out.writeBytes(bytes, 0, bytes.length));

        assertEquals(44, file.length);
        for (int i = 0; i < bytes.length; i++) {
            assertEquals(bytes[i], file[i]);
        }
        assertChecksum(file, bytes.length);
    }

    @Test
    void testEmptyFileIsFourZeroChecksumBytes() throws IOException {
        byte[] file = write("terms", out -> {
        });

        assertArrayEquals(new byte[4], file);
    }

    @Test
    void testZeroLengthWriteAddsNoContentBytes() throws IOException {
        byte[] file = write("terms", out -> out.writeBytes(new byte[0], 0, 0));

        assertArrayEquals(new byte[4], file);
    }

    @Test
    void testSecondCloseDoesNotAppendAnotherChecksum() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            out.writeInt(1);
            out.close();
            out.close();
        }

        assertEquals(8, Files.readAllBytes(folder.resolve("terms")).length);
    }

    @Test
    void testWriteAfterCloseThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            out.close();

            IOException ex = assertThrows(
                    IOException.class,
                    () -> out.writeBytes(new byte[] {1}, 0, 1)
            );
            assertEquals("IndexOutput is closed", ex.getMessage());
        }
    }

    @Test
    void testNullBytesThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            try {
                NullPointerException ex = assertThrows(
                        NullPointerException.class,
                        () -> out.writeBytes(null, 0, 0)
                );
                assertEquals("bytes", ex.getMessage());
            } finally {
                out.close();
            }
        }
    }

    @Test
    void testByteRangePastTheArrayThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            try {
                assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> out.writeBytes(new byte[] {1, 2}, 1, 2)
                );
            } finally {
                out.close();
            }
        }
    }

    private byte[] write(String name, Write write) throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput(name);
            write.accept(out);
            out.close();
        }
        return Files.readAllBytes(folder.resolve(name));
    }

    private static void assertChecksum(byte[] file, int contentLength) {
        CRC32C crc = new CRC32C();
        crc.update(file, 0, contentLength);
        long value = crc.getValue();

        assertEquals((byte) (value >>> 24), file[contentLength]);
        assertEquals((byte) (value >>> 16), file[contentLength + 1]);
        assertEquals((byte) (value >>> 8), file[contentLength + 2]);
        assertEquals((byte) value, file[contentLength + 3]);
    }

    private interface Write {
        void accept(IndexOutput out) throws IOException;
    }
}
