package searchdb.analysis.core;

import searchdb.analysis.TokenStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class KeywordTokenizerTest {

    private static String term(TokenStream stream) {
        return stream.attributes().term().get().utf8ToString();
    }

    @Test
    void testEmitsTheOriginalTextOnce() {
        KeywordTokenizer tokenizer = new KeywordTokenizer("HeLLo");

        assertTrue(tokenizer.incrementToken());
        assertEquals("HeLLo", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(5, tokenizer.attributes().endOffset());
        assertEquals(1, tokenizer.attributes().positionIncrement());
        assertFalse(tokenizer.incrementToken());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testKeepsTheTermAfterExhaustion() {
        KeywordTokenizer tokenizer = new KeywordTokenizer("HeLLo");

        assertTrue(tokenizer.incrementToken());
        assertFalse(tokenizer.incrementToken());

        assertEquals("HeLLo", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(5, tokenizer.attributes().endOffset());
    }

    @Test
    void testEmptyValueEmitsOneEmptyToken() {
        KeywordTokenizer tokenizer = new KeywordTokenizer("");

        assertTrue(tokenizer.incrementToken());
        assertEquals("", term(tokenizer));
        assertEquals(0, tokenizer.attributes().term().get().length);
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(0, tokenizer.attributes().endOffset());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testDoesNotSplitOnWhitespace() {
        KeywordTokenizer tokenizer = new KeywordTokenizer("HeLLo World");

        assertTrue(tokenizer.incrementToken());
        assertEquals("HeLLo World", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(11, tokenizer.attributes().endOffset());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testWhitespaceOnlyIsOneToken() {
        KeywordTokenizer tokenizer = new KeywordTokenizer(" \t\n");

        assertTrue(tokenizer.incrementToken());
        assertEquals(" \t\n", term(tokenizer));
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(3, tokenizer.attributes().endOffset());
        assertFalse(tokenizer.incrementToken());
    }

    @Test
    void testOffsetsUseCharacterLength() {
        KeywordTokenizer tokenizer = new KeywordTokenizer("café");

        assertTrue(tokenizer.incrementToken());
        assertEquals("café", term(tokenizer));
        assertEquals(5, tokenizer.attributes().term().get().length);
        assertEquals(0, tokenizer.attributes().startOffset());
        assertEquals(4, tokenizer.attributes().endOffset());
    }

    @Test
    void testEachTokenizerHasItsOwnAttributes() {
        KeywordTokenizer first = new KeywordTokenizer("one");
        KeywordTokenizer second = new KeywordTokenizer("two");

        assertNotSame(first.attributes(), second.attributes());

        assertTrue(first.incrementToken());
        assertTrue(second.incrementToken());

        assertEquals("one", term(first));
        assertEquals("two", term(second));
    }

    @Test
    void testNullInputThrows() {
        assertThrows(NullPointerException.class, () -> new KeywordTokenizer(null));
    }
}
