package searchdb.search;

import java.nio.charset.StandardCharsets;

import searchdb.document.Term;
import searchdb.util.BytesRef;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class TermQueryTest {

    @Test
    void testTermRoundTrips() {
        Term term = new Term("title", "red");
        TermQuery query = new TermQuery(term);

        assertSame(term, query.term());
    }

    @Test
    void testEqualQueriesAreEqual() {
        TermQuery left = new TermQuery(new Term("title", "red"));
        TermQuery right = new TermQuery(new Term("title", "red"));

        assertEquals(left, right);
        assertEquals(right, left);
        assertEquals(left.hashCode(), right.hashCode());
    }

    @Test
    void testEqualQueriesWithDifferentByteOffsets() {
        byte[] bytes = "xxredyy".getBytes(StandardCharsets.UTF_8);
        TermQuery fromSlice = new TermQuery(new Term("title", new BytesRef(bytes, 2, 3)));
        TermQuery fromText = new TermQuery(new Term("title", "red"));

        assertEquals(fromSlice, fromText);
        assertEquals(fromText, fromSlice);
        assertEquals(fromSlice.hashCode(), fromText.hashCode());
    }

    @Test
    void testEqualsSameInstance() {
        TermQuery query = new TermQuery(new Term("title", "red"));

        assertEquals(query, query);
    }

    @Test
    void testDifferentFieldIsNotEqual() {
        TermQuery title = new TermQuery(new Term("title", "red"));
        TermQuery body = new TermQuery(new Term("body", "red"));

        assertNotEquals(title, body);
    }

    @Test
    void testDifferentTextIsNotEqual() {
        TermQuery red = new TermQuery(new Term("title", "red"));
        TermQuery blue = new TermQuery(new Term("title", "blue"));

        assertNotEquals(red, blue);
    }

    @Test
    void testEqualsNull() {
        TermQuery query = new TermQuery(new Term("title", "red"));

        assertNotEquals(query, null);
    }

    @Test
    void testEqualsDifferentType() {
        Term term = new Term("title", "red");
        TermQuery query = new TermQuery(term);

        assertNotEquals(query, term);
        assertNotEquals(query, "title:red");
    }

    @Test
    void testToStringWrapsTheTerm() {
        Term term = new Term("title", "red");

        assertEquals("TermQuery(" + term + ")", new TermQuery(term).toString());
    }

    @Test
    void testEmptyTextIsValid() {
        Term term = new Term("title", "");
        TermQuery query = new TermQuery(term);

        assertSame(term, query.term());
        assertEquals("", query.term().text());
        assertEquals("TermQuery(" + term + ")", query.toString());
    }

    @Test
    void testNullTermThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> new TermQuery(null)
        );

        assertEquals("Term cannot be null", ex.getMessage());
    }
}
