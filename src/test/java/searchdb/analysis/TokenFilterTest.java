package searchdb.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class TokenFilterTest {

    @Test
    void testSharesAttributesWithTheInput() {
        TokenAttributes attributes = new TokenAttributes();
        EmptyTokenStream input = new EmptyTokenStream(attributes);
        PassThroughFilter filter = new PassThroughFilter(input);

        assertSame(attributes, filter.attributes());
        assertSame(input.attributes(), filter.attributes());
    }

    @Test
    void testCloseClosesTheInput() {
        CloseTrackingStream input = new CloseTrackingStream();
        PassThroughFilter filter = new PassThroughFilter(input);

        filter.close();

        assertEquals(1, input.closeCount);
    }

    @Test
    void testNullInputThrows() {
        assertThrows(NullPointerException.class, () -> new PassThroughFilter(null));
    }

    private static final class PassThroughFilter extends TokenFilter {

        private PassThroughFilter(TokenStream input) {
            super(input);
        }

        @Override
        public boolean incrementToken() {
            return input.incrementToken();
        }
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
