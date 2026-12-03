package searchdb;

import java.nio.charset.StandardCharsets;

import searchdb.document.Term;
import searchdb.util.BytesRef;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class TermTest {

    private static BytesRef ref(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        return new BytesRef(bytes, 0, bytes.length);
    }

    @Test
    void testStringConstructorRoundTripsText() {
        Term term = new Term("title", "hello");

        assertEquals("title", term.field());
        assertEquals("hello", term.text());
    }

    @Test
    void testStringConstructorUsesUtf8Bytes() {
        Term term = new Term("title", "café");

        BytesRef expected = new BytesRef(new byte[] {
                'c', 'a', 'f', (byte) 0xC3, (byte) 0xA9
        });

        assertEquals(expected, term.bytes());
        assertEquals("café", term.text());
    }

    @Test
    void testStringAndBytesConstructorsAgree() {
        Term fromText = new Term("title", "hello");
        Term fromBytes = new Term("title", ref("hello"));

        assertEquals(fromText, fromBytes);
        assertEquals(fromBytes, fromText);
        assertEquals(fromText.hashCode(), fromBytes.hashCode());
        assertEquals(0, fromText.compareTo(fromBytes));
    }

    @Test
    void testEmptyTextIsValid() {
        Term term = new Term("title", "");

        assertEquals("title", term.field());
        assertEquals("", term.text());
        assertEquals(0, term.bytes().length);
    }

    @Test
    void testBytesConstructorCopiesTheSlice() {
        byte[] bytes = "xxhelloyy".getBytes(StandardCharsets.UTF_8);
        Term term = new Term("title", new BytesRef(bytes, 2, 5));

        bytes[2] = 'j';

        assertEquals("hello", term.text());
        assertEquals(ref("hello"), term.bytes());
    }

    @Test
    void testBytesReturnsTheSlice() {
        byte[] bytes = "xxhelloyy".getBytes(StandardCharsets.UTF_8);
        Term term = new Term("title", new BytesRef(bytes, 2, 5));
        BytesRef returned = term.bytes();

        assertEquals(ref("hello"), returned);
        assertEquals(0, returned.offset);
        assertEquals(5, returned.length);
    }

    @Test
    void testBytesReturnsAnIndependentCopy() {
        Term term = new Term("title", "hello");
        BytesRef returned = term.bytes();

        returned.bytes[0] = 'j';

        assertEquals("hello", term.text());
        assertEquals(ref("hello"), term.bytes());
    }

    @Test
    void testBytesReturnsANewArrayEachCall() {
        Term term = new Term("title", "hello");
        BytesRef first = term.bytes();
        BytesRef second = term.bytes();

        assertNotSame(first, second);
        assertNotSame(first.bytes, second.bytes);
        assertEquals(first, second);
    }

    @Test
    void testEqualsSameInstance() {
        Term term = new Term("title", "hello");

        assertEquals(term, term);
    }

    @Test
    void testEqualTermsWithDifferentOffsets() {
        Term direct = new Term("title", ref("hello"));

        byte[] bytes = "xxhelloyy".getBytes(StandardCharsets.UTF_8);
        Term slice = new Term("title", new BytesRef(bytes, 2, 5));

        assertEquals(direct, slice);
        assertEquals(slice, direct);
        assertEquals(direct.hashCode(), slice.hashCode());
        assertEquals(0, direct.compareTo(slice));
        assertEquals(0, slice.compareTo(direct));
    }

    @Test
    void testDifferentBytesAreNotEqual() {
        assertNotEquals(new Term("title", "hello"), new Term("title", "world"));
    }

    @Test
    void testDifferentFieldsAreNotEqual() {
        assertNotEquals(new Term("title", "hello"), new Term("body", "hello"));
    }

    @Test
    void testEqualsNull() {
        assertNotEquals(new Term("title", "hello"), null);
    }

    @Test
    void testEqualsDifferentType() {
        assertNotEquals(new Term("title", "hello"), "title:hello");
    }

    @Test
    void testHashCodeIncludesFieldAndBytes() {
        Term hello = new Term("title", "hello");

        assertNotEquals(hello.hashCode(), new Term("title", "world").hashCode());
        assertNotEquals(hello.hashCode(), new Term("body", "hello").hashCode());
    }

    @Test
    void testCompareOrdersByFieldBeforeBytes() {
        Term body = new Term("body", "b");
        Term title = new Term("title", "a");

        assertTrue(body.compareTo(title) < 0);
        assertTrue(title.compareTo(body) > 0);
    }

    @Test
    void testCompareOrdersByBytesWhenFieldMatches() {
        Term a = new Term("title", "a");
        Term b = new Term("title", "b");

        assertTrue(a.compareTo(b) < 0);
        assertTrue(b.compareTo(a) > 0);
    }

    @Test
    void testCompareToNullThrows() {
        Term term = new Term("title", "hello");

        assertNotNull(assertThrows(
                NullPointerException.class,
                () -> term.compareTo(null)));
    }

    @Test
    void testNullFieldThrows() {
        assertNotNull(assertThrows(
                NullPointerException.class,
                () -> new Term(null, "hello")));
        assertNotNull(assertThrows(
                NullPointerException.class,
                () -> new Term(null, ref("hello"))));
    }

    @Test
    void testNullTextThrows() {
        assertNotNull(assertThrows(
                NullPointerException.class,
                () -> new Term("title", (String) null)));
    }

    @Test
    void testNullBytesThrows() {
        assertNotNull(assertThrows(
                NullPointerException.class,
                () -> new Term("title", (BytesRef) null)));
    }

    @Test
    void testToStringUsesFieldAndByteHex() {
        assertEquals("title:[68 65 6c 6c 6f]", new Term("title", "hello").toString());
    }

}
