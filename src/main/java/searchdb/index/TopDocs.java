package searchdb.index;

import java.util.List;
import java.util.Objects;



public record TopDocs(
        long totalHits,
        List<ScoreDoc> scoreDocs
) {
    public TopDocs {
        scoreDocs = List.copyOf(
                Objects.requireNonNull(scoreDocs, "Score docs")
        );

        if (totalHits < scoreDocs.size()) {
            throw new IllegalArgumentException(
                    "Total hits cannot be less than returned hits"
            );
        }
    }

    public int size() {
        return scoreDocs.size();
    }

    public boolean isEmpty() {
        return scoreDocs.isEmpty();
    }
}