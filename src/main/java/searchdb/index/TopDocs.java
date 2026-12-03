package searchdb.index;

import java.util.List;
import java.util.Objects;

public final class TopDocs {

    private final long totalHits;
    private final List<ScoreDoc> scoreDocs;

    public TopDocs(long totalHits, List<ScoreDoc> scoreDocs) {
        this.scoreDocs = List.copyOf(
                Objects.requireNonNull(scoreDocs, "Score docs")
        );

        if (totalHits < this.scoreDocs.size()) {
            throw new IllegalArgumentException(
                    "Total hits cannot be less than returned hits"
            );
        }

        this.totalHits = totalHits;
    }

    public long totalHits() {
        return totalHits;
    }

    public List<ScoreDoc> scoreDocs() {
        return scoreDocs;
    }

    public int size() {
        return scoreDocs.size();
    }

    public boolean isEmpty() {
        return scoreDocs.isEmpty();
    }

    @Override
    public String toString() {
        return "TopDocs{totalHits=" + totalHits
                + ", scoreDocs=" + scoreDocs + "}";
    }
}
