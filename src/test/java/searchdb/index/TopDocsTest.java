package searchdb.index;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

public class TopDocsTest {

    @Test
    void testConstructorRoundTripsTotalHitsAndScoreDocs() {
        List<ScoreDoc> hits = List.of(
                new ScoreDoc(1, 2f),
                new ScoreDoc(4, 1f)
        );

        TopDocs topDocs = new TopDocs(5, hits);

        assertEquals(5L, topDocs.totalHits());
        assertEquals(hits, topDocs.scoreDocs());
        assertEquals(2, topDocs.size());
        assertFalse(topDocs.isEmpty());
    }

    @Test
    void testEmptyTopDocs() {
        TopDocs topDocs = new TopDocs(0, List.of());

        assertEquals(0L, topDocs.totalHits());
        assertEquals(List.of(), topDocs.scoreDocs());
        assertEquals(0, topDocs.size());
        assertTrue(topDocs.isEmpty());
    }

    @Test
    void testOneHit() {
        ScoreDoc hit = new ScoreDoc(0, 1f);
        TopDocs topDocs = new TopDocs(1, List.of(hit));

        assertEquals(List.of(hit), topDocs.scoreDocs());
        assertEquals(1, topDocs.size());
        assertFalse(topDocs.isEmpty());
    }

    @Test
    void testTotalHitsMayExceedReturnedHits() {
        TopDocs topDocs = new TopDocs(Long.MAX_VALUE, List.of(new ScoreDoc(0, 1f)));

        assertEquals(Long.MAX_VALUE, topDocs.totalHits());
        assertEquals(1, topDocs.size());
    }

    @Test
    void testTotalHitsEqualToReturnedHits() {
        List<ScoreDoc> hits = List.of(new ScoreDoc(0, 1f), new ScoreDoc(1, 1f));
        TopDocs topDocs = new TopDocs(2, hits);

        assertEquals(2L, topDocs.totalHits());
        assertEquals(hits, topDocs.scoreDocs());
    }

    @Test
    void testOrderIsPreserved() {
        List<ScoreDoc> hits = List.of(
                new ScoreDoc(2, 0.5f),
                new ScoreDoc(0, 4f)
        );

        assertEquals(hits, new TopDocs(2, hits).scoreDocs());
    }

    @Test
    void testDuplicateDocIdsAreKept() {
        List<ScoreDoc> hits = List.of(
                new ScoreDoc(1, 3f),
                new ScoreDoc(1, 1f)
        );

        assertEquals(hits, new TopDocs(2, hits).scoreDocs());
    }

    @Test
    void testInputListIsCopied() {
        List<ScoreDoc> input = new ArrayList<>();
        input.add(new ScoreDoc(0, 1f));
        TopDocs topDocs = new TopDocs(1, input);

        input.add(new ScoreDoc(1, 2f));

        assertEquals(List.of(new ScoreDoc(0, 1f)), topDocs.scoreDocs());
        assertNotSame(input, topDocs.scoreDocs());
    }

    @Test
    void testScoreDocsRejectsModification() {
        TopDocs topDocs = new TopDocs(1, List.of(new ScoreDoc(0, 1f)));

        assertThrows(
                UnsupportedOperationException.class,
                () -> topDocs.scoreDocs().add(new ScoreDoc(1, 1f))
        );
        assertEquals(1, topDocs.size());
    }

    @Test
    void testToString() {
        TopDocs topDocs = new TopDocs(2, List.of(new ScoreDoc(1, 0.5f)));

        assertEquals(
                "TopDocs{totalHits=2, scoreDocs=[ScoreDoc[docId=1, score=0.5]]}",
                topDocs.toString()
        );
    }

    @Test
    void testNullScoreDocsThrows() {
        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> new TopDocs(0, null)
        );

        assertEquals("Score docs", ex.getMessage());
    }

    @Test
    void testNullScoreDocElementThrows() {
        List<ScoreDoc> hits = new ArrayList<>();
        hits.add(null);

        NullPointerException ex = assertThrows(
                NullPointerException.class,
                () -> new TopDocs(1, hits)
        );

        assertNull(ex.getMessage());
    }

    @Test
    void testTotalHitsLessThanReturnedHitsThrows() {
        List<ScoreDoc> hits = List.of(new ScoreDoc(0, 1f), new ScoreDoc(1, 1f));

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new TopDocs(1, hits)
        );

        assertEquals("Total hits cannot be less than returned hits", ex.getMessage());
    }

    @Test
    void testNegativeTotalHitsThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new TopDocs(-1, List.of())
        );

        assertEquals("Total hits cannot be less than returned hits", ex.getMessage());
    }

    @Test
    void testZeroTotalHitsWithAHitThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new TopDocs(0, List.of(new ScoreDoc(0, 1f)))
        );

        assertEquals("Total hits cannot be less than returned hits", ex.getMessage());
    }
}
