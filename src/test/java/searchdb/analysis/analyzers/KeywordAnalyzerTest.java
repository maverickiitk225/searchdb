package searchdb.analysis.analyzers;

import searchdb.analysis.TokenStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class KeywordAnalyzerTest {

    private static String term(TokenStream stream) {
        return stream.attributes().term().get().utf8ToString();
    }

    @Test
    void testEmitsTheOriginalValueAsOneToken() {
        KeywordAnalyzer analyzer = new KeywordAnalyzer();
        TokenStream stream = analyzer.tokenStream("title", "HeLLo World");

        assertTrue(stream.incrementToken());
        assertEquals("HeLLo World", term(stream));
        assertEquals(0, stream.attributes().startOffset());
        assertEquals(11, stream.attributes().endOffset());
        assertEquals(1, stream.attributes().positionIncrement());
        assertFalse(stream.incrementToken());
    }

    @Test
    void testEmptyValueEmitsOneEmptyToken() {
        KeywordAnalyzer analyzer = new KeywordAnalyzer();
        TokenStream stream = analyzer.tokenStream("title", "");

        assertTrue(stream.incrementToken());
        assertEquals("", term(stream));
        assertEquals(0, stream.attributes().startOffset());
        assertEquals(0, stream.attributes().endOffset());
        assertFalse(stream.incrementToken());
    }

    @Test
    void testNullFieldNameStillEmitsTheValue() {
        KeywordAnalyzer analyzer = new KeywordAnalyzer();
        TokenStream stream = analyzer.tokenStream(null, "Ab");

        assertTrue(stream.incrementToken());
        assertEquals("Ab", term(stream));
        assertFalse(stream.incrementToken());
    }

    @Test
    void testNullValueThrows() {
        KeywordAnalyzer analyzer = new KeywordAnalyzer();

        assertThrows(NullPointerException.class, () -> analyzer.tokenStream("title", null));
    }
}
