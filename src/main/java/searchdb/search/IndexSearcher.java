package searchdb.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;

import searchdb.document.Document;
import searchdb.index.MemoryIndex;
import searchdb.index.PostingsEnum;
import searchdb.index.ScoreDoc;
import searchdb.index.TopDocs;


public final class IndexSearcher {

    private static final Comparator<ScoreDoc> BEST_FIRST =
            Comparator.comparingDouble(ScoreDoc::score)
                    .reversed()
                    .thenComparingInt(ScoreDoc::docId);

    private static final Comparator<ScoreDoc> WORST_FIRST =
            BEST_FIRST.reversed();

    private final MemoryIndex index;

    public IndexSearcher(MemoryIndex index) {
        this.index = Objects.requireNonNull(
                index, "Index cannot be null"
        );
    }

    public TopDocs search(Query query, int topK) {
        Objects.requireNonNull(query, "Query cannot be null");

        if (topK <= 0) {
            throw new IllegalArgumentException(
                    "topK must be positive"
            );
        }

        if (query instanceof TermQuery termQuery) {
            return searchTerm(termQuery, topK);
        }

        throw new UnsupportedOperationException(
                "Unsupported query type: "
                        + query.getClass().getSimpleName()
        );
    }

    private TopDocs searchTerm(TermQuery query, int topK) {
        PostingsEnum postings = index.postings(query.term());

        if (postings == null) {
            return new TopDocs(0, List.of());
        }

        PriorityQueue<ScoreDoc> heap =
                new PriorityQueue<>(WORST_FIRST);

        long totalHits = 0;
        int docId;

        while ((docId = postings.nextDoc())
                != PostingsEnum.NO_MORE_DOCS) {

            totalHits++;

            float score = postings.freq();

            ScoreDoc hit = new ScoreDoc(docId, score);

            if (heap.size() < topK) {
                heap.offer(hit);
            } else if (BEST_FIRST.compare(hit, heap.peek()) < 0) {
                heap.poll();
                heap.offer(hit);
            }
        }

        List<ScoreDoc> results = new ArrayList<>(heap);
        results.sort(BEST_FIRST);

        return new TopDocs(totalHits, results);
    }

    public Document document(int docId) {
        return index.document(docId);
    }
}