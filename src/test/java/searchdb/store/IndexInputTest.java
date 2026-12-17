package searchdb.store;

import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class IndexInputTest {

    @TempDir
    Path folder;

    @Test
    void testReadIntRoundTrip() throws IOException {
        try (IndexInput in = inputWithInt(0x01020304)) {
            assertEquals(4, in.length());
            assertEquals(0x01020304, in.readInt());
            assertEquals(4, in.position());
        }
    }

    @Test
    void testReadLongRoundTrip() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            out.writeLong(0x0102030405060708L);
            out.close();

            try (IndexInput in = directory.openInput("terms")) {
                assertEquals(0x0102030405060708L, in.readLong());
            }
        }
    }

    @Test
    void testReadNegativeIntRoundTrip() throws IOException {
        try (IndexInput in = inputWithInt(-1)) {
            assertEquals(-1, in.readInt());
        }
    }

    @Test
    void testReadBytesRoundTrip() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            out.writeBytes(new byte[] {(byte) 0xFF, 2, 3}, 0, 3);
            out.close();

            try (IndexInput in = directory.openInput("terms")) {
                byte[] got = new byte[3];
                in.readBytes(got, 0, 3);
                assertEquals((byte) 0xFF, got[0]);
                assertEquals(2, got[1]);
                assertEquals(3, got[2]);
            }
        }
    }

    @Test
    void testEmptyFileHasLengthZero() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            directory.createOutput("terms").close();

            try (IndexInput in = directory.openInput("terms")) {
                assertEquals(0, in.length());
                assertEquals(0, in.position());
            }
        }
    }

    @Test
    void testZeroLengthReadAtEnd() throws IOException {
        try (IndexInput in = inputWithInt(1)) {
            in.readInt();

            byte[] got = new byte[1];
            in.readBytes(got, 0, 0);

            assertEquals(0, got[0]);
            assertEquals(4, in.position());
        }
    }

    @Test
    void testSeekReadsTheLastByte() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            out.writeBytes(new byte[] {1, 2, 3}, 0, 3);
            out.close();

            try (IndexInput in = directory.openInput("terms")) {
                in.seek(2);
                byte[] got = new byte[1];
                in.readBytes(got, 0, 1);
                assertEquals(3, got[0]);
                assertEquals(3, in.position());
            }
        }
    }

    @Test
    void testSeekToLength() throws IOException {
        try (IndexInput in = inputWithInt(1)) {
            in.seek(in.length());
            assertEquals(4, in.position());
        }
    }

    @Test
    void testSeekBackRereads() throws IOException {
        try (IndexInput in = inputWithInt(0x01020304)) {
            in.readInt();
            in.seek(0);
            assertEquals(0x01020304, in.readInt());
        }
    }

    @Test
    void testReadPastEndThrowsAndKeepsPosition() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            out.writeBytes(new byte[] {1, 2, 3, 4, 5}, 0, 5);
            out.close();

            try (IndexInput in = directory.openInput("terms")) {
                in.seek(2);
                EOFException ex = assertThrows(EOFException.class, in::readInt);
                assertEquals("read past end", ex.getMessage());
                assertEquals(2, in.position());
            }
        }
    }

    @Test
    void testSeekPastEndThrows() throws IOException {
        try (IndexInput in = inputWithInt(1)) {
            EOFException ex = assertThrows(EOFException.class, () -> in.seek(5));
            assertEquals("seek past end", ex.getMessage());
            assertEquals(0, in.position());
        }
    }

    @Test
    void testSeekNegativeThrows() throws IOException {
        try (IndexInput in = inputWithInt(1)) {
            IllegalArgumentException ex = assertThrows(
                    IllegalArgumentException.class,
                    () -> in.seek(-1)
            );
            assertEquals("position cannot be negative", ex.getMessage());
        }
    }

    @Test
    void testFileShorterThanChecksumThrows() throws IOException {
        Files.write(folder.resolve("terms"), new byte[3]);

        try (FSDirectory directory = new FSDirectory(folder)) {
            IOException ex = assertThrows(IOException.class, () -> directory.openInput("terms"));
            assertEquals("file is missing a checksum", ex.getMessage());
        }
    }

    @Test
    void testChecksumMismatchThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            out.writeInt(1);
            out.close();
        }
        Path file = folder.resolve("terms");
        byte[] bytes = Files.readAllBytes(file);
        bytes[0] = (byte) (bytes[0] + 1);
        Files.write(file, bytes);

        try (FSDirectory directory = new FSDirectory(folder)) {
            IOException ex = assertThrows(IOException.class, () -> directory.openInput("terms"));
            assertEquals("checksum mismatch", ex.getMessage());
        }
    }

    @Test
    void testNullReadBytesThrows() throws IOException {
        try (IndexInput in = inputWithInt(1)) {
            NullPointerException ex = assertThrows(
                    NullPointerException.class,
                    () -> in.readBytes(null, 0, 0)
            );
            assertEquals("bytes", ex.getMessage());
        }
    }

    @Test
    void testReadRangePastTheArrayThrows() throws IOException {
        try (IndexInput in = inputWithInt(1)) {
            assertThrows(
                    IndexOutOfBoundsException.class,
                    () -> in.readBytes(new byte[2], 1, 2)
            );
        }
    }

    @Test
    void testReadAfterCloseThrows() throws IOException {
        IndexInput in = inputWithInt(1);
        in.close();

        IOException ex = assertThrows(IOException.class, in::readInt);
        assertEquals("IndexInput is closed", ex.getMessage());
    }

    private IndexInput inputWithInt(int value) throws IOException {
        FSDirectory directory = new FSDirectory(folder);
        try {
            IndexOutput out = directory.createOutput("terms");
            out.writeInt(value);
            out.close();
            return directory.openInput("terms");
        } finally {
            directory.close();
        }
    }
}
