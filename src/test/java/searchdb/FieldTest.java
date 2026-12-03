package searchdb;

import searchdb.document.Field;
import searchdb.document.FieldType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class FieldTest {

    @Test
    void testConstructorRoundTripsNameValueAndType() {
        Field<String> field = new Field<>("title", "hello", FieldType.KEYWORD);

        assertEquals("title", field.name());
        assertEquals("hello", field.value());
        assertSame(FieldType.KEYWORD, field.type());
    }

    @Test
    void testEmptyValueIsValid() {
        Field<String> field = new Field<>("title", "", FieldType.TEXT);

        assertEquals("", field.value());
    }

    @Test
    void testToStringJoinsNameAndValue() {
        Field<String> field = new Field<>("title", "hello", FieldType.TEXT);

        assertEquals("title:hello", field.toString());
    }

    @Test
    void testNullNameThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> new Field<String>(null, "hello", FieldType.TEXT)
        );

        assertEquals("Field name", ex.getMessage());
    }

    @Test
    void testNullValueThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> new Field<String>("title", null, FieldType.TEXT)
        );

        assertEquals("Field value", ex.getMessage());
    }

    @Test
    void testNullTypeThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> new Field<String>("title", "hello", null)
        );

        assertEquals("Field type", ex.getMessage());
    }

    @Test
    void testEmptyNameThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Field<String>("", "hello", FieldType.TEXT)
        );

        assertEquals("Field name cannot be empty", ex.getMessage());
    }

}
