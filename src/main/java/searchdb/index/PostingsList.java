package searchdb.index;

import java.util.Arrays;

public final class PostingsList {

    private static final int INITIAL_CAPACITY = 4;

    private int[] docIds = new int[INITIAL_CAPACITY];
    private int[] freqs = new int[INITIAL_CAPACITY];

    private int size = 0;
    private long totalTermFreq = 0;

    public void add(int docId) {
        add(docId, 1);
    }

    public void add(int docId, int freq) {
        if (docId < 0 || docId == PostingsEnum.NO_MORE_DOCS) {
            throw new IllegalArgumentException(
                    "Invalid document ID"
            );
        }

        if (freq <= 0) {
            throw new IllegalArgumentException(
                    "Frequency must be positive"
            );
        }

        if (size > 0) {
            int lastDocId = docIds[size - 1];

            if (docId < lastDocId) {
                throw new IllegalArgumentException(
                        "Document IDs must be added in ascending order"
                );
            }

            if (docId == lastDocId) {
                freqs[size - 1] = Math.addExact(
                        freqs[size - 1], freq
                );

                totalTermFreq += freq;
                return;
            }
        }

        grow(size + 1);

        docIds[size] = docId;
        freqs[size] = freq;

        size++;
        totalTermFreq += freq;
    }

    private void grow(int minCapacity) {
        if (minCapacity <= docIds.length) {
            return;
        }

        int newCapacity = Math.max(
                minCapacity,
                docIds.length * 2
        );

        docIds = Arrays.copyOf(docIds, newCapacity);
        freqs = Arrays.copyOf(freqs, newCapacity);
    }

    public int docFreq() {
        return size;
    }

    public long totalTermFreq() {
        return totalTermFreq;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public PostingsEnum iterator() {
        return new ArrayPostingEnum(docIds, freqs, size);
    }
}
