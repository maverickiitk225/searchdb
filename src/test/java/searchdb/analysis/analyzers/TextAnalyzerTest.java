package searchdb.analysis.analyzers;

import searchdb.analysis.TokenStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class TextAnalyzerTest {

    private static String term(TokenStream stream) {
        return stream.attributes().term().get().utf8ToString();
    }

    @Test
    void testSplitsOnWhitespaceAndLowercasesAscii() {
        TextAnalyzer analyzer = new TextAnalyzer();
        TokenStream stream = analyzer.tokenStream("body", "HeLLo WoRLD");

        assertTrue(stream.incrementToken());
        assertEquals("hello", term(stream));
        assertEquals(0, stream.attributes().startOffset());
        assertEquals(5, stream.attributes().endOffset());
        assertEquals(1, stream.attributes().positionIncrement());

        assertTrue(stream.incrementToken());
        assertEquals("world", term(stream));
        assertEquals(6, stream.attributes().startOffset());
        assertEquals(11, stream.attributes().endOffset());
        assertEquals(1, stream.attributes().positionIncrement());

        assertFalse(stream.incrementToken());
    }

    @Test
    void testLowercasesASingleToken() {
        TextAnalyzer analyzer = new TextAnalyzer();
        TokenStream stream = analyzer.tokenStream("body", "Z");

        assertTrue(stream.incrementToken());
        assertEquals("z", term(stream));
        assertEquals(0, stream.attributes().startOffset());
        assertEquals(1, stream.attributes().endOffset());
        assertFalse(stream.incrementToken());
    }

    @Test
    void testPunctuationStaysAttached() {
        TextAnalyzer analyzer = new TextAnalyzer();
        TokenStream stream = analyzer.tokenStream("body", "Hello, World");

        assertTrue(stream.incrementToken());
        assertEquals("hello,", term(stream));
        assertEquals(0, stream.attributes().startOffset());
        assertEquals(6, stream.attributes().endOffset());

        assertTrue(stream.incrementToken());
        assertEquals("world", term(stream));
        assertEquals(7, stream.attributes().startOffset());
        assertEquals(12, stream.attributes().endOffset());

        assertFalse(stream.incrementToken());
    }

    @Test
    void testNonAsciiLetterStaysUppercase() {
        TextAnalyzer analyzer = new TextAnalyzer();
        TokenStream stream = analyzer.tokenStream("body", "ÄBC def");

        assertTrue(stream.incrementToken());
        assertEquals("Äbc", term(stream));

        assertTrue(stream.incrementToken());
        assertEquals("def", term(stream));

        assertFalse(stream.incrementToken());
    }

    @Test
    void testEmptyValueEmitsNothing() {
        TextAnalyzer analyzer = new TextAnalyzer();
        TokenStream stream = analyzer.tokenStream("body", "");

        assertFalse(stream.incrementToken());
        assertFalse(stream.incrementToken());
    }

    @Test
    void testWhitespaceOnlyEmitsNothing() {
        TextAnalyzer analyzer = new TextAnalyzer();
        TokenStream stream = analyzer.tokenStream("body", " \t\n");

        assertFalse(stream.incrementToken());
        assertFalse(stream.incrementToken());
    }

    @Test
    void testNullFieldNameStillEmitsTheValue() {
        TextAnalyzer analyzer = new TextAnalyzer();
        TokenStream stream = analyzer.tokenStream(null, "Ab");

        assertTrue(stream.incrementToken());
        assertEquals("ab", term(stream));
        assertFalse(stream.incrementToken());
    }

    @Test
    void testNullValueThrows() {
        TextAnalyzer analyzer = new TextAnalyzer();

        assertThrows(NullPointerException.class, () -> analyzer.tokenStream("body", null));
    }
}
