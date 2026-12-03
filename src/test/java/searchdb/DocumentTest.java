package searchdb;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import searchdb.document.Document;
import searchdb.document.Field;
import searchdb.document.FieldType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class DocumentTest {

    private static Field<String> field(String name, String value) {
        return new Field<>(name, value, FieldType.KEYWORD);
    }

    private static List<String> names(Iterable<Field<?>> fields) {
        List<String> names = new ArrayList<>();
        for (Field<?> field : fields) {
            names.add(field.name());
        }
        return names;
    }

    @Test
    void testNewDocumentIsEmpty() {
        Document doc = new Document("doc-1");

        assertTrue(doc.isEmpty());
        assertEquals(0, doc.size());
        assertEquals(List.of(), doc.getFields());
    }

    @Test
    void testIdReturnsTheGivenString() {
        Document doc = new Document("doc-1");

        assertEquals("doc-1", doc.id());
    }

    @Test
    void testIdStaysWhenFieldsChange() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));
        doc.clear();

        assertEquals("doc-1", doc.id());
        assertTrue(doc.isEmpty());
    }

    @Test
    void testNullIdThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> new Document(null)
        );

        assertEquals("Document id cannot be null", ex.getMessage());
    }

    @Test
    void testEmptyIdThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Document("")
        );

        assertEquals("Document id cannot be empty", ex.getMessage());
    }

    @Test
    void testBlankIdThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Document("   ")
        );

        assertEquals("Document id cannot be empty", ex.getMessage());
    }

    @Test
    void testAddAppendsInOrder() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));
        doc.add(field("body", "text"));

        assertFalse(doc.isEmpty());
        assertEquals(2, doc.size());
        assertEquals(List.of("title", "body"), names(doc.getFields()));
    }

    @Test
    void testAddRejectsNull() {
        Document doc = new Document("doc-1");

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> doc.add(null)
        );

        assertEquals("Field", ex.getMessage());
        assertEquals(0, doc.size());
    }

    @Test
    void testGetFieldReturnsTheAddedField() {
        Document doc = new Document("doc-1");
        Field<String> title = field("title", "hello");
        doc.add(title);

        assertSame(title, doc.getField("title"));
    }

    @Test
    void testGetFieldReturnsTheFirstMatch() {
        Document doc = new Document("doc-1");
        Field<String> first = field("title", "a");
        Field<String> second = field("title", "b");
        doc.add(first);
        doc.add(field("body", "text"));
        doc.add(second);

        assertSame(first, doc.getField("title"));
    }

    @Test
    void testGetFieldReturnsNullWhenMissing() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));

        assertNull(doc.getField("body"));
    }

    @Test
    void testGetFieldRejectsNullName() {
        Document doc = new Document("doc-1");

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> doc.getField(null)
        );

        assertEquals("Field name", ex.getMessage());
    }

    @Test
    void testGetFieldsByNamePreservesOrder() {
        Document doc = new Document("doc-1");
        Field<String> first = field("title", "a");
        Field<String> second = field("title", "b");
        doc.add(first);
        doc.add(field("body", "text"));
        doc.add(second);

        List<Field<?>> titles = doc.getFields("title");

        assertEquals(2, titles.size());
        assertSame(first, titles.get(0));
        assertSame(second, titles.get(1));
    }

    @Test
    void testGetFieldsByNameReturnsEmptyListWhenMissing() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));

        assertEquals(List.of(), doc.getFields("body"));
    }

    @Test
    void testGetFieldsByNameRejectsNullName() {
        Document doc = new Document("doc-1");

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> doc.getFields((String) null)
        );

        assertEquals("Field name", ex.getMessage());
    }

    @Test
    void testGetFieldsRejectsAdd() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));
        List<Field<?>> fields = doc.getFields();

        assertNotNull(assertThrows(
                UnsupportedOperationException.class,
                () -> fields.add(field("body", "text"))
        ));
        assertEquals(1, doc.size());
    }

    @Test
    void testGetFieldsIsASnapshot() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));
        List<Field<?>> fields = doc.getFields();
        doc.add(field("body", "text"));

        assertEquals(List.of("title"), names(fields));
        assertEquals(2, doc.size());
    }

    @Test
    void testGetFieldsByNameRejectsAdd() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));
        List<Field<?>> titles = doc.getFields("title");

        assertNotNull(assertThrows(
                UnsupportedOperationException.class,
                () -> titles.add(field("title", "again"))
        ));
        assertEquals(1, doc.size());
    }

    @Test
    void testGetFieldsByNameIsASnapshot() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "a"));
        List<Field<?>> titles = doc.getFields("title");
        doc.add(field("title", "b"));

        assertEquals(1, titles.size());
        assertEquals("a", titles.get(0).value());
        assertEquals(2, doc.size());
    }

    @Test
    void testGetReturnsTheFirstValue() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "a"));
        doc.add(field("title", "b"));

        assertEquals("a", doc.get("title"));
    }

    @Test
    void testGetReturnsNullWhenMissing() {
        Document doc = new Document("doc-1");

        assertNull(doc.get("title"));
    }

    @Test
    void testGetRejectsNullName() {
        Document doc = new Document("doc-1");

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> doc.get(null)
        );

        assertEquals("Field name", ex.getMessage());
    }

    @Test
    void testGetWithClassReturnsTheValue() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));

        assertEquals("hello", doc.get("title", String.class));
        assertEquals("hello", doc.get("title", CharSequence.class));
    }

    @Test
    void testGetWithClassReturnsInteger() {
        Document doc = new Document("doc-1");
        doc.add(new Field<>("count", 3, FieldType.INT));

        assertEquals(3, doc.get("count", Integer.class));
    }

    @Test
    void testGetWithWrongClassThrows() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));

        assertNotNull(assertThrows(
                ClassCastException.class,
                () -> doc.get("title", Integer.class)
        ));
    }

    @Test
    void testGetWithClassReturnsNullWhenMissing() {
        Document doc = new Document("doc-1");

        assertNull(doc.get("title", String.class));
    }

    @Test
    void testGetWithClassRejectsNullName() {
        Document doc = new Document("doc-1");

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> doc.get(null, String.class)
        );

        assertEquals("Field name", ex.getMessage());
    }

    @Test
    void testGetWithNullClassThrowsWhenFieldIsPresent() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));

        assertNotNull(assertThrows(
                NullPointerException.class,
                () -> doc.get("title", null)
        ));
    }

    @Test
    void testRemoveFieldRemovesEveryMatch() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "a"));
        doc.add(field("body", "text"));
        doc.add(field("tag", "news"));
        doc.add(field("title", "b"));

        doc.removeField("title");

        assertEquals(List.of("body", "tag"), names(doc));
        assertNull(doc.getField("title"));
    }

    @Test
    void testRemoveFieldMissingNameKeepsFields() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));

        doc.removeField("body");

        assertEquals(List.of("title"), names(doc));
    }

    @Test
    void testRemoveFieldRejectsNullName() {
        Document doc = new Document("doc-1");

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> doc.removeField(null)
        );

        assertEquals("Field name", ex.getMessage());
    }

    @Test
    void testClearRemovesAllFields() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));
        doc.add(field("body", "text"));

        doc.clear();

        assertTrue(doc.isEmpty());
        assertEquals(0, doc.size());
        assertNull(doc.get("title"));
    }

    @Test
    void testAddAfterClear() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));
        doc.clear();
        doc.add(field("body", "text"));

        assertEquals(List.of("body"), names(doc));
    }

    @Test
    void testIteratorVisitsFieldsInOrder() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));
        doc.add(field("body", "text"));

        assertEquals(List.of("title", "body"), names(doc));
    }

    @Test
    void testIteratorRejectsRemove() {
        Document doc = new Document("doc-1");
        doc.add(field("title", "hello"));
        Iterator<Field<?>> iterator = doc.iterator();
        iterator.next();

        assertNotNull(assertThrows(
                UnsupportedOperationException.class,
                iterator::remove
        ));
        assertEquals(1, doc.size());
    }

}
