package searchdb.index;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class PostingsListTest {

    @Test
    void testNewListIsEmpty() {
        PostingsList list = new PostingsList();

        assertTrue(list.isEmpty());
        assertEquals(0, list.docFreq());
        assertEquals(0L, list.totalTermFreq());
        assertEquals(PostingsEnum.NO_MORE_DOCS, list.iterator().nextDoc());
    }

    @Test
    void testAddDefaultsFrequencyToOne() {
        PostingsList list = new PostingsList();

        list.add(3);

        assertFalse(list.isEmpty());
        assertEquals(1, list.docFreq());
        assertEquals(1L, list.totalTermFreq());

        PostingsEnum postings = list.iterator();
        assertEquals(3, postings.nextDoc());
        assertEquals(1, postings.freq());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
    }

    @Test
    void testAddStoresDocIdAndFrequency() {
        PostingsList list = new PostingsList();

        list.add(1, 2);
        list.add(4, 5);

        assertEquals(2, list.docFreq());
        assertEquals(7L, list.totalTermFreq());

        PostingsEnum postings = list.iterator();
        assertEquals(1, postings.nextDoc());
        assertEquals(2, postings.freq());
        assertEquals(4, postings.nextDoc());
        assertEquals(5, postings.freq());
        assertEquals(2L, postings.cost());
    }

    @Test
    void testSameDocumentSumsFrequency() {
        PostingsList list = new PostingsList();

        list.add(4);
        list.add(4, 2);

        assertEquals(1, list.docFreq());
        assertEquals(3L, list.totalTermFreq());

        PostingsEnum postings = list.iterator();
        assertEquals(4, postings.nextDoc());
        assertEquals(3, postings.freq());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
    }

    @Test
    void testSameDocumentFrequencyCanReachMaxInt() {
        PostingsList list = new PostingsList();

        list.add(1, Integer.MAX_VALUE - 1);
        list.add(1, 1);

        assertEquals(1, list.docFreq());
        assertEquals((long) Integer.MAX_VALUE, list.totalTermFreq());

        PostingsEnum postings = list.iterator();
        assertEquals(1, postings.nextDoc());
        assertEquals(Integer.MAX_VALUE, postings.freq());
    }

    @Test
    void testFrequencySumOverflowThrowsAndKeepsThePosting() {
        PostingsList list = new PostingsList();

        list.add(1, Integer.MAX_VALUE);

        assertThrows(ArithmeticException.class, () -> list.add(1, 1));

        assertEquals(1, list.docFreq());
        assertEquals((long) Integer.MAX_VALUE, list.totalTermFreq());

        PostingsEnum postings = list.iterator();
        assertEquals(1, postings.nextDoc());
        assertEquals(Integer.MAX_VALUE, postings.freq());
    }

    @Test
    void testDocIdZeroIsValid() {
        PostingsList list = new PostingsList();

        list.add(0, 2);

        PostingsEnum postings = list.iterator();
        assertEquals(0, postings.nextDoc());
        assertEquals(2, postings.freq());
    }

    @Test
    void testLastValidDocIdIsAccepted() {
        PostingsList list = new PostingsList();
        int lastValid = PostingsEnum.NO_MORE_DOCS - 1;

        list.add(lastValid, 1);

        PostingsEnum postings = list.iterator();
        assertEquals(lastValid, postings.nextDoc());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
    }

    @Test
    void testGrowKeepsEveryDocument() {
        PostingsList list = new PostingsList();

        for (int docId = 0; docId < 5; docId++) {
            list.add(docId, docId + 1);
        }

        assertEquals(5, list.docFreq());
        assertEquals(15L, list.totalTermFreq());
        assertArrayEquals(new int[] {0, 1, 2, 3, 4}, docIds(list.iterator()));

        PostingsEnum postings = list.iterator();
        for (int docId = 0; docId < 5; docId++) {
            assertEquals(docId, postings.nextDoc());
            assertEquals(docId + 1, postings.freq());
        }
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
    }

    @Test
    void testIteratorDoesNotSeeDocumentsAddedLater() {
        PostingsList list = new PostingsList();

        list.add(1);
        PostingsEnum earlier = list.iterator();
        list.add(2);
        PostingsEnum later = list.iterator();

        assertArrayEquals(new int[] {1}, docIds(earlier));
        assertArrayEquals(new int[] {1, 2}, docIds(later));
    }

    @Test
    void testIteratorsAreIndependent() {
        PostingsList list = new PostingsList();

        list.add(1);
        list.add(2);

        PostingsEnum first = list.iterator();
        PostingsEnum second = list.iterator();

        assertEquals(1, first.nextDoc());
        assertEquals(2, first.nextDoc());
        assertEquals(-1, second.docId());
        assertEquals(1, second.nextDoc());
    }

    @Test
    void testNegativeDocIdThrows() {
        PostingsList list = new PostingsList();

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> list.add(-1, 1)
        );

        assertEquals("Invalid document ID", ex.getMessage());
        assertTrue(list.isEmpty());
    }

    @Test
    void testSentinelDocIdThrows() {
        PostingsList list = new PostingsList();

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> list.add(PostingsEnum.NO_MORE_DOCS, 1)
        );

        assertEquals("Invalid document ID", ex.getMessage());
        assertTrue(list.isEmpty());
    }

    @Test
    void testZeroFrequencyThrows() {
        PostingsList list = new PostingsList();

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> list.add(1, 0)
        );

        assertEquals("Frequency must be positive", ex.getMessage());
        assertTrue(list.isEmpty());
    }

    @Test
    void testNegativeFrequencyThrows() {
        PostingsList list = new PostingsList();

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> list.add(1, -1)
        );

        assertEquals("Frequency must be positive", ex.getMessage());
        assertTrue(list.isEmpty());
    }

    @Test
    void testDescendingDocIdThrowsAndKeepsExistingPostings() {
        PostingsList list = new PostingsList();

        list.add(2, 3);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> list.add(1, 1)
        );

        assertEquals("Document IDs must be added in ascending order", ex.getMessage());
        assertEquals(1, list.docFreq());
        assertEquals(3L, list.totalTermFreq());

        PostingsEnum postings = list.iterator();
        assertEquals(2, postings.nextDoc());
        assertEquals(3, postings.freq());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
    }

    private static int[] docIds(PostingsEnum postings) {
        int[] found = new int[16];
        int count = 0;
        int docId = postings.nextDoc();

        while (docId != PostingsEnum.NO_MORE_DOCS) {
            if (count == found.length) {
                throw new AssertionError("too many documents");
            }
            found[count++] = docId;
            docId = postings.nextDoc();
        }

        return Arrays.copyOf(found, count);
    }
}
