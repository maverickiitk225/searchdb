package searchdb.codec;

import java.io.IOException;
import java.io.UncheckedIOException;

import searchdb.index.PostingsEnum;
import searchdb.store.IndexInput;

// One term's postings in the version-1 postings file.
// Each pair is a 4-byte doc id and a 4-byte frequency.
// nextDoc seeks, so two enums can share one IndexInput.
public final class V1PostingsEnum extends PostingsEnum {

    static final int PAIR_BYTES = 8;

    private final IndexInput input;
    private final long start;
    private final int count;

    private int cursor = -1;
    private int doc = -1;
    private int freq;

    V1PostingsEnum(IndexInput input, long start, int count) {
        if (start < 0 || count < 0) {
            throw new IllegalArgumentException("postings range is negative");
        }
        this.input = input;
        this.start = start;
        this.count = count;
    }

    @Override
    public int nextDoc() {
        if (cursor + 1 >= count) {
            cursor = count;
            doc = NO_MORE_DOCS;
            return doc;
        }

        try {
            long pair = (long) (cursor + 1) * PAIR_BYTES;
            input.seek(Math.addExact(start, pair));
            int nextDoc = input.readInt();
            int nextFreq = input.readInt();
            if (nextDoc < 0 || nextDoc == NO_MORE_DOCS || nextDoc <= doc) {
                throw new IOException("document ids are not sorted");
            }
            if (nextFreq <= 0) {
                throw new IOException("frequency must be positive");
            }
            cursor++;
            doc = nextDoc;
            freq = nextFreq;
            return doc;
        } catch (IOException ex) {
            // PostingsEnum does not declare IOException.
            // UncheckedIOException carries the checked exception out.
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public int docId() {
        return doc;
    }

    @Override
    public int freq() {
        if (cursor < 0 || cursor >= count) {
            throw new IllegalStateException(
                    "Iterator is not positioned on a document"
            );
        }
        return freq;
    }

    @Override
    public long cost() {
        return count;
    }
}
