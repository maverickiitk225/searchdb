package searchdb.store;

import java.io.EOFException;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class IndexInputTest {

    @Test
    void testReadIntRoundTrip() throws IOException {
        IndexInput in = inputWithInt(0x01020304);

        assertEquals(4, in.length());
        assertEquals(0x01020304, in.readInt());
        assertEquals(4, in.position());
    }

    @Test
    void testReadLongRoundTrip() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeLong(0x0102030405060708L);
        out.close();
        IndexInput in = new ByteArrayIndexInput(out.toByteArray());

        assertEquals(0x0102030405060708L, in.readLong());
    }

    @Test
    void testReadNegativeIntRoundTrip() throws IOException {
        IndexInput in = inputWithInt(-1);

        assertEquals(-1, in.readInt());
    }

    @Test
    void testReadBytesRoundTrip() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeBytes(new byte[] {(byte) 0xFF, 2, 3}, 0, 3);
        out.close();
        IndexInput in = new ByteArrayIndexInput(out.toByteArray());

        byte[] got = new byte[3];
        in.readBytes(got, 0, 3);

        assertEquals((byte) 0xFF, got[0]);
        assertEquals(2, got[1]);
        assertEquals(3, got[2]);
    }

    @Test
    void testEmptyFileHasLengthZero() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.close();
        IndexInput in = new ByteArrayIndexInput(out.toByteArray());

        assertEquals(0, in.length());
        assertEquals(0, in.position());
    }

    @Test
    void testZeroLengthReadAtEnd() throws IOException {
        IndexInput in = inputWithInt(1);
        in.readInt();

        byte[] got = new byte[1];
        in.readBytes(got, 0, 0);

        assertEquals(0, got[0]);
        assertEquals(4, in.position());
    }

    @Test
    void testSeekReadsTheLastByte() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeBytes(new byte[] {1, 2, 3}, 0, 3);
        out.close();
        IndexInput in = new ByteArrayIndexInput(out.toByteArray());

        in.seek(2);
        byte[] got = new byte[1];
        in.readBytes(got, 0, 1);

        assertEquals(3, got[0]);
        assertEquals(3, in.position());
    }

    @Test
    void testSeekToLength() throws IOException {
        IndexInput in = inputWithInt(1);

        in.seek(in.length());

        assertEquals(4, in.position());
    }

    @Test
    void testSeekBackRereads() throws IOException {
        IndexInput in = inputWithInt(0x01020304);
        in.readInt();

        in.seek(0);

        assertEquals(0x01020304, in.readInt());
    }

    @Test
    void testReadPastEndThrowsAndKeepsPosition() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeBytes(new byte[] {1, 2, 3, 4, 5}, 0, 5);
        out.close();
        IndexInput in = new ByteArrayIndexInput(out.toByteArray());
        in.seek(2);

        EOFException ex = assertThrows(EOFException.class, () -> in.readInt());

        assertEquals("read past end", ex.getMessage());
        assertEquals(2, in.position());
    }

    @Test
    void testSeekPastEndThrows() throws IOException {
        IndexInput in = inputWithInt(1);

        EOFException ex = assertThrows(EOFException.class, () -> in.seek(5));

        assertEquals("seek past end", ex.getMessage());
        assertEquals(0, in.position());
    }

    @Test
    void testSeekNegativeThrows() throws IOException {
        IndexInput in = inputWithInt(1);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> in.seek(-1)
        );
        assertEquals("position cannot be negative", ex.getMessage());
    }

    @Test
    void testFileShorterThanChecksumThrows() {
        IOException ex = assertThrows(IOException.class, () -> new ByteArrayIndexInput(new byte[3]));

        assertEquals("file is missing a checksum", ex.getMessage());
    }

    @Test
    void testChecksumMismatchThrows() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeInt(1);
        out.close();
        byte[] file = out.toByteArray();
        file[0] = (byte) (file[0] + 1);

        IOException ex = assertThrows(IOException.class, () -> new ByteArrayIndexInput(file));

        assertEquals("checksum mismatch", ex.getMessage());
    }

    @Test
    void testNullFileThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> new ByteArrayIndexInput(null)
        );
        assertEquals("file", ex.getMessage());
    }

    @Test
    void testNullReadBytesThrows() throws IOException {
        IndexInput in = inputWithInt(1);

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> in.readBytes(null, 0, 0)
        );
        assertEquals("bytes", ex.getMessage());
    }

    @Test
    void testReadRangePastTheArrayThrows() throws IOException {
        IndexInput in = inputWithInt(1);

        assertThrows(
                IndexOutOfBoundsException.class,
                () -> in.readBytes(new byte[2], 1, 2)
        );
    }

    @Test
    void testReadAfterCloseThrows() throws IOException {
        IndexInput in = inputWithInt(1);
        in.close();

        IOException ex = assertThrows(IOException.class, () -> in.readInt());

        assertEquals("IndexInput is closed", ex.getMessage());
    }

    @Test
    void testConstructorCopiesTheArray() throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeBytes(new byte[] {1, 2, 3, 4}, 0, 4);
        out.close();
        byte[] file = out.toByteArray();
        IndexInput in = new ByteArrayIndexInput(file);

        file[0] = 9;
        in.seek(0);
        byte[] got = new byte[1];
        in.readBytes(got, 0, 1);

        assertEquals(1, got[0]);
    }

    private static IndexInput inputWithInt(int value) throws IOException {
        ByteArrayIndexOutput out = new ByteArrayIndexOutput();
        out.writeInt(value);
        out.close();
        return new ByteArrayIndexInput(out.toByteArray());
    }
}
