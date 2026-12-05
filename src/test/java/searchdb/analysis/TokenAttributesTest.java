package searchdb.analysis;

import searchdb.util.BytesRefBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class TokenAttributesTest {

    @Test
    void testDefaults() {
        TokenAttributes attributes = new TokenAttributes();

        assertEquals(0, attributes.term().get().length);
        assertEquals("", attributes.term().get().utf8ToString());
        assertEquals(1, attributes.positionIncrement());
        assertEquals(0, attributes.startOffset());
        assertEquals(0, attributes.endOffset());
    }

    @Test
    void testSetTermRoundTripsUtf8() {
        TokenAttributes attributes = new TokenAttributes();

        attributes.setTerm("café");

        assertEquals("café", attributes.term().get().utf8ToString());
        assertEquals(5, attributes.term().get().length);
    }

    @Test
    void testSetTermReplacesThePreviousTerm() {
        TokenAttributes attributes = new TokenAttributes();

        attributes.setTerm("hello");
        attributes.setTerm("a");

        assertEquals("a", attributes.term().get().utf8ToString());
        assertEquals(1, attributes.term().get().length);
    }

    @Test
    void testEmptyTermIsValid() {
        TokenAttributes attributes = new TokenAttributes();

        attributes.setTerm("hello");
        attributes.setTerm("");

        assertEquals("", attributes.term().get().utf8ToString());
        assertEquals(0, attributes.term().get().length);
    }

    @Test
    void testSetTermNullThrows() {
        TokenAttributes attributes = new TokenAttributes();

        assertThrows(NullPointerException.class, () -> attributes.setTerm(null));
    }

    @Test
    void testSetPositionIncrement() {
        TokenAttributes attributes = new TokenAttributes();

        attributes.setPositionIncrement(2);

        assertEquals(2, attributes.positionIncrement());
    }

    @Test
    void testZeroPositionIncrementIsStored() {
        TokenAttributes attributes = new TokenAttributes();

        attributes.setPositionIncrement(0);

        assertEquals(0, attributes.positionIncrement());
    }

    @Test
    void testOffsetsRoundTrip() {
        TokenAttributes attributes = new TokenAttributes();

        attributes.setOffsets(2, 5);

        assertEquals(2, attributes.startOffset());
        assertEquals(5, attributes.endOffset());
    }

    @Test
    void testZeroWidthOffsetsAreStored() {
        TokenAttributes attributes = new TokenAttributes();

        attributes.setOffsets(5, 5);

        assertEquals(5, attributes.startOffset());
        assertEquals(5, attributes.endOffset());
    }

    @Test
    void testClearResetsTermPositionAndOffsets() {
        TokenAttributes attributes = new TokenAttributes();

        attributes.setTerm("hello");
        attributes.setPositionIncrement(4);
        attributes.setOffsets(2, 9);

        attributes.clear();

        assertEquals("", attributes.term().get().utf8ToString());
        assertEquals(0, attributes.term().get().length);
        assertEquals(1, attributes.positionIncrement());
        assertEquals(0, attributes.startOffset());
        assertEquals(0, attributes.endOffset());
    }

    @Test
    void testTermBuilderStaysTheSameInstance() {
        TokenAttributes attributes = new TokenAttributes();
        BytesRefBuilder term = attributes.term();

        attributes.setTerm("hello");
        attributes.clear();

        assertSame(term, attributes.term());
        assertSame(term.get(), attributes.term().get());
    }
}
