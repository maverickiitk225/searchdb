package searchdb.search;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import searchdb.document.DataType;
import searchdb.document.Document;
import searchdb.document.Field;
import searchdb.document.FieldType;
import searchdb.document.Term;
import searchdb.index.MemoryIndex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class IndexSearcherTest {

    private static final long RANDOM_SEED = 20260304L;

    private static final FieldType STORED_ONLY = new FieldType(
            DataType.STRING, false, false, false, false, true, false);

    private static Document document(String id, Field<?>... fields) {
        Document document = new Document(id);
        for (Field<?> field : fields) {
            document.add(field);
        }
        return document;
    }

    private static Field<String> text(String name, String value) {
        return new Field<>(name, value, FieldType.TEXT);
    }

    private static Field<String> storedText(String name, String value) {
        return new Field<>(name, value, FieldType.STORED_TEXT);
    }

    private static Field<String> keyword(String name, String value) {
        return new Field<>(name, value, FieldType.KEYWORD);
    }

    private static Field<String> storedKeyword(String name, String value) {
        return new Field<>(name, value, FieldType.STORED_KEYWORD);
    }

    private static MemoryIndex indexWith(Document... documents) {
        MemoryIndex index = new MemoryIndex();
        for (Document document : documents) {
            index.addDocument(document);
        }
        return index;
    }

    private static int countToken(String value, String term, boolean tokenized) {
        if (!tokenized) {
            return value.equals(term) ? 1 : 0;
        }

        int count = 0;
        for (String token : value.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (token.equals(term)) {
                count++;
            }
        }
        return count;
    }

    private static List<Integer> scan(
            List<Document> documents,
            String field,
            String term,
            boolean tokenized
    ) {
        List<Integer> hits = new ArrayList<>();
        for (int docId = 0; docId < documents.size(); docId++) {
            int freq = 0;
            for (Field<?> candidate : documents.get(docId).getFields(field)) {
                if (candidate.type().indexed()
                        && candidate.value() instanceof String value) {
                    freq += countToken(value, term, tokenized);
                }
            }
            if (freq > 0) {
                hits.add(docId);
            }
        }
        return hits;
    }

    private static void assertStoredCopy(Document source, Document stored) {
        assertNotNull(stored);
        assertNotSame(source, stored);
        assertEquals(source.id(), stored.id());

        List<Field<?>> expected = new ArrayList<>();
        for (Field<?> field : source) {
            if (field.type().stored()) {
                expected.add(field);
            }
        }
        assertEquals(expected, stored.getFields());
    }

    private static final class OtherQuery extends Query {
        @Override
        public String toString() {
            return "other";
        }
    }

    @Test
    void testNullIndexThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> new IndexSearcher(null)
        );

        assertEquals("Index cannot be null", ex.getMessage());
    }

    @Test
    void testNullQueryThrows() {
        IndexSearcher searcher = new IndexSearcher(new MemoryIndex());

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> searcher.search(null)
        );

        assertEquals("Query cannot be null", ex.getMessage());
    }

    @Test
    void testUnsupportedQueryThrows() {
        IndexSearcher searcher = new IndexSearcher(new MemoryIndex());

        UnsupportedOperationException ex = assertThrows(
                UnsupportedOperationException.class,
                () -> searcher.search(new OtherQuery())
        );

        assertEquals("Unsupported query type: OtherQuery", ex.getMessage());
    }

    @Test
    void testEmptyIndexReturnsNoHits() {
        IndexSearcher searcher = new IndexSearcher(new MemoryIndex());

        assertEquals(List.of(), searcher.search(new TermQuery(new Term("title", "red"))));
    }

    @Test
    void testMissingTermReturnsNoHits() {
        MemoryIndex index = indexWith(document("a", text("title", "blue")));
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(List.of(), searcher.search(new TermQuery(new Term("title", "red"))));
    }

    @Test
    void testTermQueryReturnsDocIdsInAscendingOrder() {
        MemoryIndex index = indexWith(
                document("a", text("title", "red")),
                document("b", text("title", "blue")),
                document("c", text("title", "red"))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(0, 2),
                searcher.search(new TermQuery(new Term("title", "red")))
        );
    }

    @Test
    void testOnlyTheLastDocumentMatches() {
        MemoryIndex index = indexWith(
                document("a", text("title", "blue")),
                document("b", text("title", "red"))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(1),
                searcher.search(new TermQuery(new Term("title", "red")))
        );
    }

    @Test
    void testRepeatedTokenReturnsTheDocumentOnce() {
        MemoryIndex index = indexWith(
                document("a", text("title", "red red red"))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(0),
                searcher.search(new TermQuery(new Term("title", "red")))
        );
    }

    @Test
    void testTokenizedTermMatchesTheLowercasedToken() {
        MemoryIndex index = indexWith(
                document("a", text("title", "Red Shoes"))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(0),
                searcher.search(new TermQuery(new Term("title", "red")))
        );
    }

    @Test
    void testQueryTermIsNotLowercased() {
        MemoryIndex index = indexWith(
                document("a", text("title", "Red Shoes"))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(),
                searcher.search(new TermQuery(new Term("title", "Red")))
        );
    }

    @Test
    void testQueryTermIsNotSplit() {
        MemoryIndex index = indexWith(
                document("a", text("title", "red shoes"))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(),
                searcher.search(new TermQuery(new Term("title", "red shoes")))
        );
    }

    @Test
    void testKeywordTermIsCaseSensitive() {
        MemoryIndex index = indexWith(
                document("a", keyword("brand", "Nike")),
                document("b", keyword("brand", "nike"))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(0),
                searcher.search(new TermQuery(new Term("brand", "Nike")))
        );
        assertEquals(
                List.of(1),
                searcher.search(new TermQuery(new Term("brand", "nike")))
        );
    }

    @Test
    void testSameWordInAnotherFieldIsNotAHit() {
        MemoryIndex index = indexWith(
                document("a", text("title", "blue"), keyword("brand", "red")),
                document("b", text("title", "red"))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(1),
                searcher.search(new TermQuery(new Term("title", "red")))
        );
    }

    @Test
    void testStoredOnlyFieldIsNotFound() {
        MemoryIndex index = indexWith(
                document("a", new Field<>("note", "internal", STORED_ONLY))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(),
                searcher.search(new TermQuery(new Term("note", "internal")))
        );
    }

    @Test
    void testIndexedOnlyFieldIsFound() {
        MemoryIndex index = indexWith(
                document("a", text("title", "red"))
        );
        IndexSearcher searcher = new IndexSearcher(index);

        assertEquals(
                List.of(0),
                searcher.search(new TermQuery(new Term("title", "red")))
        );
        assertTrue(searcher.document(0).isEmpty());
    }

    @Test
    void testSearchResultRejectsModification() {
        MemoryIndex index = indexWith(document("a", text("title", "red")));
        IndexSearcher searcher = new IndexSearcher(index);
        List<Integer> hits = searcher.search(new TermQuery(new Term("title", "red")));

        assertThrows(UnsupportedOperationException.class, () -> hits.add(1));
        assertEquals(List.of(0), hits);
    }

    @Test
    void testMissingTermResultRejectsModification() {
        IndexSearcher searcher = new IndexSearcher(new MemoryIndex());
        List<Integer> hits = searcher.search(new TermQuery(new Term("title", "red")));

        assertThrows(UnsupportedOperationException.class, () -> hits.add(0));
        assertEquals(List.of(), hits);
    }

    @Test
    void testLaterAddDoesNotChangeEarlierResult() {
        MemoryIndex index = indexWith(document("a", text("title", "red")));
        IndexSearcher searcher = new IndexSearcher(index);
        List<Integer> first = searcher.search(new TermQuery(new Term("title", "red")));

        index.addDocument(document("b", text("title", "red")));

        assertEquals(List.of(0), first);
        assertEquals(
                List.of(0, 1),
                searcher.search(new TermQuery(new Term("title", "red")))
        );
    }

    @Test
    void testDocumentReturnsStoredFields() {
        Document source = document(
                "a",
                storedText("title", "Red Shoes"),
                storedKeyword("brand", "Nike")
        );
        IndexSearcher searcher = new IndexSearcher(indexWith(source));

        Document first = searcher.document(0);
        Document second = searcher.document(0);

        assertStoredCopy(source, first);
        assertStoredCopy(source, second);
        assertNotSame(first, second);
    }

    @Test
    void testDocumentPastEndThrows() {
        IndexSearcher searcher = new IndexSearcher(
                indexWith(document("a", text("title", "red")))
        );

        assertThrows(IndexOutOfBoundsException.class, () -> searcher.document(1));
    }

    @Test
    void testNegativeDocumentIdThrows() {
        IndexSearcher searcher = new IndexSearcher(
                indexWith(document("a", text("title", "red")))
        );

        assertThrows(IndexOutOfBoundsException.class, () -> searcher.document(-1));
    }

    @Test
    void testHandWrittenCorpusMatchesStraightScan() {
        List<Document> documents = List.of(
                document(
                        "a",
                        storedText("title", "Red Shoes"),
                        storedKeyword("brand", "Nike"),
                        new Field<>("note", "internal", STORED_ONLY)
                ),
                document(
                        "b",
                        storedText("title", "red red socks"),
                        storedKeyword("brand", "Nike")
                ),
                document(
                        "c",
                        text("title", "Blue Shoes"),
                        keyword("brand", "Adidas")
                )
        );
        MemoryIndex index = indexWith(documents.toArray(Document[]::new));
        IndexSearcher searcher = new IndexSearcher(index);

        assertSearchMatchesScan(searcher, documents, "title", "red", true);
        assertSearchMatchesScan(searcher, documents, "title", "shoes", true);
        assertSearchMatchesScan(searcher, documents, "title", "socks", true);
        assertSearchMatchesScan(searcher, documents, "title", "blue", true);
        assertSearchMatchesScan(searcher, documents, "brand", "Nike", false);
        assertSearchMatchesScan(searcher, documents, "brand", "nike", false);
        assertSearchMatchesScan(searcher, documents, "note", "internal", false);

        assertStoredCopy(documents.get(0), searcher.document(0));
        assertStoredCopy(documents.get(1), searcher.document(1));
        assertTrue(searcher.document(2).isEmpty());
    }

    @Test
    void testRandomCorpusMatchesStraightScan() {
        try {
            assertRandomCorpusMatchesStraightScan(RANDOM_SEED);
        } catch (AssertionError failure) {
            System.out.println("seed=" + RANDOM_SEED);
            throw failure;
        }
    }

    private static void assertRandomCorpusMatchesStraightScan(long seed) {
        Random random = new Random(seed);
        String[] words = {"Red", "red", "Shoes", "blue", "a"};
        List<Document> documents = new ArrayList<>();
        MemoryIndex index = new MemoryIndex();

        for (int i = 0; i < 25; i++) {
            int tokenCount = random.nextInt(5);
            StringBuilder title = new StringBuilder();
            for (int token = 0; token < tokenCount; token++) {
                if (token > 0) {
                    title.append(random.nextBoolean() ? " " : "  ");
                }
                title.append(words[random.nextInt(words.length)]);
            }

            Document document = new Document("doc-" + i);
            document.add(storedText("title", title.toString()));
            if (random.nextBoolean()) {
                document.add(storedKeyword(
                        "brand",
                        random.nextBoolean() ? "Nike" : "nike"
                ));
            }
            if (random.nextInt(4) == 0) {
                document.add(new Field<>("note", "n" + i, STORED_ONLY));
            }

            index.addDocument(document);
            documents.add(document);
        }

        IndexSearcher searcher = new IndexSearcher(index);
        for (String word : words) {
            assertSearchMatchesScan(
                    searcher,
                    documents,
                    "title",
                    word.toLowerCase(Locale.ROOT),
                    true
            );
            assertSearchMatchesScan(searcher, documents, "title", word, true);
        }
        assertSearchMatchesScan(searcher, documents, "brand", "Nike", false);
        assertSearchMatchesScan(searcher, documents, "brand", "nike", false);

        for (int i = 0; i < documents.size(); i++) {
            assertStoredCopy(documents.get(i), searcher.document(i));
        }
    }

    private static void assertSearchMatchesScan(
            IndexSearcher searcher,
            List<Document> documents,
            String field,
            String term,
            boolean tokenized
    ) {
        assertEquals(
                scan(documents, field, term, tokenized),
                searcher.search(new TermQuery(new Term(field, term))),
                field + ":" + term
        );
    }
}
