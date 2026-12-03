package searchdb.index;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class ScoreDocTest {

    @Test
    void testConstructorRoundTripsDocIdAndScore() {
        ScoreDoc hit = new ScoreDoc(3, 1.5f);

        assertEquals(3, hit.docId());
        assertEquals(1.5f, hit.score());
    }

    @Test
    void testZeroDocIdIsValid() {
        ScoreDoc hit = new ScoreDoc(0, 1f);

        assertEquals(0, hit.docId());
    }

    @Test
    void testZeroScoreIsValid() {
        ScoreDoc hit = new ScoreDoc(1, 0f);

        assertEquals(0f, hit.score());
    }

    @Test
    void testNegativeScoreIsValid() {
        ScoreDoc hit = new ScoreDoc(1, -2.5f);

        assertEquals(-2.5f, hit.score());
    }

    @Test
    void testLastValidDocIdIsAccepted() {
        int docId = Integer.MAX_VALUE - 1;
        ScoreDoc hit = new ScoreDoc(docId, Float.MAX_VALUE);

        assertEquals(docId, hit.docId());
        assertEquals(Float.MAX_VALUE, hit.score());
    }

    @Test
    void testEqualsSameInstance() {
        ScoreDoc hit = new ScoreDoc(1, 2f);

        assertEquals(hit, hit);
    }

    @Test
    void testEqualScoreDocsAreEqual() {
        assertEquals(new ScoreDoc(1, 2f), new ScoreDoc(1, 2f));
    }

    @Test
    void testEqualScoreDocsHaveEqualHashCodes() {
        ScoreDoc left = new ScoreDoc(1, 2f);
        ScoreDoc right = new ScoreDoc(1, 2f);

        assertEquals(left.hashCode(), right.hashCode());
    }

    @Test
    void testDifferentDocIdIsNotEqual() {
        assertNotEquals(new ScoreDoc(1, 2f), new ScoreDoc(2, 2f));
    }

    @Test
    void testDifferentScoreIsNotEqual() {
        assertNotEquals(new ScoreDoc(1, 2f), new ScoreDoc(1, 3f));
    }

    @Test
    void testEqualsNull() {
        assertNotEquals(null, new ScoreDoc(1, 2f));
    }

    @Test
    void testEqualsDifferentType() {
        assertNotEquals(new ScoreDoc(1, 2f), "1:2.0");
    }

    @Test
    void testToString() {
        assertEquals(
                "ScoreDoc[docId=3, score=1.5]",
                new ScoreDoc(3, 1.5f).toString()
        );
    }

    @Test
    void testNegativeDocIdThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new ScoreDoc(-1, 1f)
        );

        assertEquals("Invalid document ID", ex.getMessage());
    }

    @Test
    void testSentinelDocIdThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new ScoreDoc(Integer.MAX_VALUE, 1f)
        );

        assertEquals("Invalid document ID", ex.getMessage());
    }

    @Test
    void testNaNScoreThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new ScoreDoc(0, Float.NaN)
        );

        assertEquals("Score must be finite", ex.getMessage());
    }

    @Test
    void testPositiveInfinityScoreThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new ScoreDoc(0, Float.POSITIVE_INFINITY)
        );

        assertEquals("Score must be finite", ex.getMessage());
    }

    @Test
    void testNegativeInfinityScoreThrows() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new ScoreDoc(0, Float.NEGATIVE_INFINITY)
        );

        assertEquals("Score must be finite", ex.getMessage());
    }
}
