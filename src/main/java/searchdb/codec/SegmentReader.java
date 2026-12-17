package searchdb.codec;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

import searchdb.document.Term;
import searchdb.index.PostingsEnum;
import searchdb.index.TermsEnum;
import searchdb.store.Directory;
import searchdb.store.IndexInput;
import searchdb.util.BytesRef;

// Reads one version-1 segment.
// The terms file is loaded into a sorted array. Postings stay in the file.
public final class SegmentReader implements Closeable {

    private static final int MIN_TERM_RECORD = 28;

    private final long segmentId;
    private final IndexInput termsInput;
    private final IndexInput postingsInput;
    private final long postingsDataStart;
    private final Term[] terms;
    private final long[] offsets;
    private final int[] docFreqs;
    private final long[] totalTermFreqs;

    private boolean closed;

    public SegmentReader(Directory directory) throws IOException {
        Objects.requireNonNull(directory, "Directory");
        IndexInput termsIn = directory.openInput(SegmentWriter.TERMS_FILE);
        IndexInput postingsIn = null;
        try {
            postingsIn = directory.openInput(SegmentWriter.POSTINGS_FILE);
            long termsId = CodecHeader.read(termsIn, SegmentWriter.TERMS_FORMAT);
            long postingsId = CodecHeader.read(postingsIn, SegmentWriter.POSTINGS_FORMAT);
            if (termsId != postingsId) {
                throw new IOException("segment id mismatch");
            }

            long dataStart = postingsIn.position();
            long payloadLength = postingsIn.length() - dataStart;
            LoadedTerms loaded = readTerms(termsIn, payloadLength);

            this.segmentId = termsId;
            this.termsInput = termsIn;
            this.postingsInput = postingsIn;
            this.postingsDataStart = dataStart;
            this.terms = loaded.terms;
            this.offsets = loaded.offsets;
            this.docFreqs = loaded.docFreqs;
            this.totalTermFreqs = loaded.totalTermFreqs;
        } catch (IOException | RuntimeException | Error ex) {
            closeQuietly(termsIn, ex);
            closeQuietly(postingsIn, ex);
            throw ex;
        }
    }

    public long segmentId() throws IOException {
        ensureOpen();
        return segmentId;
    }

    public int numTerms() throws IOException {
        ensureOpen();
        return terms.length;
    }

    public TermsEnum terms(String field) throws IOException {
        ensureOpen();
        Objects.requireNonNull(field, "Field");
        int from = lowerBound(field);
        int to = from;
        while (to < terms.length && terms[to].field().equals(field)) {
            to++;
        }
        return new FieldTermsEnum(terms, from, to);
    }

    public PostingsEnum postings(Term term) throws IOException {
        ensureOpen();
        int index = indexOf(Objects.requireNonNull(term, "Term"));
        if (index < 0) {
            return null;
        }
        return new V1PostingsEnum(
                postingsInput,
                Math.addExact(postingsDataStart, offsets[index]),
                docFreqs[index]
        );
    }

    public int docFreq(Term term) throws IOException {
        ensureOpen();
        int index = indexOf(Objects.requireNonNull(term, "Term"));
        return index < 0 ? 0 : docFreqs[index];
    }

    public long totalTermFreq(Term term) throws IOException {
        ensureOpen();
        int index = indexOf(Objects.requireNonNull(term, "Term"));
        return index < 0 ? 0 : totalTermFreqs[index];
    }

    @Override
    public void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        IOException failure = null;
        try {
            termsInput.close();
        } catch (IOException ex) {
            failure = ex;
        }
        try {
            postingsInput.close();
        } catch (IOException ex) {
            if (failure == null) {
                failure = ex;
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    private int indexOf(Term term) {
        return Arrays.binarySearch(terms, term);
    }

    private int lowerBound(String field) {
        int low = 0;
        int high = terms.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (terms[mid].field().compareTo(field) < 0) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
    }

    private void ensureOpen() throws IOException {
        if (closed) {
            throw new IOException("SegmentReader is closed");
        }
    }

    private static LoadedTerms readTerms(IndexInput in, long postingsPayloadLength)
            throws IOException {
        int count = in.readInt();
        if (count < 0) {
            throw new IOException("term count is negative");
        }

        long remaining = in.length() - in.position();
        if ((long) count * MIN_TERM_RECORD > remaining) {
            throw new IOException("term count does not fit");
        }

        Term[] terms = new Term[count];
        long[] offsets = new long[count];
        int[] docFreqs = new int[count];
        long[] totalTermFreqs = new long[count];
        long expectedOffset = 0;
        Term previous = null;

        for (int i = 0; i < count; i++) {
            String field = readUtf8(in);
            BytesRef bytes = readBytes(in);
            long offset = in.readLong();
            int docFreq = in.readInt();
            long totalTermFreq = in.readLong();

            if (offset != expectedOffset) {
                throw new IOException("postings are not packed");
            }
            if (docFreq <= 0) {
                throw new IOException("doc freq must be positive");
            }

            long end = pairEnd(offset, docFreq);
            if (end > postingsPayloadLength) {
                throw new IOException("postings extend past the file");
            }
            if (totalTermFreq < docFreq) {
                throw new IOException("total term freq is too small");
            }

            Term term = new Term(field, bytes);
            if (previous != null && previous.compareTo(term) >= 0) {
                throw new IOException("terms are not sorted");
            }

            terms[i] = term;
            offsets[i] = offset;
            docFreqs[i] = docFreq;
            totalTermFreqs[i] = totalTermFreq;
            previous = term;
            expectedOffset = end;
        }

        if (in.position() != in.length()) {
            throw new IOException("trailing bytes");
        }
        if (expectedOffset != postingsPayloadLength) {
            throw new IOException("postings length mismatch");
        }

        return new LoadedTerms(terms, offsets, docFreqs, totalTermFreqs);
    }

    private static long pairEnd(long offset, int docFreq) throws IOException {
        try {
            return Math.addExact(offset, (long) docFreq * V1PostingsEnum.PAIR_BYTES);
        } catch (ArithmeticException ex) {
            throw new IOException("postings extend past the file", ex);
        }
    }

    private static String readUtf8(IndexInput in) throws IOException {
        byte[] bytes = readLengthPrefixed(in);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static BytesRef readBytes(IndexInput in) throws IOException {
        return new BytesRef(readLengthPrefixed(in));
    }

    private static byte[] readLengthPrefixed(IndexInput in) throws IOException {
        int length = in.readInt();
        if (length < 0) {
            throw new IOException("negative length");
        }
        long remaining = in.length() - in.position();
        if (length > remaining) {
            throw new EOFException("read past end");
        }
        byte[] bytes = new byte[length];
        if (length > 0) {
            in.readBytes(bytes, 0, length);
        }
        return bytes;
    }

    private static void closeQuietly(IndexInput input, Throwable failure) {
        if (input == null) {
            return;
        }
        try {
            input.close();
        } catch (IOException ex) {
            failure.addSuppressed(ex);
        }
    }

    private record LoadedTerms(
            Term[] terms,
            long[] offsets,
            int[] docFreqs,
            long[] totalTermFreqs
    ) {
    }

    private static final class FieldTermsEnum extends TermsEnum {

        private final Term[] terms;
        private final int from;
        private final int to;
        private int cursor;

        private FieldTermsEnum(Term[] terms, int from, int to) {
            this.terms = terms;
            this.from = from;
            this.to = to;
            this.cursor = from - 1;
        }

        @Override
        public boolean next() {
            if (cursor < to) {
                cursor++;
            }
            return cursor < to;
        }

        @Override
        public Term term() {
            if (cursor < from || cursor >= to) {
                throw new IllegalStateException(
                        "Iterator is not positioned on a term"
                );
            }
            return terms[cursor];
        }
    }
}
