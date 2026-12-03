package searchdb.index;

public record ScoreDoc(
    int docId,
    float score
) {
public ScoreDoc {
    if (docId < 0 || docId == Integer.MAX_VALUE) {
        throw new IllegalArgumentException(
                "Invalid document ID"
        );
    }

    if (!Float.isFinite(score)) {
        throw new IllegalArgumentException(
                "Score must be finite"
        );
    }
}
}