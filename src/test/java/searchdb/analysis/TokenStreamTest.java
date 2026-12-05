package searchdb.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class TokenStreamTest {

    @Test
    void testAttributesReturnsTheGivenInstance() {
        TokenAttributes attributes = new TokenAttributes();
        TokenStream stream = new EmptyTokenStream(attributes);

        attributes.setTerm("hi");

        assertSame(attributes, stream.attributes());
        assertEquals("hi", stream.attributes().term().get().utf8ToString());
    }

    @Test
    void testCloseLeavesAttributesUntouched() {
        TokenAttributes attributes = new TokenAttributes();
        TokenStream stream = new EmptyTokenStream(attributes);

        attributes.setTerm("hi");
        attributes.setPositionIncrement(3);
        attributes.setOffsets(1, 4);

        stream.close();
        stream.close();

        assertEquals("hi", stream.attributes().term().get().utf8ToString());
        assertEquals(3, stream.attributes().positionIncrement());
        assertEquals(1, stream.attributes().startOffset());
        assertEquals(4, stream.attributes().endOffset());
        assertFalse(stream.incrementToken());
    }

    @Test
    void testNullAttributesThrows() {
        assertThrows(NullPointerException.class, () -> new EmptyTokenStream(null));
    }

    private static final class EmptyTokenStream extends TokenStream {

        private EmptyTokenStream(TokenAttributes attributes) {
            super(attributes);
        }

        @Override
        public boolean incrementToken() {
            return false;
        }
    }
}
