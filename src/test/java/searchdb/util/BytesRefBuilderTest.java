package searchdb.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class BytesRefBuilderTest {

    @Test
    void testNewBuilderIsEmpty() {
        BytesRefBuilder builder = new BytesRefBuilder();

        assertEquals(0, builder.get().length);
        assertEquals("", builder.get().utf8ToString());
        assertEquals(new BytesRef(), builder.get());
    }

    @Test
    void testGetReturnsTheSameBytesRef() {
        BytesRefBuilder builder = new BytesRefBuilder();

        assertSame(builder.get(), builder.get());
    }

    @Test
    void testAppendByteKeepsOrder() {
        BytesRefBuilder builder = new BytesRefBuilder();

        for (byte value : new byte[] {'h', 'e', 'l', 'l', 'o'}) {
            builder.append(value);
        }

        assertEquals("hello", builder.get().utf8ToString());
    }

    @Test
    void testAppendByteStoresZeroAndHighBit() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.append((byte) 0);
        builder.append((byte) 0xFF);

        assertArrayEquals(new byte[] {0, (byte) 0xFF}, builder.get().toByteArray());
    }

    @Test
    void testAppendSliceKeepsTheChosenRange() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.append(new byte[] {1, 2, 3, 4}, 1, 2);

        assertArrayEquals(new byte[] {2, 3}, builder.get().toByteArray());
    }

    @Test
    void testAppendSliceCopiesBytes() {
        BytesRefBuilder builder = new BytesRefBuilder();
        byte[] source = {1, 2};

        builder.append(source, 0, 2);
        source[0] = 9;

        assertArrayEquals(new byte[] {1, 2}, builder.get().toByteArray());
    }

    @Test
    void testAppendAfterBytesConcatenates() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.append((byte) 'h');
        builder.append(new byte[] {'x', 'i'}, 1, 1);

        assertEquals("hi", builder.get().utf8ToString());
    }

    @Test
    void testAppendEmptySliceKeepsExistingBytes() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.append((byte) 4);
        builder.append(new byte[0], 0, 0);

        assertArrayEquals(new byte[] {4}, builder.get().toByteArray());
    }

    @Test
    void testAppendLastByteOfSource() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.append(new byte[] {1, 2, 3}, 2, 1);

        assertArrayEquals(new byte[] {3}, builder.get().toByteArray());
    }

    @Test
    void testAppendEmptyRangeAtEndOfSource() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.append((byte) 4);
        builder.append(new byte[] {1, 2, 3}, 3, 0);

        assertArrayEquals(new byte[] {4}, builder.get().toByteArray());
    }

    @Test
    void testClearDropsLengthAndTheNextAppendStartsOver() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.append((byte) 1);
        builder.append((byte) 2);
        byte[] bytes = builder.get().bytes;

        builder.clear();

        assertEquals(0, builder.get().length);
        assertSame(bytes, builder.get().bytes);

        builder.append((byte) 4);

        assertArrayEquals(new byte[] {4}, builder.get().toByteArray());
    }

    @Test
    void testGrowDoesNotChangeLength() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.grow(4);

        assertEquals(0, builder.get().length);
        assertTrue(builder.get().bytes.length >= 4);
    }

    @Test
    void testGrowLargerKeepsExistingBytes() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.append((byte) 9);
        builder.grow(8);

        assertTrue(builder.get().bytes.length >= 8);
        assertEquals(1, builder.get().length);
        assertEquals(9, builder.get().byteAt(0));
    }

    @Test
    void testGrowWithinCapacityKeepsTheArray() {
        BytesRefBuilder builder = new BytesRefBuilder();

        builder.append((byte) 1);
        byte[] bytes = builder.get().bytes;

        builder.grow(bytes.length);

        assertSame(bytes, builder.get().bytes);
        assertEquals(1, builder.get().length);
    }

    @Test
    void testBuildersAreIndependent() {
        BytesRefBuilder first = new BytesRefBuilder();
        BytesRefBuilder second = new BytesRefBuilder();

        first.append((byte) 1);
        second.append((byte) 2);

        assertArrayEquals(new byte[] {1}, first.get().toByteArray());
        assertArrayEquals(new byte[] {2}, second.get().toByteArray());
    }

    @Test
    void testAppendNullThrows() {
        BytesRefBuilder builder = new BytesRefBuilder();

        assertThrows(NullPointerException.class, () -> builder.append(null, 0, 0));
    }

    @Test
    void testAppendNegativeOffsetThrows() {
        BytesRefBuilder builder = new BytesRefBuilder();

        assertThrows(
                IndexOutOfBoundsException.class,
                () -> builder.append(new byte[] {1, 2}, -1, 1)
        );
    }

    @Test
    void testAppendNegativeLengthThrows() {
        BytesRefBuilder builder = new BytesRefBuilder();

        assertThrows(
                IndexOutOfBoundsException.class,
                () -> builder.append(new byte[] {1, 2}, 0, -1)
        );
    }

    @Test
    void testAppendRangePastEndThrows() {
        BytesRefBuilder builder = new BytesRefBuilder();

        assertThrows(
                IndexOutOfBoundsException.class,
                () -> builder.append(new byte[] {1, 2, 3}, 2, 2)
        );
    }

    @Test
    void testAppendOffsetPastEndThrows() {
        BytesRefBuilder builder = new BytesRefBuilder();

        assertThrows(
                IndexOutOfBoundsException.class,
                () -> builder.append(new byte[] {1, 2, 3}, 3, 1)
        );
        assertEquals(0, builder.get().length);
    }
}
