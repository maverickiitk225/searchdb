package searchdb.index;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import searchdb.document.DataType;
import searchdb.document.Document;
import searchdb.document.Field;
import searchdb.document.FieldType;
import searchdb.document.Term;
import searchdb.util.BytesRef;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class MemoryIndexTest {

    private static final long RANDOM_SEED = 20260303L;

    private static final FieldType STORED_ONLY = new FieldType(
            DataType.STRING, false, false, false, false, true, false);

    private static final FieldType STORED_INT = new FieldType(
            DataType.INTEGER, false, false, false, false, true, false);

    private static final FieldType NORMS_KEYWORD = new FieldType(
            DataType.STRING, true, false, false, true, false, false);

    private static final FieldType DOC_VALUES_INT = new FieldType(
            DataType.INTEGER, false, false, false, false, false, true);

    private static final FieldType DOC_VALUES_FLOAT = new FieldType(
            DataType.FLOAT, false, false, false, false, false, true);

    private static final FieldType DOC_VALUES_DOUBLE = new FieldType(
            DataType.DOUBLE, false, false, false, false, false, true);

    private static final FieldType DOC_VALUES_BOOLEAN = new FieldType(
            DataType.BOOLEAN, false, false, false, false, false, true);

    private static final FieldType DOC_VALUES_STRING = new FieldType(
            DataType.STRING, false, false, false, false, false, true);

    private static final FieldType DOC_VALUES_BINARY = new FieldType(
            DataType.BINARY, false, false, false, false, false, true);

    private static final FieldType INDEXED_DOC_VALUES_TEXT = new FieldType(
            DataType.STRING, true, true, true, true, false, true);

    private record Posting(int docId, int freq) {
    }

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

    private static List<Posting> readPostings(MemoryIndex index, Term term) {
        PostingsEnum postings = index.postings(term);
        assertNotNull(postings, term.toString());
        assertEquals(index.docFreq(term), postings.cost(), term.toString());

        List<Posting> hits = new ArrayList<>();
        int previous = -1;
        int docId = postings.nextDoc();
        while (docId != PostingsEnum.NO_MORE_DOCS) {
            assertTrue(docId > previous, term.toString());
            hits.add(new Posting(docId, postings.freq()));
            previous = docId;
            docId = postings.nextDoc();
        }

        long total = 0;
        for (Posting hit : hits) {
            total += hit.freq();
        }
        assertEquals(index.docFreq(term), hits.size(), term.toString());
        assertEquals(index.totalTermFreq(term), total, term.toString());
        return hits;
    }

    private static List<Term> readTerms(MemoryIndex index, String field) {
        TermsEnum terms = index.terms(field);
        assertNotNull(terms, field);

        List<Term> result = new ArrayList<>();
        while (terms.next()) {
            Term term = terms.term();
            assertEquals(field, term.field(), term.toString());
            if (!result.isEmpty()) {
                assertTrue(
                        result.get(result.size() - 1).compareTo(term) < 0,
                        term.toString()
                );
            }
            result.add(term);
        }

        assertFalse(terms.next(), field);
        return result;
    }

    private static List<Term> sortedScanTerms(
            List<Document> documents,
            String field,
            boolean tokenized
    ) {
        List<Term> terms = new ArrayList<>(scanTerms(documents, field, tokenized));
        terms.sort(Comparator.naturalOrder());
        return terms;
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

    private static List<Posting> scan(
            List<Document> documents,
            String field,
            String term,
            boolean tokenized
    ) {
        List<Posting> hits = new ArrayList<>();
        for (int docId = 0; docId < documents.size(); docId++) {
            int freq = 0;
            for (Field<?> candidate : documents.get(docId).getFields(field)) {
                if (candidate.type().indexed()
                        && candidate.value() instanceof String value) {
                    freq += countToken(value, term, tokenized);
                }
            }
            if (freq > 0) {
                hits.add(new Posting(docId, freq));
            }
        }
        return hits;
    }

    private static int scanFieldLength(Document document, String field) {
        int length = 0;

        for (Field<?> candidate : document.getFields(field)) {
            if (!candidate.type().norms()
                    || !(candidate.value() instanceof String value)) {
                continue;
            }

            if (!candidate.type().tokenized()) {
                length++;
                continue;
            }

            for (String token : value.toLowerCase(Locale.ROOT).split("\\s+")) {
                if (!token.isEmpty()) {
                    length++;
                }
            }
        }

        return length;
    }

    private static Set<Term> scanTerms(
            List<Document> documents,
            String field,
            boolean tokenized
    ) {
        Set<Term> terms = new HashSet<>();
        for (Document document : documents) {
            for (Field<?> candidate : document.getFields(field)) {
                if (!candidate.type().indexed()
                        || !(candidate.value() instanceof String value)) {
                    continue;
                }
                if (!tokenized) {
                    terms.add(new Term(field, value));
                    continue;
                }
                for (String token : value.toLowerCase(Locale.ROOT).split("\\s+")) {
                    if (!token.isEmpty()) {
                        terms.add(new Term(field, token));
                    }
                }
            }
        }
        return terms;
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

    @Test
    void testNewIndexHasNoDocuments() {
        MemoryIndex index = new MemoryIndex();

        assertEquals(0, index.numDocs());
        assertEquals(0, index.numTerms());
    }

    @Test
    void testMissingTermIsAbsent() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));
        Term missing = new Term("title", "blue");

        assertNull(index.postings(missing));
        assertEquals(0, index.docFreq(missing));
        assertEquals(0L, index.totalTermFreq(missing));
        assertFalse(index.containsTerm(missing));
    }

    @Test
    void testUnknownExternalIdReturnsNull() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));

        assertNull(index.document("missing"));
    }

    @Test
    void testAddDocumentAssignsIncreasingIds() {
        MemoryIndex index = new MemoryIndex();

        assertEquals(0, index.addDocument(document("a")));
        assertEquals(1, index.addDocument(document("b", keyword("title", "red"))));
        assertEquals(2, index.numDocs());
    }

    @Test
    void testEmptyDocumentIsStoredWithoutTerms() {
        MemoryIndex index = new MemoryIndex();

        assertEquals(0, index.addDocument(document("a")));

        assertEquals(0, index.numTerms());
        Document stored = index.document(0);
        assertEquals("a", stored.id());
        assertTrue(stored.isEmpty());
        assertEquals("a", index.document("a").id());
    }

    @Test
    void testKeywordIsOneExactTerm() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("brand", "Red Shoes")));
        Term term = new Term("brand", "Red Shoes");

        assertTrue(index.containsTerm(term));
        assertEquals(List.of(new Posting(0, 1)), readPostings(index, term));
        assertFalse(index.containsTerm(new Term("brand", "red")));
        assertFalse(index.containsTerm(new Term("brand", "Red")));
        assertFalse(index.containsTerm(new Term("brand", "Shoes")));
        assertEquals(1, index.numTerms());
    }

    @Test
    void testTokenizedFieldSplitsAndLowercases() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "Red Shoes")));

        assertEquals(
                List.of(new Posting(0, 1)),
                readPostings(index, new Term("title", "red"))
        );
        assertEquals(
                List.of(new Posting(0, 1)),
                readPostings(index, new Term("title", "shoes"))
        );
        assertFalse(index.containsTerm(new Term("title", "Red")));
        assertFalse(index.containsTerm(new Term("title", "Red Shoes")));
        assertEquals(2, index.numTerms());
    }

    @Test
    void testRepeatedTokenCountsInsideOneDocument() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red red shoes")));
        Term red = new Term("title", "red");

        assertEquals(List.of(new Posting(0, 2)), readPostings(index, red));
        assertEquals(1, index.docFreq(red));
        assertEquals(2L, index.totalTermFreq(red));
        assertEquals(
                List.of(new Posting(0, 1)),
                readPostings(index, new Term("title", "shoes"))
        );
    }

    @Test
    void testRepeatedFieldAddsToTermFrequency() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                keyword("tag", "red"),
                keyword("tag", "red")
        ));
        Term red = new Term("tag", "red");

        assertEquals(List.of(new Posting(0, 2)), readPostings(index, red));
        assertEquals(1, index.numTerms());
    }

    @Test
    void testSameWordInDifferentFieldsIsDifferentTerms() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                keyword("title", "red"),
                keyword("body", "red")
        ));

        assertEquals(
                List.of(new Posting(0, 1)),
                readPostings(index, new Term("title", "red"))
        );
        assertEquals(
                List.of(new Posting(0, 1)),
                readPostings(index, new Term("body", "red"))
        );
        assertEquals(2, index.numTerms());
    }

    @Test
    void testWhitespaceAroundTokensIsNotATerm() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "  red  shoes  ")));

        assertEquals(
                List.of(new Posting(0, 1)),
                readPostings(index, new Term("title", "red"))
        );
        assertEquals(
                List.of(new Posting(0, 1)),
                readPostings(index, new Term("title", "shoes"))
        );
        assertFalse(index.containsTerm(new Term("title", "")));
        assertEquals(2, index.numTerms());
    }

    @Test
    void testWhitespaceOnlyTextAddsNoTerms() {
        MemoryIndex index = new MemoryIndex();

        assertEquals(0, index.addDocument(document("a", text("title", "   "))));

        assertEquals(1, index.numDocs());
        assertEquals(0, index.numTerms());
        assertFalse(index.containsTerm(new Term("title", "")));
    }

    @Test
    void testEmptyKeywordIsIndexed() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "")));
        Term empty = new Term("title", "");

        assertEquals(List.of(new Posting(0, 1)), readPostings(index, empty));
    }

    @Test
    void testPunctuationStaysAttachedToTheToken() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red, shoes")));

        assertTrue(index.containsTerm(new Term("title", "red,")));
        assertFalse(index.containsTerm(new Term("title", "red")));
        assertTrue(index.containsTerm(new Term("title", "shoes")));
    }

    @Test
    void testTermFrequencyAddsAcrossDocuments() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red red")));
        index.addDocument(document("b", text("title", "blue")));
        index.addDocument(document("c", text("title", "red")));
        Term red = new Term("title", "red");

        assertEquals(
                List.of(new Posting(0, 2), new Posting(2, 1)),
                readPostings(index, red)
        );
        assertEquals(2, index.docFreq(red));
        assertEquals(3L, index.totalTermFreq(red));
        assertEquals(2, index.numTerms());
    }

    @Test
    void testStoredTextKeepsOriginalValue() {
        MemoryIndex index = new MemoryIndex();
        Document source = document("a", storedText("title", "Red Shoes"));
        index.addDocument(source);

        Document stored = index.document("a");
        assertEquals("Red Shoes", stored.get("title"));
        assertEquals(List.of(storedText("title", "Red Shoes")), stored.getFields());
        assertTrue(index.containsTerm(new Term("title", "red")));
        assertFalse(index.containsTerm(new Term("title", "Red")));
    }

    @Test
    void testIndexedFieldIsOmittedWhenNotStored() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red")));

        Document stored = index.document(0);
        assertEquals("a", stored.id());
        assertTrue(stored.isEmpty());
        assertTrue(index.containsTerm(new Term("title", "red")));
    }

    @Test
    void testStoredOnlyFieldIsNotSearchable() {
        MemoryIndex index = new MemoryIndex();
        Field<String> note = new Field<>("note", "internal", STORED_ONLY);
        index.addDocument(document("a", note));

        assertEquals(0, index.numTerms());
        assertFalse(index.containsTerm(new Term("note", "internal")));
        assertEquals(List.of(note), index.document("a").getFields());
    }

    @Test
    void testStoredIntegerIsReturnedAndNotIndexed() {
        MemoryIndex index = new MemoryIndex();
        Field<Integer> price = new Field<>("price", 500, STORED_INT);
        index.addDocument(document("a", price));

        assertEquals(0, index.numTerms());
        assertEquals(500, index.document(0).get("price"));
        assertEquals(List.of(price), index.document("a").getFields());
    }

    @Test
    void testStoredFieldsKeepSourceOrder() {
        MemoryIndex index = new MemoryIndex();
        Field<String> title = storedText("title", "Red Shoes");
        Field<String> brand = storedKeyword("brand", "Nike");
        Field<String> note = new Field<>("note", "internal", STORED_ONLY);
        index.addDocument(document("a", title, text("body", "ignored"), brand, note));

        assertEquals(List.of(title, brand, note), index.document(0).getFields());
        assertTrue(index.containsTerm(new Term("body", "ignored")));
    }

    @Test
    void testEachDocumentLookupReturnsANewCopy() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", storedKeyword("title", "red")));

        Document first = index.document(0);
        Document second = index.document("a");
        first.add(storedKeyword("extra", "x"));

        assertNotSame(first, second);
        assertEquals(List.of(storedKeyword("title", "red")), second.getFields());
        assertEquals(
                List.of(storedKeyword("title", "red")),
                index.document(0).getFields()
        );
    }

    @Test
    void testLaterChangesToSourceAreNotIndexed() {
        MemoryIndex index = new MemoryIndex();
        Document source = document("a", storedText("title", "red"));
        index.addDocument(source);
        source.add(storedText("title", "blue"));
        source.clear();

        assertFalse(index.containsTerm(new Term("title", "blue")));
        assertTrue(index.containsTerm(new Term("title", "red")));
        assertEquals("red", index.document(0).get("title"));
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
        MemoryIndex index = new MemoryIndex();
        for (Document document : documents) {
            index.addDocument(document);
        }

        assertEquals(
                List.of(new Posting(0, 1), new Posting(1, 2)),
                readPostings(index, new Term("title", "red"))
        );
        assertEquals(
                List.of(new Posting(0, 1), new Posting(2, 1)),
                readPostings(index, new Term("title", "shoes"))
        );
        assertEquals(
                List.of(new Posting(1, 1)),
                readPostings(index, new Term("title", "socks"))
        );
        assertEquals(
                List.of(new Posting(2, 1)),
                readPostings(index, new Term("title", "blue"))
        );
        assertEquals(
                List.of(new Posting(0, 1), new Posting(1, 1)),
                readPostings(index, new Term("brand", "Nike"))
        );
        assertNull(index.postings(new Term("brand", "nike")));
        assertFalse(index.containsTerm(new Term("note", "internal")));

        Set<Term> expected = new HashSet<>();
        expected.addAll(scanTerms(documents, "title", true));
        expected.addAll(scanTerms(documents, "brand", false));
        assertEquals(6, expected.size());
        assertEquals(expected.size(), index.numTerms());
        for (Term term : expected) {
            boolean tokenized = term.field().equals("title");
            assertEquals(
                    scan(documents, term.field(), term.text(), tokenized),
                    readPostings(index, term),
                    term.toString()
            );
        }

        assertStoredCopy(documents.get(0), index.document(0));
        assertStoredCopy(documents.get(1), index.document("b"));
        Document third = index.document("c");
        assertEquals("c", third.id());
        assertTrue(third.isEmpty());

        for (int i = 0; i < documents.size(); i++) {
            assertEquals(scanFieldLength(documents.get(i), "title"), index.fieldLength("title", i));
            assertEquals(scanFieldLength(documents.get(i), "brand"), index.fieldLength("brand", i));
            assertEquals(scanFieldLength(documents.get(i), "note"), index.fieldLength("note", i));
        }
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

            assertEquals(i, index.addDocument(document), "seed=" + seed);
            documents.add(document);
        }

        Set<Term> expected = new HashSet<>();
        expected.addAll(scanTerms(documents, "title", true));
        expected.addAll(scanTerms(documents, "brand", false));
        assertEquals(expected.size(), index.numTerms(), "seed=" + seed);

        for (Term term : expected) {
            boolean tokenized = term.field().equals("title");
            assertEquals(
                    scan(documents, term.field(), term.text(), tokenized),
                    readPostings(index, term),
                    term + " seed=" + seed
            );
        }

        for (int i = 0; i < documents.size(); i++) {
            assertStoredCopy(documents.get(i), index.document(i));
            assertStoredCopy(documents.get(i), index.document(documents.get(i).id()));
            assertEquals(
                    scanFieldLength(documents.get(i), "title"),
                    index.fieldLength("title", i),
                    "title seed=" + seed
            );
            assertEquals(
                    scanFieldLength(documents.get(i), "brand"),
                    index.fieldLength("brand", i),
                    "brand seed=" + seed
            );
            assertEquals(
                    scanFieldLength(documents.get(i), "note"),
                    index.fieldLength("note", i),
                    "note seed=" + seed
            );
        }
    }

    @Test
    void testNullDocumentThrows() {
        MemoryIndex index = new MemoryIndex();

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> index.addDocument(null)
        );

        assertEquals("Document", ex.getMessage());
        assertEquals(0, index.numDocs());
    }

    @Test
    void testDuplicateIdThrowsAndLeavesIndexUnchanged() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));
        Document duplicate = document("a", keyword("title", "blue"));

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> index.addDocument(duplicate)
        );

        assertEquals("Duplicate document ID: a", ex.getMessage());
        assertEquals(1, index.numDocs());
        assertEquals(1, index.numTerms());
        assertTrue(index.containsTerm(new Term("title", "red")));
        assertFalse(index.containsTerm(new Term("title", "blue")));
        assertEquals("a", index.document(0).id());
    }

    @Test
    void testIndexedIntegerThrowsAndAddsNothing() {
        MemoryIndex index = new MemoryIndex();
        Document document = document("a", new Field<>("price", 5, FieldType.INT));

        UnsupportedOperationException ex = assertThrows(
                UnsupportedOperationException.class,
                () -> index.addDocument(document)
        );

        assertEquals("Unsupported indexed data type: INTEGER", ex.getMessage());
        assertEquals(0, index.numDocs());
        assertEquals(0, index.numTerms());
        assertNull(index.document("a"));
    }

    @Test
    void testIndexedIntegerAmongTextDoesNotCommitEarlierTerms() {
        MemoryIndex index = new MemoryIndex();
        Document document = document(
                "a",
                text("title", "red"),
                new Field<>("price", 5, FieldType.INT)
        );

        assertThrows(UnsupportedOperationException.class, () -> index.addDocument(document));

        assertEquals(0, index.numDocs());
        assertEquals(0, index.numTerms());
        assertFalse(index.containsTerm(new Term("title", "red")));
    }

    @Test
    void testDocumentIdPastEndThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a"));

        assertThrows(IndexOutOfBoundsException.class, () -> index.document(1));
    }

    @Test
    void testNegativeDocumentIdThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a"));

        assertThrows(IndexOutOfBoundsException.class, () -> index.document(-1));
    }

    @Test
    void testNullPostingsTermThrows() {
        MemoryIndex index = new MemoryIndex();

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> index.postings(null)
        );

        assertEquals("Term", ex.getMessage());
    }

    @Test
    void testNullDocFreqTermThrows() {
        MemoryIndex index = new MemoryIndex();

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> index.docFreq(null)
        );

        assertEquals("Term", ex.getMessage());
    }

    @Test
    void testNullTotalTermFreqTermThrows() {
        MemoryIndex index = new MemoryIndex();

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> index.totalTermFreq(null)
        );

        assertEquals("Term", ex.getMessage());
    }

    @Test
    void testNullContainsTermThrows() {
        MemoryIndex index = new MemoryIndex();

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> index.containsTerm(null)
        );

        assertEquals("Term", ex.getMessage());
    }

    @Test
    void testTextFieldLengthCountsTokens() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "the cat sat")));

        assertEquals(3, index.fieldLength("title", 0));
    }

    @Test
    void testSingleTokenFieldLengthIsOne() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "cat")));

        assertEquals(1, index.fieldLength("title", 0));
    }

    @Test
    void testRepeatedTokenCountsTowardFieldLength() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "the the")));

        assertEquals(2, index.fieldLength("title", 0));
    }

    @Test
    void testWhitespaceOnlyTextHasZeroFieldLength() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "   ")));

        assertEquals(0, index.fieldLength("title", 0));
    }

    @Test
    void testEmptyDocumentFieldLengthIsZero() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a"));

        assertEquals(0, index.fieldLength("title", 0));
    }

    @Test
    void testRepeatedFieldSumsFieldLength() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                text("title", "hello world"),
                text("title", "hello")
        ));

        assertEquals(3, index.fieldLength("title", 0));
    }

    @Test
    void testDifferentFieldsHaveSeparateLengths() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                text("title", "red shoes"),
                text("body", "red")
        ));

        assertEquals(2, index.fieldLength("title", 0));
        assertEquals(1, index.fieldLength("body", 0));
    }

    @Test
    void testMissingFieldHasZeroLength() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("body", "red shoes")));

        assertEquals(0, index.fieldLength("title", 0));
    }

    @Test
    void testLaterDocumentWithoutFieldReadsZero() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red shoes")));
        index.addDocument(document("b", text("body", "blue")));

        assertEquals(2, index.fieldLength("title", 0));
        assertEquals(0, index.fieldLength("title", 1));
    }

    @Test
    void testFieldLengthAtLastAddedDocument() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red shoes")));
        index.addDocument(document("b"));
        index.addDocument(document("c"));
        index.addDocument(document("d"));
        int last = index.addDocument(document("e", text("title", "a b c d")));

        assertEquals(4, last);
        assertEquals(2, index.fieldLength("title", 0));
        assertEquals(0, index.fieldLength("title", 3));
        assertEquals(4, index.fieldLength("title", last));
    }

    @Test
    void testKeywordFieldHasZeroLength() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("brand", "Red Shoes")));

        assertTrue(index.containsTerm(new Term("brand", "Red Shoes")));
        assertEquals(0, index.fieldLength("brand", 0));
    }

    @Test
    void testStoredTextFieldLengthCountsTokens() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", storedText("title", "Red Shoes")));

        assertEquals("Red Shoes", index.document(0).get("title"));
        assertEquals(2, index.fieldLength("title", 0));
    }

    @Test
    void testStoredOnlyFieldHasZeroLength() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("note", "internal", STORED_ONLY)));

        assertEquals("internal", index.document(0).get("note"));
        assertEquals(0, index.numTerms());
        assertEquals(0, index.fieldLength("note", 0));
    }

    @Test
    void testNormsKeywordCountsOneToken() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("brand", "Red Shoes", NORMS_KEYWORD)));

        assertTrue(index.containsTerm(new Term("brand", "Red Shoes")));
        assertEquals(1, index.fieldLength("brand", 0));
    }

    @Test
    void testEmptyNormsKeywordCountsOneToken() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("brand", "", NORMS_KEYWORD)));

        assertEquals(1, index.fieldLength("brand", 0));
    }

    @Test
    void testDuplicateIdLeavesFieldLengthUnchanged() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red shoes")));
        Document duplicate = document("a", text("title", "a b c"));

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> index.addDocument(duplicate)
        );

        assertEquals("Duplicate document ID: a", ex.getMessage());
        assertEquals(2, index.fieldLength("title", 0));
    }

    @Test
    void testFailedAddDoesNotStoreFieldLength() {
        MemoryIndex index = new MemoryIndex();
        Document document = document(
                "a",
                text("title", "red shoes"),
                new Field<>("price", 5, FieldType.INT)
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> index.addDocument(document)
        );

        assertEquals(0, index.addDocument(document("b", text("body", "blue"))));
        assertEquals(0, index.fieldLength("title", 0));
        assertEquals(1, index.fieldLength("body", 0));
    }

    @Test
    void testFieldLengthOnEmptyIndexThrows() {
        MemoryIndex index = new MemoryIndex();

        assertThrows(IndexOutOfBoundsException.class, () -> index.fieldLength("title", 0));
    }

    @Test
    void testFieldLengthPastEndThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red")));

        assertThrows(IndexOutOfBoundsException.class, () -> index.fieldLength("title", 1));
    }

    @Test
    void testNegativeFieldLengthDocIdThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red")));

        assertThrows(IndexOutOfBoundsException.class, () -> index.fieldLength("title", -1));
    }

    @Test
    void testNullFieldLengthNameThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red")));

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> index.fieldLength(null, 0)
        );

        assertEquals("Field", ex.getMessage());
    }

    @Test
    void testNullExternalIdThrows() {
        MemoryIndex index = new MemoryIndex();

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> index.document((String) null)
        );

        assertEquals("Document ID", ex.getMessage());
    }

    @Test
    void testEmptyIndexTermsAreExhausted() {
        MemoryIndex index = new MemoryIndex();

        assertEquals(List.of(), readTerms(index, "title"));
    }

    @Test
    void testMissingFieldReturnsNoTerms() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));

        assertEquals(List.of(), readTerms(index, "brand"));
    }

    @Test
    void testEmptyFieldNameReturnsNoTerms() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));

        assertEquals(List.of(), readTerms(index, ""));
    }

    @Test
    void testSingleTerm() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));

        assertEquals(List.of(new Term("title", "red")), readTerms(index, "title"));
    }

    @Test
    void testRepeatedTokenIsListedOnce() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red red")));
        index.addDocument(document("b", text("title", "red")));

        assertEquals(List.of(new Term("title", "red")), readTerms(index, "title"));
    }

    @Test
    void testTermsAreSortedByUnsignedBytes() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "b")));
        index.addDocument(document("b", keyword("title", "")));
        index.addDocument(document("c", keyword("title", "aa")));
        index.addDocument(document("d", keyword("title", "\u00ff")));
        index.addDocument(document("e", keyword("title", "B")));
        index.addDocument(document("f", keyword("title", "a")));

        assertEquals(
                List.of(
                        new Term("title", ""),
                        new Term("title", "B"),
                        new Term("title", "a"),
                        new Term("title", "aa"),
                        new Term("title", "b"),
                        new Term("title", "\u00ff")
                ),
                readTerms(index, "title")
        );
    }

    @Test
    void testSameWordInDifferentFieldsStaysInItsField() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                keyword("title", "red"),
                keyword("brand", "red")
        ));

        assertEquals(List.of(new Term("title", "red")), readTerms(index, "title"));
        assertEquals(List.of(new Term("brand", "red")), readTerms(index, "brand"));
    }

    @Test
    void testTokenizedFieldIsLowercased() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "Red Shoes")));

        assertEquals(
                List.of(new Term("title", "red"), new Term("title", "shoes")),
                readTerms(index, "title")
        );
    }

    @Test
    void testStoredOnlyFieldHasNoTerms() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("note", "internal", STORED_ONLY)));

        assertEquals(List.of(), readTerms(index, "note"));
    }

    @Test
    void testWhitespaceOnlyTextHasNoTerms() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "   ")));

        assertEquals(List.of(), readTerms(index, "title"));
    }

    @Test
    void testTermIteratorsAreIndependent() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red shoes")));

        TermsEnum first = index.terms("title");
        TermsEnum second = index.terms("title");

        assertTrue(first.next());
        assertEquals(new Term("title", "red"), first.term());
        assertTrue(second.next());
        assertEquals(new Term("title", "red"), second.term());
        assertTrue(second.next());
        assertEquals(new Term("title", "shoes"), second.term());
        assertFalse(second.next());
        assertEquals(new Term("title", "red"), first.term());
    }

    @Test
    void testTermsReuseTheStoredTerm() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));

        TermsEnum first = index.terms("title");
        TermsEnum second = index.terms("title");

        assertTrue(first.next());
        assertTrue(second.next());
        assertSame(first.term(), second.term());
    }

    @Test
    void testLaterAddIsInvisibleToAnExistingTermsIterator() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));

        TermsEnum terms = index.terms("title");
        index.addDocument(document("b", keyword("title", "blue")));
        index.addDocument(document("c", keyword("brand", "nike")));

        assertTrue(terms.next());
        assertEquals(new Term("title", "red"), terms.term());
        assertFalse(terms.next());
        assertEquals(3, index.numTerms());
    }

    @Test
    void testNewTermsCallSeesTermsAddedLater() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));
        index.addDocument(document("b", keyword("title", "blue")));

        assertEquals(
                List.of(new Term("title", "blue"), new Term("title", "red")),
                readTerms(index, "title")
        );
    }

    @Test
    void testHandWrittenTermsMatchStraightScan() {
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
        MemoryIndex index = new MemoryIndex();
        for (Document document : documents) {
            index.addDocument(document);
        }

        assertEquals(
                sortedScanTerms(documents, "title", true),
                readTerms(index, "title")
        );
        assertEquals(
                sortedScanTerms(documents, "brand", false),
                readTerms(index, "brand")
        );
        assertEquals(
                sortedScanTerms(documents, "note", false),
                readTerms(index, "note")
        );
    }

    @Test
    void testRandomTermsMatchStraightScan() {
        try {
            assertRandomTermsMatchStraightScan(RANDOM_SEED);
        } catch (AssertionError failure) {
            System.out.println("seed=" + RANDOM_SEED);
            throw failure;
        }
    }

    private static void assertRandomTermsMatchStraightScan(long seed) {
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

            assertEquals(i, index.addDocument(document), "seed=" + seed);
            documents.add(document);
        }

        assertEquals(
                sortedScanTerms(documents, "title", true),
                readTerms(index, "title"),
                "title seed=" + seed
        );
        assertEquals(
                sortedScanTerms(documents, "brand", false),
                readTerms(index, "brand"),
                "brand seed=" + seed
        );
        assertEquals(
                sortedScanTerms(documents, "note", false),
                readTerms(index, "note"),
                "note seed=" + seed
        );
    }

    @Test
    void testNullTermsFieldThrows() {
        MemoryIndex index = new MemoryIndex();

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> index.terms(null)
        );

        assertEquals("Field", ex.getMessage());
    }

    @Test
    void testTermBeforeNextThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));
        TermsEnum terms = index.terms("title");

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                terms::term
        );

        assertEquals("Iterator is not positioned on a term", ex.getMessage());
        assertTrue(terms.next());
        assertEquals(new Term("title", "red"), terms.term());
    }

    private record ExpectedDocValue(DataType type, Object value) {
    }

    private static ExpectedDocValue scanDocValue(Document document, String field) {
        ExpectedDocValue found = null;
        for (Field<?> candidate : document.getFields(field)) {
            if (!candidate.type().docValues()) {
                continue;
            }
            assertNull(found, field);
            found = new ExpectedDocValue(
                    candidate.type().dataType(),
                    candidate.value()
            );
        }
        return found;
    }

    private static void assertDocValue(ExpectedDocValue expected, DocValues values) {
        switch (expected.type()) {
            case INTEGER -> assertEquals(expected.value(), values.intValue());
            case FLOAT -> assertEquals(
                    0,
                    Float.compare((Float) expected.value(), values.floatValue())
            );
            case DOUBLE -> assertEquals(
                    0,
                    Double.compare((Double) expected.value(), values.doubleValue())
            );
            case BOOLEAN -> assertEquals(expected.value(), values.booleanValue());
            case STRING -> assertEquals(expected.value(), values.stringValue());
            case BINARY -> assertEquals(expected.value(), values.binaryValue());
        }
    }

    private static void assertDocValueColumn(
            MemoryIndex index,
            List<Document> documents,
            String field
    ) {
        boolean any = false;
        for (Document document : documents) {
            if (scanDocValue(document, field) != null) {
                any = true;
                break;
            }
        }

        DocValues values = index.docValues(field);
        if (!any) {
            assertNull(values, field);
            return;
        }

        assertNotNull(values, field);
        for (int docId = 0; docId < documents.size(); docId++) {
            ExpectedDocValue expected = scanDocValue(documents.get(docId), field);
            if (expected == null) {
                assertFalse(values.advanceExact(docId), field + " doc " + docId);
                assertEquals(docId, values.docId(), field);
                continue;
            }
            assertEquals(expected.type(), values.type(), field);
            assertTrue(values.advanceExact(docId), field + " doc " + docId);
            assertEquals(docId, values.docId(), field);
            assertDocValue(expected, values);
        }
    }

    @Test
    void testIntDocValueRoundTrips() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 12, DOC_VALUES_INT)));

        DocValues values = index.docValues("price");

        assertNotNull(values);
        assertEquals(DataType.INTEGER, values.type());
        assertEquals(-1, values.docId());
        assertTrue(values.advanceExact(0));
        assertEquals(0, values.docId());
        assertEquals(12, values.intValue());
    }

    @Test
    void testZeroIntDocValueIsPresent() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 0, DOC_VALUES_INT)));

        DocValues values = index.docValues("price");

        assertTrue(values.advanceExact(0));
        assertEquals(0, values.intValue());
    }

    @Test
    void testMinAndMaxIntDocValues() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                new Field<>("price", Integer.MIN_VALUE, DOC_VALUES_INT)
        ));
        index.addDocument(document(
                "b",
                new Field<>("price", Integer.MAX_VALUE, DOC_VALUES_INT)
        ));

        DocValues values = index.docValues("price");

        assertTrue(values.advanceExact(0));
        assertEquals(Integer.MIN_VALUE, values.intValue());
        assertTrue(values.advanceExact(1));
        assertEquals(Integer.MAX_VALUE, values.intValue());
    }

    @Test
    void testFloatDocValueRoundTrips() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("weight", 1.5f, DOC_VALUES_FLOAT)));
        index.addDocument(document("b", new Field<>("weight", Float.NaN, DOC_VALUES_FLOAT)));

        DocValues values = index.docValues("weight");

        assertEquals(DataType.FLOAT, values.type());
        assertTrue(values.advanceExact(0));
        assertEquals(0, Float.compare(1.5f, values.floatValue()));
        assertTrue(values.advanceExact(1));
        assertEquals(0, Float.compare(Float.NaN, values.floatValue()));
    }

    @Test
    void testDoubleDocValueRoundTrips() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("rating", 2.5d, DOC_VALUES_DOUBLE)));
        index.addDocument(document("b", new Field<>("rating", Double.NaN, DOC_VALUES_DOUBLE)));

        DocValues values = index.docValues("rating");

        assertEquals(DataType.DOUBLE, values.type());
        assertTrue(values.advanceExact(0));
        assertEquals(0, Double.compare(2.5d, values.doubleValue()));
        assertTrue(values.advanceExact(1));
        assertEquals(0, Double.compare(Double.NaN, values.doubleValue()));
    }

    @Test
    void testBooleanDocValueRoundTrips() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("inStock", true, DOC_VALUES_BOOLEAN)));

        DocValues values = index.docValues("inStock");

        assertEquals(DataType.BOOLEAN, values.type());
        assertTrue(values.advanceExact(0));
        assertTrue(values.booleanValue());
    }

    @Test
    void testFalseBooleanDocValueIsPresent() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("inStock", false, DOC_VALUES_BOOLEAN)));
        index.addDocument(document("b", text("title", "red")));

        DocValues values = index.docValues("inStock");

        assertTrue(values.advanceExact(0));
        assertFalse(values.booleanValue());
        assertFalse(values.advanceExact(1));
    }

    @Test
    void testEmptyStringDocValueIsPresent() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("label", "", DOC_VALUES_STRING)));

        DocValues values = index.docValues("label");

        assertTrue(values.advanceExact(0));
        assertEquals("", values.stringValue());
    }

    @Test
    void testStringDocValueKeepsOriginalText() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("label", "Red", DOC_VALUES_STRING)));

        DocValues values = index.docValues("label");

        assertEquals(DataType.STRING, values.type());
        assertTrue(values.advanceExact(0));
        assertEquals("Red", values.stringValue());
    }

    @Test
    void testBinaryDocValueCopiesTheSlice() {
        byte[] bytes = {9, 1, 2, 9};
        BytesRef slice = new BytesRef(bytes, 1, 2);
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("code", slice, DOC_VALUES_BINARY)));
        bytes[1] = 7;

        DocValues values = index.docValues("code");

        assertEquals(DataType.BINARY, values.type());
        assertTrue(values.advanceExact(0));
        assertEquals(new BytesRef(new byte[] {1, 2}), values.binaryValue());
    }

    @Test
    void testBinaryDocValueReadIsIndependent() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                new Field<>("code", new BytesRef(new byte[] {1, 2}), DOC_VALUES_BINARY)
        ));

        DocValues values = index.docValues("code");
        assertTrue(values.advanceExact(0));
        BytesRef first = values.binaryValue();
        first.bytes[0] = 9;
        BytesRef second = values.binaryValue();

        assertNotSame(first, second);
        assertEquals(new BytesRef(new byte[] {1, 2}), second);
    }

    @Test
    void testMissingDocValueOnALaterDocument() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 4, DOC_VALUES_INT)));
        index.addDocument(document("b", text("title", "red")));

        DocValues values = index.docValues("price");

        assertFalse(values.advanceExact(1));
        assertEquals(1, values.docId());
        assertTrue(values.advanceExact(0));
        assertEquals(4, values.intValue());
    }

    @Test
    void testOmittedFieldHasNoColumn() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 4, DOC_VALUES_INT)));

        assertNull(index.docValues("label"));
    }

    @Test
    void testEmptyIndexDocValuesReturnsNull() {
        MemoryIndex index = new MemoryIndex();

        assertNull(index.docValues("price"));
    }

    @Test
    void testDocValuesFlagOffDoesNotStoreAColumn() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 5, STORED_INT)));

        assertEquals(5, index.document(0).get("price", Integer.class));
        assertNull(index.docValues("price"));
    }

    @Test
    void testStoredDocValueIsReturnedByDocumentAndColumn() {
        FieldType storedPrice = new FieldType(
                DataType.INTEGER, false, false, false, false, true, true
        );
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 5, storedPrice)));

        assertEquals(5, index.document(0).get("price", Integer.class));
        DocValues values = index.docValues("price");
        assertTrue(values.advanceExact(0));
        assertEquals(5, values.intValue());
    }

    @Test
    void testDocValuesOnlyFieldIsOmittedFromStoredDocument() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 5, DOC_VALUES_INT)));

        assertTrue(index.document(0).isEmpty());
        DocValues values = index.docValues("price");
        assertTrue(values.advanceExact(0));
        assertEquals(5, values.intValue());
    }

    @Test
    void testIndexedTextDocValueKeepsTheOriginalString() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                new Field<>("title", "Red Shoes", INDEXED_DOC_VALUES_TEXT)
        ));

        assertTrue(index.containsTerm(new Term("title", "red")));
        assertTrue(index.containsTerm(new Term("title", "shoes")));
        DocValues values = index.docValues("title");
        assertTrue(values.advanceExact(0));
        assertEquals("Red Shoes", values.stringValue());
    }

    @Test
    void testDocValueReadersAreIndependent() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 1, DOC_VALUES_INT)));
        index.addDocument(document("b", new Field<>("price", 2, DOC_VALUES_INT)));

        DocValues first = index.docValues("price");
        DocValues second = index.docValues("price");

        assertTrue(first.advanceExact(1));
        assertEquals(2, first.intValue());
        assertEquals(-1, second.docId());
        assertTrue(second.advanceExact(0));
        assertEquals(1, second.intValue());
        assertEquals(1, first.docId());
        assertEquals(2, first.intValue());
    }

    @Test
    void testLaterDocumentDoesNotChangeAnEarlierDocValue() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 3, DOC_VALUES_INT)));
        DocValues values = index.docValues("price");

        index.addDocument(document("b", new Field<>("price", 9, DOC_VALUES_INT)));

        assertTrue(values.advanceExact(0));
        assertEquals(3, values.intValue());
        assertTrue(values.advanceExact(1));
        assertEquals(9, values.intValue());
    }

    @Test
    void testGrowKeepsEveryDocValue() {
        MemoryIndex index = new MemoryIndex();
        for (int docId = 0; docId < 8; docId++) {
            index.addDocument(document(
                    "doc-" + docId,
                    new Field<>("price", docId * 10, DOC_VALUES_INT)
            ));
        }

        DocValues values = index.docValues("price");
        for (int docId = 0; docId < 8; docId++) {
            assertTrue(values.advanceExact(docId));
            assertEquals(docId * 10, values.intValue());
        }
    }

    @Test
    void testDifferentDocValueFieldsStaySeparate() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                new Field<>("price", 5, DOC_VALUES_INT),
                new Field<>("label", "red", DOC_VALUES_STRING)
        ));

        DocValues price = index.docValues("price");
        DocValues label = index.docValues("label");

        assertTrue(price.advanceExact(0));
        assertEquals(5, price.intValue());
        assertTrue(label.advanceExact(0));
        assertEquals("red", label.stringValue());
    }

    @Test
    void testHandWrittenDocValuesMatchStraightScan() {
        List<Document> documents = List.of(
                document(
                        "a",
                        new Field<>("price", 10, DOC_VALUES_INT),
                        new Field<>("label", "Red", DOC_VALUES_STRING),
                        new Field<>("inStock", true, DOC_VALUES_BOOLEAN),
                        text("title", "Red Shoes")
                ),
                document(
                        "b",
                        new Field<>("price", 0, DOC_VALUES_INT),
                        new Field<>("label", "", DOC_VALUES_STRING),
                        new Field<>("weight", 1.5f, DOC_VALUES_FLOAT)
                ),
                document(
                        "c",
                        new Field<>("label", "blue", DOC_VALUES_STRING),
                        new Field<>("rating", 2.5d, DOC_VALUES_DOUBLE),
                        new Field<>("code", new BytesRef(new byte[] {1, 2}), DOC_VALUES_BINARY),
                        new Field<>("note", "internal", STORED_ONLY)
                )
        );
        MemoryIndex index = new MemoryIndex();
        for (Document document : documents) {
            index.addDocument(document);
        }

        assertDocValueColumn(index, documents, "price");
        assertDocValueColumn(index, documents, "label");
        assertDocValueColumn(index, documents, "inStock");
        assertDocValueColumn(index, documents, "weight");
        assertDocValueColumn(index, documents, "rating");
        assertDocValueColumn(index, documents, "code");
        assertDocValueColumn(index, documents, "title");
        assertDocValueColumn(index, documents, "note");
    }

    @Test
    void testRandomDocValuesMatchStraightScan() {
        try {
            assertRandomDocValuesMatchStraightScan(RANDOM_SEED);
        } catch (AssertionError failure) {
            System.out.println("seed=" + RANDOM_SEED);
            throw failure;
        }
    }

    private static void assertRandomDocValuesMatchStraightScan(long seed) {
        Random random = new Random(seed);
        String[] labels = {"Red", "red", "", "blue"};
        List<Document> documents = new ArrayList<>();
        MemoryIndex index = new MemoryIndex();

        for (int i = 0; i < 25; i++) {
            Document document = new Document("doc-" + i);
            if (random.nextBoolean()) {
                int price = i == 0 ? Integer.MIN_VALUE : random.nextInt(21) - 1;
                document.add(new Field<>("price", price, DOC_VALUES_INT));
            }
            if (random.nextInt(3) > 0) {
                document.add(new Field<>(
                        "label",
                        labels[random.nextInt(labels.length)],
                        DOC_VALUES_STRING
                ));
            }
            if (random.nextBoolean()) {
                document.add(new Field<>("inStock", random.nextBoolean(), DOC_VALUES_BOOLEAN));
            }
            if (random.nextInt(4) == 0) {
                float weight = random.nextBoolean() ? Float.NaN : random.nextFloat();
                document.add(new Field<>("weight", weight, DOC_VALUES_FLOAT));
            }
            if (random.nextInt(4) == 0) {
                double rating = random.nextBoolean() ? Double.NaN : random.nextDouble();
                document.add(new Field<>("rating", rating, DOC_VALUES_DOUBLE));
            }
            if (random.nextInt(4) == 0) {
                byte[] bytes = new byte[random.nextInt(4)];
                random.nextBytes(bytes);
                document.add(new Field<>("code", new BytesRef(bytes), DOC_VALUES_BINARY));
            }
            document.add(text("title", "red shoes"));
            if (random.nextInt(4) == 0) {
                document.add(new Field<>("note", "n" + i, STORED_ONLY));
            }

            assertEquals(i, index.addDocument(document), "seed=" + seed);
            documents.add(document);
        }

        for (String field : List.of(
                "price", "label", "inStock", "weight", "rating", "code", "title", "note"
        )) {
            assertDocValueColumn(index, documents, field);
        }
    }

    @Test
    void testNullDocValuesFieldThrows() {
        MemoryIndex index = new MemoryIndex();

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> index.docValues(null)
        );

        assertEquals("Field", ex.getMessage());
    }

    @Test
    void testNegativeDocIdThrowsAndDoesNotMove() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 4, DOC_VALUES_INT)));
        DocValues values = index.docValues("price");

        assertThrows(IndexOutOfBoundsException.class, () -> values.advanceExact(-1));

        assertEquals(-1, values.docId());
        assertTrue(values.advanceExact(0));
        assertEquals(4, values.intValue());
    }

    @Test
    void testDocIdPastEndThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 4, DOC_VALUES_INT)));
        DocValues values = index.docValues("price");

        assertThrows(IndexOutOfBoundsException.class, () -> values.advanceExact(1));
        assertEquals(-1, values.docId());
    }

    @Test
    void testValueBeforeAdvanceThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 4, DOC_VALUES_INT)));
        DocValues values = index.docValues("price");

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                values::intValue
        );

        assertEquals("Iterator is not positioned on a value", ex.getMessage());
    }

    @Test
    void testValueWhenMissingThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 4, DOC_VALUES_INT)));
        index.addDocument(document("b", text("title", "red")));
        DocValues values = index.docValues("price");

        assertFalse(values.advanceExact(1));

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                values::intValue
        );

        assertEquals("Iterator is not positioned on a value", ex.getMessage());
    }

    @Test
    void testWrongDocValueReadThrows() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                new Field<>("price", 4, DOC_VALUES_INT),
                new Field<>("label", "red", DOC_VALUES_STRING)
        ));
        DocValues price = index.docValues("price");
        DocValues label = index.docValues("label");
        assertTrue(price.advanceExact(0));
        assertTrue(label.advanceExact(0));

        UnsupportedOperationException intRead = assertThrows(
                UnsupportedOperationException.class,
                price::stringValue
        );
        UnsupportedOperationException stringRead = assertThrows(
                UnsupportedOperationException.class,
                label::intValue
        );

        assertEquals("Cannot read string from INTEGER doc values", intRead.getMessage());
        assertEquals("Cannot read int from STRING doc values", stringRead.getMessage());
        assertEquals(4, price.intValue());
        assertEquals("red", label.stringValue());
    }

    @Test
    void testDuplicateDocValuesFieldThrowsAndAddsNothing() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));
        Document duplicate = document(
                "b",
                keyword("title", "blue"),
                new Field<>("price", 1, DOC_VALUES_INT),
                new Field<>("price", 2, DOC_VALUES_INT)
        );

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> index.addDocument(duplicate)
        );

        assertEquals("Duplicate doc values field: price", ex.getMessage());
        assertEquals(1, index.numDocs());
        assertFalse(index.containsTerm(new Term("title", "blue")));
        assertNull(index.docValues("price"));
    }

    @Test
    void testDocValuesTypeMismatchThrowsAndLeavesTheColumn() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", new Field<>("price", 3, DOC_VALUES_INT)));
        Document mismatch = document("b", new Field<>("price", "3", DOC_VALUES_STRING));

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> index.addDocument(mismatch)
        );

        assertEquals("Doc values type mismatch for field: price", ex.getMessage());
        assertEquals(1, index.numDocs());
        assertNull(index.document("b"));
        DocValues values = index.docValues("price");
        assertEquals(DataType.INTEGER, values.type());
        assertTrue(values.advanceExact(0));
        assertEquals(3, values.intValue());
        assertThrows(IndexOutOfBoundsException.class, () -> values.advanceExact(1));
    }

    @Test
    void testFailedAddDoesNotStoreDocValues() {
        MemoryIndex index = new MemoryIndex();
        Document document = document(
                "a",
                new Field<>("price", 5, DOC_VALUES_INT),
                new Field<>("count", 1, FieldType.INT)
        );

        UnsupportedOperationException ex = assertThrows(
                UnsupportedOperationException.class,
                () -> index.addDocument(document)
        );

        assertEquals("Unsupported indexed data type: INTEGER", ex.getMessage());
        assertEquals(0, index.numDocs());
        assertNull(index.document("a"));
        assertNull(index.docValues("price"));
    }

    @Test
    void testFieldsOnAnEmptyIndexIsEmpty() {
        assertArrayEquals(new String[0], new MemoryIndex().fields());
    }

    @Test
    void testFieldsAreSortedAndUnique() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                keyword("m", "1"),
                keyword("a", "1"),
                keyword("b", "1")
        ));
        index.addDocument(document("b", keyword("a", "2")));

        assertArrayEquals(new String[] {"a", "b", "m"}, index.fields());
    }

    @Test
    void testFieldsOmitsStoredAndEmptyText() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "a",
                text("title", "   "),
                new Field<>("note", "x", STORED_ONLY),
                keyword("brand", "nike")
        ));

        assertArrayEquals(new String[] {"brand"}, index.fields());
    }
}
