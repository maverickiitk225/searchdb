package searchdb.index;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class ArrayPostingEnumTest {

    @Test
    void testDocIdBeforeNextIsMinusOne() {
        ArrayPostingEnum postings = postings(new int[] {5}, new int[] {2}, 1);

        assertEquals(-1, postings.docId());
        assertEquals(1L, postings.cost());
    }

    @Test
    void testNextWalksDocsAndFrequencies() {
        ArrayPostingEnum postings = postings(new int[] {5, 7, 9}, new int[] {2, 4, 6}, 3);

        assertEquals(5, postings.nextDoc());
        assertEquals(5, postings.docId());
        assertEquals(2, postings.freq());

        assertEquals(7, postings.nextDoc());
        assertEquals(4, postings.freq());

        assertEquals(9, postings.nextDoc());
        assertEquals(6, postings.freq());
        assertEquals(3L, postings.cost());
    }

    @Test
    void testSingleDocument() {
        ArrayPostingEnum postings = postings(new int[] {4}, new int[] {8}, 1);

        assertEquals(4, postings.nextDoc());
        assertEquals(8, postings.freq());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
    }

    @Test
    void testNextPastTheEndStaysAtTheSentinel() {
        ArrayPostingEnum postings = postings(new int[] {5}, new int[] {2}, 1);

        assertEquals(5, postings.nextDoc());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.docId());
        assertEquals(1L, postings.cost());
    }

    @Test
    void testIgnoresSlotsPastSize() {
        ArrayPostingEnum postings = postings(
                new int[] {5, 7, 99},
                new int[] {2, 4, 8},
                2
        );

        assertEquals(5, postings.nextDoc());
        assertEquals(2, postings.freq());
        assertEquals(7, postings.nextDoc());
        assertEquals(4, postings.freq());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
        assertEquals(2L, postings.cost());
    }

    @Test
    void testEmptyEnumIsExhausted() {
        ArrayPostingEnum postings = postings(new int[0], new int[0], 0);

        assertEquals(-1, postings.docId());
        assertEquals(0L, postings.cost());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());
    }

    @Test
    void testFreqBeforeNextThrows() {
        ArrayPostingEnum postings = postings(new int[] {5}, new int[] {2}, 1);

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                postings::freq
        );

        assertEquals("Iterator is not positioned on a document", ex.getMessage());
    }

    @Test
    void testFreqAfterEndThrows() {
        ArrayPostingEnum postings = postings(new int[] {5}, new int[] {2}, 1);

        assertEquals(5, postings.nextDoc());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.nextDoc());

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                postings::freq
        );

        assertEquals("Iterator is not positioned on a document", ex.getMessage());
    }

    @Test
    void testFreqOnAnEmptyEnumThrows() {
        ArrayPostingEnum postings = postings(new int[0], new int[0], 0);

        postings.nextDoc();

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                postings::freq
        );

        assertEquals("Iterator is not positioned on a document", ex.getMessage());
    }

    @Test
    void testAdvanceToAnExistingDoc() {
        ArrayPostingEnum postings = postings(new int[] {1, 3, 10}, new int[] {5, 6, 7}, 3);

        assertEquals(3, postings.advance(3));
        assertEquals(3, postings.docId());
        assertEquals(6, postings.freq());
    }

    @Test
    void testAdvanceBetweenDocsLandsOnTheNext() {
        ArrayPostingEnum postings = postings(new int[] {1, 3, 10}, new int[] {5, 6, 7}, 3);

        assertEquals(10, postings.advance(4));
        assertEquals(7, postings.freq());
    }

    @Test
    void testAdvanceToTheCurrentDocStays() {
        ArrayPostingEnum postings = postings(new int[] {1, 3, 10}, new int[] {5, 6, 7}, 3);

        assertEquals(3, postings.advance(3));
        assertEquals(3, postings.advance(3));
        assertEquals(3, postings.advance(2));
        assertEquals(6, postings.freq());
    }

    @Test
    void testAdvanceToZeroFromTheStart() {
        ArrayPostingEnum postings = postings(new int[] {0, 2}, new int[] {4, 5}, 2);

        assertEquals(0, postings.advance(0));
        assertEquals(4, postings.freq());
    }

    @Test
    void testAdvancePastTheEndReturnsTheSentinel() {
        ArrayPostingEnum postings = postings(new int[] {1, 3}, new int[] {4, 5}, 2);

        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.advance(4));
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.docId());
        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.advance(PostingsEnum.NO_MORE_DOCS));
    }

    @Test
    void testAdvanceOnAnEmptyEnumReturnsTheSentinel() {
        ArrayPostingEnum postings = postings(new int[0], new int[0], 0);

        assertEquals(PostingsEnum.NO_MORE_DOCS, postings.advance(0));
    }

    @Test
    void testAdvanceToTheLastDoc() {
        ArrayPostingEnum postings = postings(new int[] {1, 3}, new int[] {4, 5}, 2);

        assertEquals(3, postings.advance(3));
        assertEquals(5, postings.freq());
    }

    @Test
    void testNegativeAdvanceTargetThrowsAndDoesNotMove() {
        ArrayPostingEnum postings = postings(new int[] {1, 3}, new int[] {4, 5}, 2);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> postings.advance(-1)
        );

        assertEquals("Target document ID cannot be negative", ex.getMessage());
        assertEquals(-1, postings.docId());
        assertEquals(1, postings.nextDoc());
    }

    private static ArrayPostingEnum postings(int[] docIds, int[] freqs, int size) {
        return new ArrayPostingEnum(docIds, freqs, size);
    }
}
