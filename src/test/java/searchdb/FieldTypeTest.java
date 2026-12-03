package searchdb;

import searchdb.document.DataType;
import searchdb.document.FieldType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class FieldTypeTest {

    private static void assertFlags(
            FieldType type,
            DataType dataType,
            boolean indexed,
            boolean tokenized,
            boolean positions,
            boolean norms,
            boolean stored,
            boolean docValues
    ) {
        assertEquals(dataType, type.dataType());
        assertEquals(indexed, type.indexed());
        assertEquals(tokenized, type.tokenized());
        assertEquals(positions, type.positions());
        assertEquals(norms, type.norms());
        assertEquals(stored, type.stored());
        assertEquals(docValues, type.docValues());
    }

    @Test
    void testTextFlags() {
        assertFlags(FieldType.TEXT, DataType.STRING, true, true, true, true, false, false);
    }

    @Test
    void testKeywordFlags() {
        assertFlags(FieldType.KEYWORD, DataType.STRING, true, false, false, false, false, false);
    }

    @Test
    void testIntFlags() {
        assertFlags(FieldType.INT, DataType.INTEGER, true, false, false, false, false, false);
    }

    @Test
    void testDoubleFlags() {
        assertFlags(FieldType.DOUBLE, DataType.DOUBLE, true, false, false, false, false, false);
    }

    @Test
    void testFloatFlags() {
        assertFlags(FieldType.FLOAT, DataType.FLOAT, true, false, false, false, false, false);
    }

    @Test
    void testBooleanFlags() {
        assertFlags(FieldType.BOOLEAN, DataType.BOOLEAN, true, false, false, false, false, false);
    }

    @Test
    void testStoredTextFlags() {
        assertFlags(FieldType.STORED_TEXT, DataType.STRING, true, true, true, true, true, false);
    }

    @Test
    void testStoredKeywordFlags() {
        assertFlags(FieldType.STORED_KEYWORD, DataType.STRING, true, false, false, false, true, false);
    }

    @Test
    void testWithStoredSetsOnlyStored() {
        FieldType type = new FieldType(DataType.INTEGER, true, true, false, true, false, true);

        assertFlags(type.withStored(), DataType.INTEGER, true, true, false, true, true, true);
    }

    @Test
    void testWithStoredMatchesHandBuiltStoredText() {
        FieldType storedText = new FieldType(DataType.STRING, true, true, true, true, true, false);

        assertEquals(storedText, FieldType.TEXT.withStored());
        assertEquals(storedText, FieldType.STORED_TEXT);
        assertEquals(storedText.hashCode(), FieldType.STORED_TEXT.hashCode());
    }

    @Test
    void testEqualFlagsAreEqual() {
        FieldType built = new FieldType(DataType.STRING, true, false, false, false, false, false);

        assertEquals(FieldType.KEYWORD, built);
        assertEquals(built, FieldType.KEYWORD);
        assertEquals(FieldType.KEYWORD.hashCode(), built.hashCode());
    }

    @Test
    void testDifferentDataTypeIsNotEqual() {
        assertNotEquals(FieldType.KEYWORD, FieldType.INT);
        assertNotEquals(FieldType.KEYWORD.hashCode(), FieldType.INT.hashCode());
    }

    @Test
    void testDifferentFlagIsNotEqual() {
        FieldType docValuesOnText = new FieldType(DataType.STRING, true, true, true, true, false, true);
        FieldType withoutNorms = new FieldType(DataType.STRING, true, true, true, false, false, false);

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
        FieldType type = new FieldType(DataType.STRING, true, false, false, false, false, false);

        assertFlags(type, DataType.STRING, true, false, false, false, false, false);
    }

    @Test
    void testTokenizedWithoutPositionsIsValid() {
        FieldType type = new FieldType(DataType.STRING, true, true, false, false, false, false);

        assertFlags(type, DataType.STRING, true, true, false, false, false, false);
    }

    @Test
    void testNormsWithoutTokenizingIsValid() {
        FieldType type = new FieldType(DataType.STRING, true, false, false, true, false, false);

        assertFlags(type, DataType.STRING, true, false, false, true, false, false);
    }

    @Test
    void testTokenizedWithoutIndexedThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new FieldType(DataType.STRING, false, true, false, false, true, false)
        );

        assertEquals("A tokenized field must be indexed", ex.getMessage());
    }

    @Test
    void testPositionsWithoutIndexedThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new FieldType(DataType.STRING, false, false, true, false, true, false)
        );

        assertEquals("A field with positions must be indexed", ex.getMessage());
    }

    @Test
    void testNormsWithoutIndexedThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new FieldType(DataType.STRING, false, false, false, true, true, false)
        );

        assertEquals("A field with norms must be indexed", ex.getMessage());
    }

}
