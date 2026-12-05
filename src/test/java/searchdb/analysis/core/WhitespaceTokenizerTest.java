package searchdb.analysis.core;

import searchdb.analysis.TokenStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class WhitespaceTokenizerTest {

    private static String term(TokenStream stream) {
        return stream.attributes().term().get().utf8ToString();
    }

    @Test
    void testSplitsOnSpaces() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("A b C");

        assertTrue(tokenizer.incrementToken());
        assertEquals("A", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(1, tokenizer.attributes().endOffset());
        assertEquals(1, tokenizer.attributes().positionIncrement());

        assertTrue(tokenizer.incrementToken());
        assertEquals("b", term(tokenizer));
        assertEquals(2, tokenizer.attributes().startOffset());
        assertEquals(3, tokenizer.attributes().endOffset());
        assertEquals(1, tokenizer.attributes().positionIncrement());

        assertTrue(tokenizer.incrementToken());
        assertEquals("C", term(tokenizer));
        assertEquals(4, tokenizer.attributes().startOffset());
        assertEquals(5, tokenizer.attributes().endOffset());
        assertEquals(1, tokenizer.attributes().positionIncrement());

        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testSplitsOnTabNewlineAndCarriageReturn() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("a\tb\nc\rd");

        assertTrue(tokenizer.incrementToken());
        assertEquals("a", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(1, tokenizer.attributes().endOffset());

        assertTrue(tokenizer.incrementToken());
        assertEquals("b", term(tokenizer));
        assertEquals(2, tokenizer.attributes().startOffset());
        assertEquals(3, tokenizer.attributes().endOffset());

        assertTrue(tokenizer.incrementToken());
        assertEquals("c", term(tokenizer));
        assertEquals(4, tokenizer.attributes().startOffset());
        assertEquals(5, tokenizer.attributes().endOffset());

        assertTrue(tokenizer.incrementToken());
        assertEquals("d", term(tokenizer));
        assertEquals(6, tokenizer.attributes().startOffset());
        assertEquals(7, tokenizer.attributes().endOffset());

        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testDoesNotSplitOnNonBreakingSpace() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("a\u00A0b");

        assertTrue(tokenizer.incrementToken());
        assertEquals("a\u00A0b", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(3, tokenizer.attributes().endOffset());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testRepeatedSpacesDoNotEmitEmptyTokens() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("a   b");

        assertTrue(tokenizer.incrementToken());
        assertEquals("a", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(1, tokenizer.attributes().endOffset());

        assertTrue(tokenizer.incrementToken());
        assertEquals("b", term(tokenizer));
        assertEquals(4, tokenizer.attributes().startOffset());
        assertEquals(5, tokenizer.attributes().endOffset());

        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testLeadingAndTrailingWhitespace() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("  a  ");

        assertTrue(tokenizer.incrementToken());
        assertEquals("a", term(tokenizer));
        assertEquals(2, tokenizer.attributes().startOffset());
        assertEquals(3, tokenizer.attributes().endOffset());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testEmptyInputEmitsNothing() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("");

        assertFalse(tokenizer.incrementToken());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testWhitespaceOnlyEmitsNothing() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer(" \t\n");

        assertFalse(tokenizer.incrementToken());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testPunctuationStaysOnTheToken() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("hello,");

        assertTrue(tokenizer.incrementToken());
        assertEquals("hello,", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(6, tokenizer.attributes().endOffset());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testSingleCharacterToken() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("Z");

        assertTrue(tokenizer.incrementToken());
        assertEquals("Z", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(1, tokenizer.attributes().endOffset());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testOffsetsUseCharacterIndexes() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("café au");

        assertTrue(tokenizer.incrementToken());
        assertEquals("café", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(4, tokenizer.attributes().endOffset());

        assertTrue(tokenizer.incrementToken());
        assertEquals("au", term(tokenizer));
        assertEquals(5, tokenizer.attributes().startOffset());
        assertEquals(7, tokenizer.attributes().endOffset());

        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testClearsAttributesWhenExhausted() {
        WhitespaceTokenizer tokenizer = new WhitespaceTokenizer("Hello");

        assertTrue(tokenizer.incrementToken());
        assertEquals("Hello", term(tokenizer));

        assertFalse(tokenizer.incrementToken());

        assertEquals("", term(tokenizer));
        assertEquals(0, tokenizer.attributes().term().get().length);
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(0, tokenizer.attributes().endOffset());
        assertEquals(1, tokenizer.attributes().positionIncrement());
    }

    @Test
    void testNullInputThrows() {
        assertThrows(NullPointerException.class, () -> new WhitespaceTokenizer(null));
    }
}
