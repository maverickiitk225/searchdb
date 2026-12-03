package searchdb.search;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import searchdb.document.Document;
import searchdb.index.MemoryIndex;
import searchdb.index.PostingsEnum;

public final class IndexSearcher {

    private final MemoryIndex index;

    public IndexSearcher(MemoryIndex index) {
        this.index = Objects.requireNonNull(
                index, "Index cannot be null"
        );
    }

    public List<Integer> search(Query query) {
        Objects.requireNonNull(query, "Query cannot be null");

        if (query instanceof TermQuery termQuery) {
            return searchTerm(termQuery);
        }

        throw new UnsupportedOperationException(
                "Unsupported query type: "
                        + query.getClass().getSimpleName()
        );
    }

    private List<Integer> searchTerm(TermQuery query) {
        PostingsEnum postings = index.postings(query.term());

        if (postings == null) {
            return List.of();
        }

        List<Integer> results = new ArrayList<>();

        int docId;

        while ((docId = postings.nextDoc())
                != PostingsEnum.NO_MORE_DOCS) {
            results.add(docId);
        }

        return List.copyOf(results);
    }

    public Document document(int docId) {
        return index.document(docId);
    }
}