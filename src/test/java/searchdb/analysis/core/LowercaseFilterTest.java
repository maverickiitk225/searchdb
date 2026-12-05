package searchdb.analysis.core;

import searchdb.analysis.TokenAttributes;
import searchdb.analysis.TokenStream;
import searchdb.util.BytesRef;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class LowercaseFilterTest {

    private static String termText(TokenStream stream) {
        return stream.attributes().term().get().utf8ToString();
    }

    @Test
    void testLowercasesAsciiLetters() {
        LowercaseFilter filter = new LowercaseFilter(new KeywordTokenizer("HeLLo"));

        assertTrue(filter.incrementToken());
        assertEquals("hello", termText(filter));
        assertFalse(filter.incrementToken());
        assertFalse(filter.incrementToken());
    }

    @Test
    void testLowercasesSingleUppercaseLetter() {
        LowercaseFilter filter = new LowercaseFilter(new KeywordTokenizer("Z"));

        assertTrue(filter.incrementToken());
        assertEquals("z", termText(filter));
        assertFalse(filter.incrementToken());
    }

    @Test
    void testChangesOnlyAsciiUppercaseLetters() {
        LowercaseFilter filter = new LowercaseFilter(new KeywordTokenizer("A@zZ[1"));

        assertTrue(filter.incrementToken());
        assertEquals("a@zz[1", termText(filter));
    }

    @Test
    void testLowercasesEachToken() {
        LowercaseFilter filter = new LowercaseFilter(new WhitespaceTokenizer("A b C"));

        assertTrue(filter.incrementToken());
        assertEquals("a", termText(filter));

        assertTrue(filter.incrementToken());
        assertEquals("b", termText(filter));

        assertTrue(filter.incrementToken());
        assertEquals("c", termText(filter));

        assertFalse(filter.incrementToken());
    }

    @Test
    void testPreservesTokenizerOffsetsAndPosition() {
        LowercaseFilter filter = new LowercaseFilter(new WhitespaceTokenizer("A b C"));

        assertTrue(filter.incrementToken());
        assertEquals(0, filter.attributes().startOffset());
        assertEquals(1, filter.attributes().endOffset());
        assertEquals(1, filter.attributes().positionIncrement());

        assertTrue(filter.incrementToken());
        assertEquals(2, filter.attributes().startOffset());
        assertEquals(3, filter.attributes().endOffset());
        assertEquals(1, filter.attributes().positionIncrement());

        assertTrue(filter.incrementToken());
        assertEquals(4, filter.attributes().startOffset());
        assertEquals(5, filter.attributes().endOffset());
        assertEquals(1, filter.attributes().positionIncrement());

        assertFalse(filter.incrementToken());
    }

    @Test
    void testReturnsFalseWhenInputEmitsNothing() {
        LowercaseFilter filter = new LowercaseFilter(new WhitespaceTokenizer(""));

        assertFalse(filter.incrementToken());
        assertFalse(filter.incrementToken());
    }

    @Test
    void testEmptyTokenStaysEmpty() {
        LowercaseFilter filter = new LowercaseFilter(new KeywordTokenizer(""));

        assertTrue(filter.incrementToken());
        assertEquals("", termText(filter));
        assertEquals(0, filter.attributes().term().get().length);
        assertFalse(filter.incrementToken());
    }

    @Test
    void testLowercasesSliceAndLeavesNeighborBytes() {
        byte[] bytes = {'A', 'A', 'H', 'E', 'L', 'L', 'O', 'Z', 'Z'};
        LowercaseFilter filter = new LowercaseFilter(
                new PreparedTokenStream(bytes, 2, 5, 1, 0, 5));

        assertTrue(filter.incrementToken());

        BytesRef term = filter.attributes().term().get();
        assertEquals(2, term.offset);
        assertEquals(5, term.length);
        assertEquals("hello", term.utf8ToString());
        assertArrayEquals(
                new byte[] {'A', 'A', 'h', 'e', 'l', 'l', 'o', 'Z', 'Z'},
                bytes);
    }

    @Test
    void testLowercasesLastByteOfArray() {
        byte[] bytes = {'A', 'Z'};
        LowercaseFilter filter = new LowercaseFilter(
                new PreparedTokenStream(bytes, 1, 1, 1, 0, 1));

        assertTrue(filter.incrementToken());

        BytesRef term = filter.attributes().term().get();
        assertEquals(1, term.offset);
        assertEquals(1, term.length);
        assertEquals("z", term.utf8ToString());
        assertArrayEquals(new byte[] {'A', 'z'}, bytes);
    }

    @Test
    void testEmptySliceLeavesBytesUnchanged() {
        byte[] bytes = {'A', 'B', 'C'};
        LowercaseFilter filter = new LowercaseFilter(
                new PreparedTokenStream(bytes, 1, 0, 1, 0, 0));

        assertTrue(filter.incrementToken());

        BytesRef term = filter.attributes().term().get();
        assertEquals(1, term.offset);
        assertEquals(0, term.length);
        assertEquals("", term.utf8ToString());
        assertArrayEquals(new byte[] {'A', 'B', 'C'}, bytes);
        assertFalse(filter.incrementToken());
    }

    @Test
    void testNonAsciiLettersKeepTheirBytes() {
        LowercaseFilter filter = new LowercaseFilter(new KeywordTokenizer("ÄBC"));

        assertTrue(filter.incrementToken());
        assertEquals("Äbc", termText(filter));
        assertArrayEquals(
                new byte[] {(byte) 0xC3, (byte) 0x84, 'b', 'c'},
                filter.attributes().term().get().toByteArray());
    }

    @Test
    void testSecondPassStaysLowercase() {
        LowercaseFilter filter = new LowercaseFilter(
                new LowercaseFilter(new KeywordTokenizer("HeLLo!")));

        assertTrue(filter.incrementToken());
        assertEquals("hello!", termText(filter));
        assertFalse(filter.incrementToken());
    }

    @Test
    void testSharesAttributesWithInput() {
        KeywordTokenizer input = new KeywordTokenizer("Hi");
        LowercaseFilter filter = new LowercaseFilter(input);

        assertSame(input.attributes(), filter.attributes());
        assertTrue(filter.incrementToken());
        assertEquals("hi", termText(filter));
        assertEquals("hi", termText(input));
    }

    @Test
    void testKeepsPositionIncrementAndOffsets() {
        byte[] bytes = {'A', 'b', 'C'};
        LowercaseFilter filter = new LowercaseFilter(
                new PreparedTokenStream(bytes, 0, 3, 0, 4, 9));

        assertTrue(filter.incrementToken());
        assertEquals("abc", termText(filter));
        assertEquals(0, filter.attributes().positionIncrement());
        assertEquals(4, filter.attributes().startOffset());
        assertEquals(9, filter.attributes().endOffset());
    }

    @Test
    void testNullInputThrows() {
        assertThrows(NullPointerException.class, () -> new LowercaseFilter(null));
    }

    @Test
    void testCloseClosesInput() {
        CloseTrackingStream input = new CloseTrackingStream();
        LowercaseFilter filter = new LowercaseFilter(input);

        filter.close();

        assertEquals(1, input.closeCount);
    }

    /**
     * One token whose term is a slice of {@code bytes}, so a filter that
     * ignores {@code offset} or walks past {@code length} fails the test.
     */
    private static final class PreparedTokenStream extends TokenStream {

        private final byte[] bytes;
        private final int offset;
        private final int length;
        private final int positionIncrement;
        private final int startOffset;
        private final int endOffset;
        private boolean emitted;

        private PreparedTokenStream(
                byte[] bytes,
                int offset,
                int length,
                int positionIncrement,
                int startOffset,
                int endOffset) {
            super(new TokenAttributes());
            this.bytes = bytes;
            this.offset = offset;
            this.length = length;
            this.positionIncrement = positionIncrement;
            this.startOffset = startOffset;
            this.endOffset = endOffset;
        }

        @Override
        public boolean incrementToken() {
            if (emitted) {
                return false;
            }

            attributes.clear();

            BytesRef term = attributes.term().get();
            term.bytes = bytes;
            term.offset = offset;
            term.length = length;
            attributes.setPositionIncrement(positionIncrement);
            attributes.setOffsets(startOffset, endOffset);

            emitted = true;
            return true;
        }
    }

    private static final class CloseTrackingStream extends TokenStream {

        private int closeCount;

        private CloseTrackingStream() {
            super(new TokenAttributes());
        }

        @Override
        public boolean incrementToken() {
            return false;
        }

        @Override
        public void close() {
            closeCount++;
        }
    }
}
