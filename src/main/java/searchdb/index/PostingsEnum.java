package searchdb.index;

public abstract class PostingsEnum {

    public static final int NO_MORE_DOCS = Integer.MAX_VALUE;

    public abstract int nextDoc();

    public abstract int docId();

    public abstract int freq();

    public abstract long cost();

    public int advance(int target) {
        if (target < 0) {
            throw new IllegalArgumentException(
                    "Target document ID cannot be negative"
            );
        }

        int doc = docId();

        while (doc < target) {
            doc = nextDoc();
        }

        return doc;
    }
}
