package searchdb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class FieldTypeTest {

    private static void assertFlags(
            FieldType type,
            boolean indexed,
            boolean tokenized,
            boolean positions,
            boolean norms,
            boolean stored,
            boolean docValues
    ) {
        assertEquals(indexed, type.indexed());
        assertEquals(tokenized, type.tokenized());
        assertEquals(positions, type.positions());
        assertEquals(norms, type.norms());
        assertEquals(stored, type.stored());
        assertEquals(docValues, type.docValues());
    }

    @Test
    void testTextFlags() {
        assertFlags(FieldType.TEXT, true, true, true, true, false, false);
    }

    @Test
    void testKeywordFlags() {
        assertFlags(FieldType.KEYWORD, true, false, false, false, false, false);
    }

    @Test
    void testStoredFlags() {
        assertFlags(FieldType.STORED, false, false, false, false, true, false);
    }

    @Test
    void testDocValuesFlags() {
        assertFlags(FieldType.DOC_VALUES, false, false, false, false, false, true);
    }

    @Test
    void testStoredTextFlags() {
        assertFlags(FieldType.STORED_TEXT, true, true, true, true, true, false);
    }

    @Test
    void testStoredKeywordFlags() {
        assertFlags(FieldType.STORED_KEYWORD, true, false, false, false, true, false);
    }

    @Test
    void testWithStoredSetsOnlyStored() {
        FieldType type = new FieldType(true, true, false, true, false, true);

        assertFlags(type.withStored(), true, true, false, true, true, true);
    }

    @Test
    void testWithStoredMatchesHandBuiltStoredText() {
        FieldType storedText = new FieldType(true, true, true, true, true, false);

        assertEquals(storedText, FieldType.TEXT.withStored());
        assertEquals(storedText, FieldType.STORED_TEXT);
        assertEquals(storedText.hashCode(), FieldType.STORED_TEXT.hashCode());
    }

    @Test
    void testEqualFlagsAreEqual() {
        FieldType built = new FieldType(true, false, false, false, false, false);

        assertEquals(FieldType.KEYWORD, built);
        assertEquals(built, FieldType.KEYWORD);
        assertEquals(FieldType.KEYWORD.hashCode(), built.hashCode());
    }

    @Test
    void testDifferentFlagIsNotEqual() {
        FieldType docValuesOnText = new FieldType(true, true, true, true, false, true);
        FieldType withoutNorms = new FieldType(true, true, true, false, false, false);

        assertNotEquals(FieldType.TEXT, docValuesOnText);
        assertNotEquals(FieldType.TEXT, withoutNorms);
        assertNotEquals(FieldType.TEXT.hashCode(), docValuesOnText.hashCode());
        assertNotEquals(FieldType.TEXT.hashCode(), withoutNorms.hashCode());
    }

    @Test
    void testEqualsNull() {
        assertNotEquals(FieldType.TEXT, null);
    }

    @Test
    void testEqualsDifferentType() {
        assertNotEquals(FieldType.TEXT, "text");
    }

    @Test
    void testIndexedOnlyIsValid() {
        FieldType type = new FieldType(true, false, false, false, false, false);

        assertFlags(type, true, false, false, false, false, false);
    }

    @Test
    void testTokenizedWithoutPositionsIsValid() {
        FieldType type = new FieldType(true, true, false, false, false, false);

        assertFlags(type, true, true, false, false, false, false);
    }

    @Test
    void testNormsWithoutTokenizingIsValid() {
        FieldType type = new FieldType(true, false, false, true, false, false);

        assertFlags(type, true, false, false, true, false, false);
    }

    @Test
    void testTokenizedWithoutIndexedThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new FieldType(false, true, false, false, true, false)
        );

        assertEquals("A tokenized field must be indexed", ex.getMessage());
    }

    @Test
    void testPositionsWithoutIndexedThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new FieldType(false, false, true, false, true, false)
        );

        assertEquals("A field with positions must be indexed", ex.getMessage());
    }

    @Test
    void testNormsWithoutIndexedThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new FieldType(false, false, false, true, true, false)
        );

        assertEquals("A field with norms must be indexed", ex.getMessage());
    }

}
