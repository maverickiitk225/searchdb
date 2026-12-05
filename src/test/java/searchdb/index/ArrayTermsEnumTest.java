package searchdb.index;

import searchdb.document.Term;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class ArrayTermsEnumTest {

    @Test
    void testNextWalksTermsInArrayOrder() {
        Term red = new Term("title", "red");
        Term shoes = new Term("title", "shoes");
        ArrayTermsEnum terms = terms(red, shoes);

        assertTrue(terms.next());
        assertSame(red, terms.term());
        assertTrue(terms.next());
        assertSame(shoes, terms.term());
        assertFalse(terms.next());
    }

    @Test
    void testSingleTerm() {
        Term red = new Term("title", "red");
        ArrayTermsEnum terms = terms(red);

        assertTrue(terms.next());
        assertSame(red, terms.term());
        assertFalse(terms.next());
    }

    @Test
    void testNextPastTheEndStaysExhausted() {
        Term red = new Term("title", "red");
        ArrayTermsEnum terms = terms(red);

        assertTrue(terms.next());
        assertFalse(terms.next());
        assertFalse(terms.next());
    }

    @Test
    void testEmptyEnumIsExhausted() {
        ArrayTermsEnum terms = terms();

        assertFalse(terms.next());
        assertFalse(terms.next());
    }

    @Test
    void testTermBeforeNextThrows() {
        ArrayTermsEnum terms = terms(new Term("title", "red"));

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                terms::term
        );

        assertEquals("Iterator is not positioned on a term", ex.getMessage());
    }

    @Test
    void testTermAfterEndThrows() {
        ArrayTermsEnum terms = terms(new Term("title", "red"));

        assertTrue(terms.next());
        assertFalse(terms.next());

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                terms::term
        );

        assertEquals("Iterator is not positioned on a term", ex.getMessage());
    }

    @Test
    void testTermOnAnEmptyEnumThrows() {
        ArrayTermsEnum terms = terms();

        assertFalse(terms.next());

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                terms::term
        );

        assertEquals("Iterator is not positioned on a term", ex.getMessage());
    }

    private static ArrayTermsEnum terms(Term... terms) {
        return new ArrayTermsEnum(terms);
    }
}
