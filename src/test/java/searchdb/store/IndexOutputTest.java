package searchdb.store;

import java.io.IOException;
import java.util.zip.CRC32C;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class IndexOutputTest {

    @Test
    void testWriteIntUsesBigEndian() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeInt(0x01020304);
        out.close();

        byte[] file = out.toByteArray();

        assertEquals(8, file.length);
        assertEquals(0x01, file[0]);
        assertEquals(0x02, file[1]);
        assertEquals(0x03, file[2]);
        assertEquals(0x04, file[3]);
        assertChecksum(file, 4);
    }

    @Test
    void testWriteLongUsesBigEndian() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeLong(0x0102030405060708L);
        out.close();

        byte[] file = out.toByteArray();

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
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeInt(-1);
        out.close();

        byte[] file = out.toByteArray();

        assertEquals((byte) 0xFF, file[0]);
        assertEquals((byte) 0xFF, file[1]);
        assertEquals((byte) 0xFF, file[2]);
        assertEquals((byte) 0xFF, file[3]);
        assertChecksum(file, 4);
    }

    @Test
    void testWriteBytesWritesTheChosenSlice() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeBytes(new byte[] {9, 1, 2, 3, 4}, 1, 3);
        out.close();

        byte[] file = out.toByteArray();

        assertEquals(1, file[0]);
        assertEquals(2, file[1]);
        assertEquals(3, file[2]);
        assertChecksum(file, 3);
    }

    @Test
    void testWriteBytesGrowsPastTheInitialArray() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        byte[] bytes = new byte[40];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) i;
        }
        out.writeBytes(bytes, 0, bytes.length);
        out.close();

        byte[] file = out.toByteArray();

        assertEquals(44, file.length);
        for (int i = 0; i < bytes.length; i++) {
            assertEquals(bytes[i], file[i]);
        }
        assertChecksum(file, bytes.length);
    }

    @Test
    void testEmptyFileIsFourZeroChecksumBytes() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.close();

        assertArrayEquals(new byte[4], out.toByteArray());
    }

    @Test
    void testZeroLengthWriteAddsNoContentBytes() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeBytes(new byte[0], 0, 0);
        out.close();

        assertArrayEquals(new byte[4], out.toByteArray());
    }

    @Test
    void testSecondCloseDoesNotAppendAnotherChecksum() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeInt(1);
        out.close();
        out.close();

        assertEquals(8, out.toByteArray().length);
    }

    @Test
    void testToByteArrayBeforeCloseThrows() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeInt(1);

        IOException ex = assertThrows(IOException.class, out::toByteArray);
        assertEquals("IndexOutput is not closed", ex.getMessage());
    }

    @Test
    void testWriteAfterCloseThrows() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.close();

        IOException ex = assertThrows(
                IOException.class,
                () -> out.writeBytes(new byte[] {1}, 0, 1)
        );
        assertEquals("IndexOutput is closed", ex.getMessage());
    }

    @Test
    void testNullBytesThrows() {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> out.writeBytes(null, 0, 0)
        );
        assertEquals("bytes", ex.getMessage());
    }

    @Test
    void testByteRangePastTheArrayThrows() {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();

        assertThrows(
                IndexOutOfBoundsException.class,
                () -> out.writeBytes(new byte[] {1, 2}, 1, 2)
        );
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
}
