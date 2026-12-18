package searchdb;

import java.nio.charset.StandardCharsets;

import searchdb.util.BytesRef;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import org.junit.jupiter.api.Test;


public class BytesRefTest {

    private BytesRef ref(String value){
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        return new BytesRef(bytes, 0, bytes.length);
    }

    @Test
    void testConstruction(){
        byte[] bytes = {10, 20, 30};
        BytesRef ref = new BytesRef(bytes, 0, bytes.length);

        assertSame(bytes, ref.bytes);
        assertEquals(0, ref.offset);
        assertEquals(3, ref.length);
    }

    @Test
    void testSliceConstruction(){
        byte[] bytes = {10, 20, 30, 40, 50, 60};
        BytesRef ref = new BytesRef(bytes, 1,2);

        assertSame(bytes, ref.bytes);
        assertEquals(1, ref.offset);
        assertEquals(2, ref.length);

    }

    @Test
    void testEqualBytes(){
        assertEquals(ref("hello"), ref("hello"));
    }

    @Test
    void testUnequalBytes(){
        assertNotEquals(ref("hello"), ref("world"));
    }

    @Test
    void testEqualityWithDifferentLengths() {
        assertNotEquals(ref("hello"), ref("hell"));
    }

    @Test
    void testEqualityWithDifferentOffsets() {
        BytesRef a = ref("hello");

        byte[] bytes = "xxhelloyy"
                .getBytes(StandardCharsets.UTF_8);

        BytesRef b = new BytesRef(bytes, 2, 5);

        assertEquals(a, b);
        assertEquals(b, a);
    }

    @Test
    void testEqualityWithNull() {
        assertNotEquals(ref("hello"), null);
    }

    @Test
    void testEqualityWithDifferentType() {
        assertNotEquals(ref("hello"), "hello");
    }

    @Test
    void testEqualBytesHaveEqualHashCodes() {
        assertEquals(
                ref("hello").hashCode(),
                ref("hello").hashCode()
        );
    }

    @Test
    void testHashCodeRespectsSlice() {
        byte[] bytes = "xxhelloyy"
                .getBytes(StandardCharsets.UTF_8);

        BytesRef slice = new BytesRef(bytes, 2, 5);

        assertEquals(
                ref("hello").hashCode(),
                slice.hashCode()
        );
    }

    // Lexicographical ordering

    @Test
    void testCompareEqual() {
        assertEquals(0, ref("hello").compareTo(ref("hello")));
    }

    @Test
    void testCompareLessThan() {
        assertTrue(ref("apple").compareTo(ref("banana")) < 0);
    }

    @Test
    void testCompareGreaterThan() {
        assertTrue(ref("banana").compareTo(ref("apple")) > 0);
    }

    @Test
    void testComparePrefix() {
        assertTrue(ref("app").compareTo(ref("apple")) < 0);
        assertTrue(ref("apple").compareTo(ref("app")) > 0);
    }

    @Test
    void testCompareUnsignedBytes() {
        BytesRef a = new BytesRef(
                new byte[]{(byte) 0xFF}, 0, 1
        );

        BytesRef b = new BytesRef(
                new byte[]{(byte) 0x01}, 0, 1
        );

        assertTrue(a.compareTo(b) > 0);
        assertTrue(b.compareTo(a) < 0);
    }

    @Test
    void testCompareRespectsOffset() {
        byte[] bytes = "xxhelloyy"
                .getBytes(StandardCharsets.UTF_8);

        BytesRef slice = new BytesRef(bytes, 2, 5);

        assertEquals(0, slice.compareTo(ref("hello")));
    }

    // Mutability and zero-copy behaviour

    @Test
    void testBackingArrayIsShared() {
        byte[] bytes = {10, 20, 30};
        BytesRef ref = new BytesRef(bytes, 0, 3);

        bytes[0] = 99;

        assertEquals(99, ref.bytes[0]);
    }

    @Test
    void testBackingArrayCanBeReplaced() {
        BytesRef ref = ref("hello");

        byte[] replacement = {10, 20, 30};

        ref.bytes = replacement;
        ref.offset = 0;
        ref.length = replacement.length;

        assertSame(replacement, ref.bytes);
        assertEquals(3, ref.length);
    }

    @Test
    void testSliceCanBeReused() {
        BytesRef ref = ref("helloworld");

        ref.length = 5;
        assertEquals("hello", ref.utf8ToString());

        ref.offset = 5;
        assertEquals("world", ref.utf8ToString());
    }

    // Deep copying

    @Test
    void testDeepCopy() {
        BytesRef original = ref("hello");
        BytesRef copy = original.deepCopy();

        assertEquals(original, copy);
        assertNotSame(original, copy);
        assertNotSame(original.bytes, copy.bytes);
    }

    @Test
    void testDeepCopyIsIndependent() {
        BytesRef original = ref("hello");
        BytesRef copy = original.deepCopy();

        copy.bytes[0] = 'j';

        assertEquals("hello", original.utf8ToString());
        assertEquals("jello", copy.utf8ToString());
    }

    @Test
    void testDeepCopyOnlyCopiesReferencedSlice() {
        byte[] bytes = "xxhelloyy"
                .getBytes(StandardCharsets.UTF_8);

        BytesRef original = new BytesRef(bytes, 2, 5);
        BytesRef copy = original.deepCopy();

        assertEquals(original, copy);
        assertEquals(0, copy.offset);
        assertEquals(5, copy.length);
        assertEquals(5, copy.bytes.length);
    }

    // UTF-8 decoding

    @Test
    void testUtf8Ascii() {
        assertEquals("hello", ref("hello").utf8ToString());
    }

    @Test
    void testUtf8MultibyteCharacters() {
        assertEquals("नमस्ते", ref("नमस्ते").utf8ToString());
        assertEquals("世界", ref("世界").utf8ToString());
        assertEquals("café", ref("café").utf8ToString());
    }

    @Test
    void testUtf8RespectsOffset() {
        byte[] bytes = "xxhelloyy"
                .getBytes(StandardCharsets.UTF_8);

        BytesRef ref = new BytesRef(bytes, 2, 5);

        assertEquals("hello", ref.utf8ToString());
    }

    // Hexadecimal representation

    @Test
    void testToString() {
        assertEquals("[68 65 6c 6c 6f]", ref("hello").toString());
    }

    @Test
    void testToStringWithArbitraryBytes() {
        byte[] bytes = {
                (byte) 0xFF,
                (byte) 0x80,
                (byte) 0x00
        };

        BytesRef ref = new BytesRef(bytes, 0, 3);

        assertEquals("[ff 80 0]", ref.toString());
    }

    @Test
    void testToStringRespectsOffset() {
        BytesRef ref = new BytesRef(
                new byte[]{10, 20, 30, 40}, 1, 2
        );

        assertEquals("[14 1e]", ref.toString());
    }

    // Edge cases

    @Test
    void testEmptyBytesRef() {
        BytesRef ref = new BytesRef(new byte[0], 0, 0);

        assertEquals(0, ref.length);
        assertEquals("", ref.utf8ToString());
        assertEquals("[]", ref.toString());
    }

    @Test
    void testEmptyBytesRefOrdering() {
        assertTrue(ref("").compareTo(ref("hello")) < 0);
        assertEquals(0, ref("").compareTo(ref("")));
    }

    @Test
    void testSharedPrefixLengthOfEqualBytes() {
        assertEquals(5, ref("apple").sharedPrefixLength(ref("apple")));
    }

    @Test
    void testSharedPrefixLengthWhenNothingShared() {
        assertEquals(0, ref("apple").sharedPrefixLength(ref("banana")));
    }

    @Test
    void testSharedPrefixLengthOfPartialPrefix() {
        assertEquals(4, ref("application").sharedPrefixLength(ref("apply")));
    }

    @Test
    void testSharedPrefixLengthWithEmpty() {
        assertEquals(0, ref("").sharedPrefixLength(ref("apple")));
        assertEquals(0, ref("apple").sharedPrefixLength(ref("")));
    }

    @Test
    void testSharedPrefixLengthRespectsOffset() {
        byte[] bytes = {'x', 'a', 'p', 'p', 'y'};
        BytesRef slice = new BytesRef(bytes, 1, 3);
        assertEquals(3, slice.sharedPrefixLength(ref("apple")));
    }

    @Test
    void testEmptySliceAtEndOfArray() {
        BytesRef ref = new BytesRef(
                new byte[]{10, 20, 30}, 3, 0
        );

        assertEquals("", ref.utf8ToString());
        assertEquals("[]", ref.toString());
    }


}
