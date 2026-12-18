package searchdb.codec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import searchdb.document.Document;
import searchdb.document.Field;
import searchdb.document.FieldType;
import searchdb.document.Term;
import searchdb.index.MemoryIndex;
import searchdb.index.PostingsEnum;
import searchdb.index.TermsEnum;
import searchdb.store.Directory;
import searchdb.store.FSDirectory;
import searchdb.store.IndexInput;
import searchdb.store.IndexOutput;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class SegmentTest {

    private static final long RANDOM_SEED = 20261217L;

    @TempDir
    Path folder;

    @Test
    void testHandWrittenCorpusMatchesTheExample() throws IOException {
        MemoryIndex index = sampleIndex();
        write(index, 7L);

        try (FSDirectory directory = new FSDirectory(folder);
                SegmentReader reader = new SegmentReader(directory)) {
            assertEquals(7L, reader.segmentId());
            assertEquals(5, reader.numTerms());
            assertPostings(reader, new Term("brand", "nike"), new int[] {0}, new int[] {1});
            assertPostings(reader, new Term("title", "blue"), new int[] {1}, new int[] {1});
            assertPostings(reader, new Term("title", "hat"), new int[] {2}, new int[] {1});
            assertPostings(reader, new Term("title", "red"), new int[] {0, 2}, new int[] {1, 1});
            assertPostings(reader, new Term("title", "shoes"), new int[] {0, 1}, new int[] {1, 1});
            assertEquals(2, reader.docFreq(new Term("title", "red")));
            assertEquals(2L, reader.totalTermFreq(new Term("title", "shoes")));
            assertTerms(reader, "brand", "nike");
            assertTerms(reader, "title", "blue", "hat", "red", "shoes");
        }
    }

    @Test
    void testPostingsFileIsPackedPairs() throws IOException {
        write(sampleIndex(), 7L);

        try (FSDirectory directory = new FSDirectory(folder);
                IndexInput in = directory.openInput("postings")) {
            assertEquals(7L, CodecHeader.read(in, "postings", 1));
            assertEquals(28L, in.position());
            int[][] pairs = {
                    {0, 1},
                    {1, 1},
                    {2, 1},
                    {0, 1},
                    {2, 1},
                    {0, 1},
                    {1, 1}
            };
            for (int[] pair : pairs) {
                assertEquals(pair[0], in.readInt());
                assertEquals(pair[1], in.readInt());
            }
            assertEquals(in.length(), in.position());
        }
    }

    @Test
    void testTermsFileRecordsPointAtThosePairs() throws IOException {
        write(sampleIndex(), 7L);

        try (FSDirectory directory = new FSDirectory(folder);
                IndexInput in = directory.openInput("terms");
                IndexInput postings = directory.openInput("postings")) {
            assertEquals(7L, CodecHeader.read(in, "terms", 3));
            assertEquals(25L, in.position());
            assertEquals(5, in.readInt());
            assertEquals(2, in.readInt());

            assertIndexEntry(in, "brand", "nike");
            long block0 = in.readLong();
            assertIndexEntry(in, "title", "shoes");
            long block1 = in.readLong();
            assertEquals(block0, in.position());

            in.seek(block0);
            assertEquals(4, in.readInt());
            assertEquals(0, in.readInt());
            assertTermRecord(in, "brand", "nike", 0L, 1, 1L);
            assertTermRecord(in, "title", "blue", 8L, 1, 1L);
            assertTermRecord(in, "title", "hat", 16L, 1, 1L);
            assertTermRecord(in, "title", "red", 24L, 2, 2L);
            assertEquals(block1, in.position());

            assertEquals(1, in.readInt());
            assertArrayEquals(utf8("shoes"), readPrefixed(in));
            assertTermRecord(in, "title", "", 40L, 2, 2L);
            assertEquals(in.length(), in.position());

            CodecHeader.read(postings, "postings", 1);
            long dataStart = postings.position();
            assertPostingsPair(postings, dataStart, 0L, 0, 1);
            assertPostingsPair(postings, dataStart, 8L, 1, 1);
            assertPostingsPair(postings, dataStart, 16L, 2, 1);
            assertPostingsPair(postings, dataStart, 24L, 0, 1);
            assertPostingsPair(postings, dataStart, 32L, 2, 1);
            assertPostingsPair(postings, dataStart, 40L, 0, 1);
            assertPostingsPair(postings, dataStart, 48L, 1, 1);
        }
    }

    @Test
    void testReopenFromANewDirectoryMatchesMemoryIndex() throws IOException {
        MemoryIndex index = sampleIndex();
        write(index, 7L);

        try (FSDirectory directory = new FSDirectory(folder);
                SegmentReader reader = new SegmentReader(directory)) {
            assertSameIndex(index, reader);
            assertArrayEquals(new String[] {"postings", "terms"}, directory.listAll());
        }
    }

    @Test
    void testEmptyIndexRoundTrips() throws IOException {
        write(new MemoryIndex(), 1L);

        try (FSDirectory directory = new FSDirectory(folder);
                SegmentReader reader = new SegmentReader(directory)) {
            assertEquals(0, reader.numTerms());
            assertFalse(reader.terms("title").next());
            assertNull(reader.postings(new Term("title", "red")));
            assertEquals(0, reader.docFreq(new Term("title", "red")));
            assertEquals(0L, reader.totalTermFreq(new Term("title", "red")));
        }
    }

    @Test
    void testOneDocumentRoundTrips() throws IOException {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "red")));
        write(index, 1L);

        try (SegmentReader reader = open()) {
            assertPostings(reader, new Term("title", "red"), new int[] {0}, new int[] {1});
            assertEquals(1L, reader.postings(new Term("title", "red")).cost());
        }
    }

    @Test
    void testRepeatedTokenKeepsFrequency() throws IOException {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", text("title", "red red shoes")));
        write(index, 1L);

        try (SegmentReader reader = open()) {
            assertPostings(reader, new Term("title", "red"), new int[] {0}, new int[] {2});
            assertPostings(reader, new Term("title", "shoes"), new int[] {0}, new int[] {1});
            assertEquals(2L, reader.totalTermFreq(new Term("title", "red")));
        }
    }

    @Test
    void testEmptyKeywordRoundTrips() throws IOException {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "")));
        write(index, 1L);

        try (SegmentReader reader = open()) {
            assertPostings(reader, new Term("title", ""), new int[] {0}, new int[] {1});
        }
    }

    @Test
    void testUnicodeKeywordRoundTrips() throws IOException {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "café")));
        write(index, 1L);

        try (SegmentReader reader = open()) {
            assertPostings(reader, new Term("title", "café"), new int[] {0}, new int[] {1});
        }
    }

    @Test
    void testLastTermInABlockIsFound() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            assertPostings(reader, new Term("title", "red"), new int[] {0, 2}, new int[] {1, 1});
        }
    }

    @Test
    void testFirstTermInTheNextBlockIsFound() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            assertPostings(reader, new Term("title", "shoes"), new int[] {0, 1}, new int[] {1, 1});
        }
    }

    @Test
    void testMissingTermBeforeTheFirstBlockReturnsNoMatch() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            Term missing = new Term("brand", "adidas");
            assertNull(reader.postings(missing));
            assertEquals(0, reader.docFreq(missing));
        }
    }

    @Test
    void testMissingTermBetweenBlocksReturnsNoMatch() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            Term missing = new Term("title", "sand");
            assertNull(reader.postings(missing));
            assertEquals(0, reader.docFreq(missing));
        }
    }

    @Test
    void testMissingTermAfterTheLastBlockReturnsNoMatch() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            Term missing = new Term("title", "zebra");
            assertNull(reader.postings(missing));
            assertEquals(0, reader.docFreq(missing));
        }
    }

    @Test
    void testFieldThatStartsInsideABlockIsEnumerated() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            assertTerms(reader, "title", "blue", "hat", "red", "shoes");
        }
    }

    @Test
    void testSharedPrefixTermsRoundTrip() throws IOException {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "application")));
        index.addDocument(document("b", keyword("title", "applications")));
        index.addDocument(document("c", keyword("title", "applied")));
        index.addDocument(document("d", keyword("title", "apply")));
        write(index, 1L);

        try (SegmentReader reader = open()) {
            assertSameIndex(index, reader);
            assertPostings(reader, new Term("title", "applied"), new int[] {2}, new int[] {1});
        }
    }

    @Test
    void testTermEqualToSharedPrefixRoundTrips() throws IOException {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "app")));
        index.addDocument(document("b", keyword("title", "apple")));
        write(index, 1L);

        try (SegmentReader reader = open()) {
            assertPostings(reader, new Term("title", "app"), new int[] {0}, new int[] {1});
            assertPostings(reader, new Term("title", "apple"), new int[] {1}, new int[] {1});
        }
    }

    @Test
    void testTermsWithNoSharedPrefixRoundTrip() throws IOException {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document("a", keyword("title", "aa")));
        index.addDocument(document("b", keyword("title", "bb")));
        index.addDocument(document("c", keyword("title", "cc")));
        index.addDocument(document("d", keyword("title", "dd")));
        write(index, 1L);

        try (SegmentReader reader = open()) {
            assertSameIndex(index, reader);
        }
    }

    @Test
    void testMissingTermReturnsNullAndZero() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            Term missing = new Term("title", "socks");
            assertNull(reader.postings(missing));
            assertEquals(0, reader.docFreq(missing));
            assertEquals(0L, reader.totalTermFreq(missing));
        }
    }

    @Test
    void testMissingFieldTermsAreEmpty() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            TermsEnum terms = reader.terms("note");
            assertFalse(terms.next());
            IllegalStateException ex = assertThrows(
                    IllegalStateException.class,
                    terms::term
            );
            assertEquals("Iterator is not positioned on a term", ex.getMessage());
        }
    }

    @Test
    void testDocIdBeforeNextIsMinusOne() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            PostingsEnum postings = reader.postings(new Term("title", "red"));
            assertEquals(-1, postings.docId());
            assertEquals(2L, postings.cost());
        }
    }

    @Test
    void testFreqBeforeNextThrows() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            PostingsEnum postings = reader.postings(new Term("title", "red"));
            IllegalStateException ex = assertThrows(
                    IllegalStateException.class,
                    postings::freq
            );
            assertEquals("Iterator is not positioned on a document", ex.getMessage());
        }
    }

    @Test
    void testNextPastTheEndStaysAtTheSentinel() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            PostingsEnum postings = reader.postings(new Term("title", "hat"));
            assertEquals(2, postings.nextDoc());
            assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
            assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
            assertEquals(PostingsEnum.NO_MORE_DOCS, postings.docId());
        }
    }

    @Test
    void testAdvanceToZeroHitsTheFirstDoc() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            PostingsEnum postings = reader.postings(new Term("title", "red"));
            assertEquals(0, postings.advance(0));
            assertEquals(1, postings.freq());
        }
    }

    @Test
    void testAdvanceSkipsAGap() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            PostingsEnum postings = reader.postings(new Term("title", "red"));
            assertEquals(2, postings.advance(1));
            assertEquals(1, postings.freq());
        }
    }

    @Test
    void testAdvanceToTheCurrentDocStays() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            PostingsEnum postings = reader.postings(new Term("title", "red"));
            assertEquals(2, postings.advance(2));
            assertEquals(2, postings.advance(2));
            assertEquals(2, postings.advance(0));
            assertEquals(1, postings.freq());
        }
    }

    @Test
    void testAdvancePastTheEndReturnsTheSentinel() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            PostingsEnum postings = reader.postings(new Term("title", "red"));
            assertEquals(PostingsEnum.NO_MORE_DOCS, postings.advance(3));
            assertEquals(
                    PostingsEnum.NO_MORE_DOCS,
                    postings.advance(PostingsEnum.NO_MORE_DOCS)
            );
        }
    }

    @Test
    void testNegativeAdvanceThrows() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            PostingsEnum postings = reader.postings(new Term("title", "red"));
            IllegalArgumentException ex = assertThrows(
                    IllegalArgumentException.class,
                    () -> postings.advance(-1)
            );
            assertEquals("Target document ID cannot be negative", ex.getMessage());
        }
    }

    @Test
    void testTwoEnumsDoNotShareACursor() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            Term red = new Term("title", "red");
            PostingsEnum first = reader.postings(red);
            PostingsEnum second = reader.postings(red);
            assertEquals(0, first.nextDoc());
            assertEquals(0, second.nextDoc());
            assertEquals(1, second.freq());
            assertEquals(2, first.nextDoc());
            assertEquals(0, second.docId());
            assertEquals(1, second.freq());
        }
    }

    @Test
    void testRewriteReplacesTheFiles() throws IOException {
        MemoryIndex first = new MemoryIndex();
        first.addDocument(document("a", keyword("title", "red")));
        write(first, 1L);

        MemoryIndex second = new MemoryIndex();
        second.addDocument(document("b", keyword("title", "blue")));
        write(second, 2L);

        try (FSDirectory directory = new FSDirectory(folder);
                SegmentReader reader = new SegmentReader(directory)) {
            assertEquals(2L, reader.segmentId());
            assertNull(reader.postings(new Term("title", "red")));
            assertPostings(reader, new Term("title", "blue"), new int[] {0}, new int[] {1});
            assertArrayEquals(new String[] {"postings", "terms"}, directory.listAll());
        }
    }

    @Test
    void testLeftoverTempFileIsReplaced() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            directory.createOutput("terms.tmp").close();
            directory.createOutput("postings.tmp").close();
        }
        write(sampleIndex(), 4L);

        try (FSDirectory directory = new FSDirectory(folder);
                SegmentReader reader = new SegmentReader(directory)) {
            assertEquals(4L, reader.segmentId());
            assertEquals(5, reader.numTerms());
            assertArrayEquals(new String[] {"postings", "terms"}, directory.listAll());
        }
    }

    @Test
    void testRandomCorpusMatchesMemoryIndex() throws IOException {
        try {
            assertRandomCorpusMatchesMemoryIndex(RANDOM_SEED);
        } catch (AssertionError | IOException failure) {
            System.out.println("seed=" + RANDOM_SEED);
            throw failure;
        }
    }

    @Test
    void testNullIndexThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            SegmentWriter writer = new SegmentWriter(directory, 1L);
            NullPointerException ex = assertThrows(
                    NullPointerException.class,
                    () -> writer.write(null)
            );
            assertEquals("Index", ex.getMessage());
            assertArrayEquals(new String[0], directory.listAll());
        }
    }

    @Test
    void testNullDirectoryThrows() {
        NullPointerException writer = assertThrows(
                NullPointerException.class,
                () -> new SegmentWriter(null, 1L)
        );
        assertEquals("Directory", writer.getMessage());

        NullPointerException reader = assertThrows(
                NullPointerException.class,
                () -> new SegmentReader(null)
        );
        assertEquals("Directory", reader.getMessage());
    }

    @Test
    void testNullTermThrows() throws IOException {
        write(sampleIndex(), 1L);

        try (SegmentReader reader = open()) {
            NullPointerException ex = assertThrows(
                    NullPointerException.class,
                    () -> reader.postings(null)
            );
            assertEquals("Term", ex.getMessage());

            ex = assertThrows(
                    NullPointerException.class,
                    () -> reader.terms(null)
            );
            assertEquals("Field", ex.getMessage());
        }
    }

    @Test
    void testMissingFileThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            assertThrows(NoSuchFileException.class, () -> new SegmentReader(directory));
        }
    }

    @Test
    void testMissingPostingsFileThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            writeFile(directory, "terms", out -> {
                CodecHeader.write(out, "terms", 3, 1L);
                out.writeInt(0);
                out.writeInt(0);
            });
            assertThrows(NoSuchFileException.class, () -> new SegmentReader(directory));
        }
    }

    @Test
    void testSegmentIdMismatchThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            writeFile(directory, "terms", out -> {
                CodecHeader.write(out, "terms", 3, 1L);
                out.writeInt(0);
                out.writeInt(0);
            });
            writeFile(directory, "postings", out -> CodecHeader.write(out, "postings", 1, 2L));
            IOException ex = assertThrows(
                    IOException.class,
                    () -> new SegmentReader(directory)
            );
            assertEquals("segment id mismatch", ex.getMessage());
        }
    }

    @Test
    void testClosedReaderThrows() throws IOException {
        write(sampleIndex(), 1L);
        SegmentReader reader = open();
        reader.close();

        IOException ex = assertThrows(IOException.class, reader::numTerms);
        assertEquals("SegmentReader is closed", ex.getMessage());
        assertThrows(IOException.class, reader::segmentId);
        assertThrows(IOException.class, () -> reader.terms("title"));
        assertThrows(IOException.class, () -> reader.postings(new Term("title", "red")));
        assertThrows(IOException.class, () -> reader.docFreq(new Term("title", "red")));
        assertThrows(IOException.class, () -> reader.totalTermFreq(new Term("title", "red")));
    }

    @Test
    void testCloseIsIdempotent() throws IOException {
        write(sampleIndex(), 1L);
        SegmentReader reader = open();
        reader.close();
        reader.close();
    }

    @Test
    void testNegativeTermCountThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            writeFile(directory, "terms", out -> {
                CodecHeader.write(out, "terms", 3, 1L);
                out.writeInt(-1);
            });
            writeFile(directory, "postings", out -> CodecHeader.write(out, "postings", 1, 1L));
            IOException ex = assertThrows(
                    IOException.class,
                    () -> new SegmentReader(directory)
            );
            assertEquals("term count is negative", ex.getMessage());
        }
    }

    @Test
    void testTermCountThatDoesNotFitThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            writeFile(directory, "terms", out -> {
                CodecHeader.write(out, "terms", 3, 1L);
                out.writeInt(1);
                out.writeInt(1);
            });
            writeFile(directory, "postings", out -> CodecHeader.write(out, "postings", 1, 1L));
            IOException ex = assertThrows(
                    IOException.class,
                    () -> new SegmentReader(directory)
            );
            assertEquals("term count does not fit", ex.getMessage());
        }
    }

    @Test
    void testUnsortedTermsThrow() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            writePair(
                    directory,
                    out -> writeTermsV3(
                            out,
                            new TestTerm("title", "b", 0L, 1, 1L),
                            new TestTerm("title", "a", 8L, 1, 1L)
                    ),
                    out -> {
                        out.writeInt(0);
                        out.writeInt(1);
                        out.writeInt(1);
                        out.writeInt(1);
                    }
            );
            IOException ex = assertThrows(
                    IOException.class,
                    () -> new SegmentReader(directory)
            );
            assertEquals("terms are not sorted", ex.getMessage());
        }
    }

    @Test
    void testNegativeDocFreqThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            writePair(
                    directory,
                    out -> writeTermsV3(
                            out,
                            new TestTerm("title", "red", 0L, -1, 1L)
                    ),
                    out -> {
                    }
            );
            IOException ex = assertThrows(
                    IOException.class,
                    () -> new SegmentReader(directory)
            );
            assertEquals("doc freq must be positive", ex.getMessage());
        }
    }

    @Test
    void testTotalTermFreqTooSmallThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            writePair(
                    directory,
                    out -> writeTermsV3(
                            out,
                            new TestTerm("title", "red", 0L, 2, 1L)
                    ),
                    out -> {
                        out.writeInt(0);
                        out.writeInt(1);
                        out.writeInt(1);
                        out.writeInt(1);
                    }
            );
            IOException ex = assertThrows(
                    IOException.class,
                    () -> new SegmentReader(directory)
            );
            assertEquals("total term freq is too small", ex.getMessage());
        }
    }

    @Test
    void testPostingsLengthMismatchThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            writePair(
                    directory,
                    out -> {
                        out.writeInt(0);
                        out.writeInt(0);
                    },
                    out -> {
                        out.writeInt(0);
                        out.writeInt(1);
                    }
            );
            IOException ex = assertThrows(
                    IOException.class,
                    () -> new SegmentReader(directory)
            );
            assertEquals("postings length mismatch", ex.getMessage());
        }
    }

    @Test
    void testTrailingBytesThrow() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            writePair(
                    directory,
                    out -> {
                        out.writeInt(0);
                        out.writeInt(0);
                        out.writeInt(1);
                    },
                    out -> {
                    }
            );
            IOException ex = assertThrows(
                    IOException.class,
                    () -> new SegmentReader(directory)
            );
            assertEquals("trailing bytes", ex.getMessage());
        }
    }

    private void assertRandomCorpusMatchesMemoryIndex(long seed) throws IOException {
        Random random = new Random(seed);
        String[] words = {"Red", "red", "Shoes", "blue", "a", "café"};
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
            document.add(text("title", title.toString()));
            if (random.nextBoolean()) {
                document.add(keyword("brand", random.nextBoolean() ? "Nike" : "nike"));
            }
            index.addDocument(document);
        }

        write(index, seed);
        try (SegmentReader reader = open()) {
            assertSameIndex(index, reader);
        }
    }

    private static void assertSameIndex(MemoryIndex index, SegmentReader reader) throws IOException {
        assertEquals(index.numTerms(), reader.numTerms());
        for (String field : index.fields()) {
            assertTermsEqual(index.terms(field), reader.terms(field), field);
            TermsEnum terms = index.terms(field);
            while (terms.next()) {
                Term term = terms.term();
                assertEquals(index.docFreq(term), reader.docFreq(term), term.toString());
                assertEquals(
                        index.totalTermFreq(term),
                        reader.totalTermFreq(term),
                        term.toString()
                );
                assertPostingsEqual(
                        index.postings(term),
                        reader.postings(term),
                        term.toString()
                );
            }
        }
        assertFalse(reader.terms("missing-field").next());
        Term missing = new Term("title", "missing-term");
        assertNull(reader.postings(missing));
        assertEquals(0, reader.docFreq(missing));
        assertEquals(0L, reader.totalTermFreq(missing));
    }

    private static void assertTermsEqual(TermsEnum expected, TermsEnum actual, String field)
            throws IOException {
        List<Term> left = readTerms(expected);
        List<Term> right = readTerms(actual);
        assertEquals(left, right, field);
    }

    private static List<Term> readTerms(TermsEnum terms) {
        List<Term> result = new ArrayList<>();
        while (terms.next()) {
            result.add(terms.term());
        }
        assertFalse(terms.next());
        return result;
    }

    private static void assertPostingsEqual(
            PostingsEnum expected,
            PostingsEnum actual,
            String message
    ) {
        assertTrue(expected != null && actual != null, message);
        int doc = actual.nextDoc();
        int expectedDoc = expected.nextDoc();
        while (doc != PostingsEnum.NO_MORE_DOCS || expectedDoc != PostingsEnum.NO_MORE_DOCS) {
            assertEquals(expectedDoc, doc, message);
            assertEquals(expected.freq(), actual.freq(), message);
            doc = actual.nextDoc();
            expectedDoc = expected.nextDoc();
        }
    }

    private static void assertPostings(
            SegmentReader reader,
            Term term,
            int[] docIds,
            int[] freqs
    ) throws IOException {
        PostingsEnum postings = reader.postings(term);
        assertEquals(docIds.length, reader.docFreq(term), term.toString());
        assertEquals(docIds.length, postings.cost(), term.toString());
        for (int i = 0; i < docIds.length; i++) {
            assertEquals(docIds[i], postings.nextDoc(), term.toString());
            assertEquals(docIds[i], postings.docId(), term.toString());
            assertEquals(freqs[i], postings.freq(), term.toString());
        }
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc(), term.toString());
    }

    private static void assertTerms(SegmentReader reader, String field, String... texts)
            throws IOException {
        TermsEnum terms = reader.terms(field);
        for (String text : texts) {
            assertTrue(terms.next(), field);
            assertEquals(new Term(field, text), terms.term());
        }
        assertFalse(terms.next(), field);
    }

    private static void assertIndexEntry(IndexInput in, String field, String text)
            throws IOException {
        assertArrayEquals(utf8(field), readPrefixed(in));
        assertArrayEquals(utf8(text), readPrefixed(in));
    }

    private static void assertPostingsPair(
            IndexInput postings,
            long dataStart,
            long offset,
            int docId,
            int freq
    ) throws IOException {
        postings.seek(dataStart + offset);
        assertEquals(docId, postings.readInt());
        assertEquals(freq, postings.readInt());
    }

    private static void assertTermRecord(
            IndexInput in,
            String field,
            String text,
            long offset,
            int docFreq,
            long totalTermFreq
    ) throws IOException {
        assertArrayEquals(utf8(field), readPrefixed(in));
        assertArrayEquals(utf8(text), readPrefixed(in));
        assertEquals(offset, in.readLong());
        assertEquals(docFreq, in.readInt());
        assertEquals(totalTermFreq, in.readLong());
    }

    private static byte[] readPrefixed(IndexInput in) throws IOException {
        int length = in.readInt();
        byte[] bytes = new byte[length];
        if (length > 0) {
            in.readBytes(bytes, 0, length);
        }
        return bytes;
    }

    private static byte[] utf8(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private void write(MemoryIndex index, long segmentId) throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            new SegmentWriter(directory, segmentId).write(index);
        }
    }

    private SegmentReader open() throws IOException {
        return new SegmentReader(new FSDirectory(folder));
    }

    private void writePair(Directory directory, Write termsBody, Write postingsBody)
            throws IOException {
        writeFile(directory, "terms", out -> {
            CodecHeader.write(out, "terms", 3, 1L);
            termsBody.accept(out);
        });
        writeFile(directory, "postings", out -> {
            CodecHeader.write(out, "postings", 1, 1L);
            postingsBody.accept(out);
        });
    }

    private static void writeTermsV3(IndexOutput out, TestTerm... terms) throws IOException {
        int blockCount = SegmentWriter.blockCount(terms.length);
        out.writeInt(terms.length);
        out.writeInt(blockCount);

        long offset = 25L + 8L;
        for (int block = 0; block < blockCount; block++) {
            TestTerm first = terms[block * SegmentWriter.TERMS_PER_BLOCK];
            offset += indexEntryBytes(first.field, first.text);
        }
        for (int block = 0; block < blockCount; block++) {
            TestTerm first = terms[block * SegmentWriter.TERMS_PER_BLOCK];
            writeIndexEntry(out, first.field, first.text, offset);
            int from = block * SegmentWriter.TERMS_PER_BLOCK;
            int to = Math.min(from + SegmentWriter.TERMS_PER_BLOCK, terms.length);
            byte[] prefix = blockPrefix(terms, from, to);
            offset += 4L + 4L + prefix.length;
            for (int i = from; i < to; i++) {
                offset += termRecordBytes(terms[i], prefix.length);
            }
        }
        for (int block = 0; block < blockCount; block++) {
            int from = block * SegmentWriter.TERMS_PER_BLOCK;
            int to = Math.min(from + SegmentWriter.TERMS_PER_BLOCK, terms.length);
            byte[] prefix = blockPrefix(terms, from, to);
            out.writeInt(to - from);
            out.writeInt(prefix.length);
            if (prefix.length > 0) {
                out.writeBytes(prefix, 0, prefix.length);
            }
            for (int i = from; i < to; i++) {
                TestTerm term = terms[i];
                writeTerm(
                        out,
                        term.field,
                        suffix(term.text, prefix.length),
                        term.offset,
                        term.docFreq,
                        term.totalTermFreq
                );
            }
        }
    }

    private static byte[] blockPrefix(TestTerm[] terms, int from, int to) {
        String field = terms[from].field;
        byte[] prefix = utf8(terms[from].text);
        for (int i = from + 1; i < to; i++) {
            if (!field.equals(terms[i].field)) {
                return new byte[0];
            }
            byte[] next = utf8(terms[i].text);
            int shared = 0;
            int limit = Math.min(prefix.length, next.length);
            while (shared < limit && prefix[shared] == next[shared]) {
                shared++;
            }
            prefix = java.util.Arrays.copyOf(prefix, shared);
        }
        return prefix;
    }

    private static String suffix(String text, int prefixLength) {
        byte[] bytes = utf8(text);
        return new String(bytes, prefixLength, bytes.length - prefixLength, StandardCharsets.UTF_8);
    }

    private static void writeIndexEntry(
            IndexOutput out,
            String field,
            String text,
            long offset
    ) throws IOException {
        writeUtf8(out, field);
        writeUtf8(out, text);
        out.writeLong(offset);
    }

    private static int indexEntryBytes(String field, String text) {
        return 4 + utf8(field).length + 4 + utf8(text).length + 8;
    }

    private static int termRecordBytes(TestTerm term, int prefixLength) {
        return 4 + utf8(term.field).length
                + 4 + utf8(term.text).length - prefixLength
                + 8 + 4 + 8;
    }

    private static void writeTerm(
            IndexOutput out,
            String field,
            String text,
            long offset,
            int docFreq,
            long totalTermFreq
    ) throws IOException {
        writeUtf8(out, field);
        writeUtf8(out, text);
        out.writeLong(offset);
        out.writeInt(docFreq);
        out.writeLong(totalTermFreq);
    }

    private static void writeUtf8(IndexOutput out, String value) throws IOException {
        byte[] bytes = utf8(value);
        out.writeInt(bytes.length);
        if (bytes.length > 0) {
            out.writeBytes(bytes, 0, bytes.length);
        }
    }

    private static void writeFile(Directory directory, String name, Write write) throws IOException {
        try (IndexOutput out = directory.createOutput(name)) {
            write.accept(out);
        }
    }

    private static MemoryIndex sampleIndex() {
        MemoryIndex index = new MemoryIndex();
        index.addDocument(document(
                "0",
                text("title", "red shoes"),
                keyword("brand", "nike")
        ));
        index.addDocument(document("1", text("title", "blue shoes")));
        index.addDocument(document("2", text("title", "red hat")));
        return index;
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

    private static Field<String> keyword(String name, String value) {
        return new Field<>(name, value, FieldType.KEYWORD);
    }

    private interface Write {
        void accept(IndexOutput out) throws IOException;
    }

    private record TestTerm(
            String field,
            String text,
            long offset,
            int docFreq,
            long totalTermFreq
    ) {
    }
}
