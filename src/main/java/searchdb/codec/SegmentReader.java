package searchdb.codec;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

import searchdb.document.Term;
import searchdb.index.PostingsEnum;
import searchdb.index.TermsEnum;
import searchdb.store.Directory;
import searchdb.store.IndexInput;
import searchdb.util.BytesRef;

// Reads one segment.
// The terms file keeps a sparse block index in heap. Each lookup reads one block.
// Postings stay in the postings file.
// Lookups share one terms cursor, so they are not safe to run at the same time.
public final class SegmentReader implements Closeable {

    private static final int MIN_TERM_RECORD = 28;

    private static final int MIN_INDEX_ENTRY = 16;

    private final long segmentId;
    private final IndexInput termsInput;
    private final IndexInput postingsInput;
    private final long postingsDataStart;
    private final int numTerms;
    private final Term[] blockFirstTerms;
    private final long[] blockOffsets;

    private boolean closed;

    public SegmentReader(Directory directory) throws IOException {
        Objects.requireNonNull(directory, "Directory");
        IndexInput termsIn = directory.openInput(SegmentWriter.TERMS_FILE);
        IndexInput postingsIn = null;
        try {
            postingsIn = directory.openInput(SegmentWriter.POSTINGS_FILE);
            long termsId = CodecHeader.read(
                    termsIn,
                    SegmentWriter.TERMS_FORMAT,
                    SegmentWriter.TERMS_VERSION
            );
            long postingsId = CodecHeader.read(
                    postingsIn,
                    SegmentWriter.POSTINGS_FORMAT,
                    SegmentWriter.POSTINGS_VERSION
            );
            if (termsId != postingsId) {
                throw new IOException("segment id mismatch");
            }

            long dataStart = postingsIn.position();
            long payloadLength = postingsIn.length() - dataStart;
            LoadedIndex loaded = readIndex(termsIn, payloadLength);

            this.segmentId = termsId;
            this.termsInput = termsIn;
            this.postingsInput = postingsIn;
            this.postingsDataStart = dataStart;
            this.numTerms = loaded.numTerms;
            this.blockFirstTerms = loaded.blockFirstTerms;
            this.blockOffsets = loaded.blockOffsets;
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
        return numTerms;
    }

    public TermsEnum terms(String field) throws IOException {
        ensureOpen();
        Objects.requireNonNull(field, "Field");
        return new FieldTermsEnum(field);
    }

    public PostingsEnum postings(Term term) throws IOException {
        TermLookup hit = lookup(term);
        if (hit == null) {
            return null;
        }
        return new V1PostingsEnum(
                postingsInput,
                Math.addExact(postingsDataStart, hit.offset),
                hit.docFreq
        );
    }

    public int docFreq(Term term) throws IOException {
        TermLookup hit = lookup(term);
        return hit == null ? 0 : hit.docFreq;
    }

    public long totalTermFreq(Term term) throws IOException {
        TermLookup hit = lookup(term);
        return hit == null ? 0 : hit.totalTermFreq;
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

    private TermLookup lookup(Term term) throws IOException {
        ensureOpen();
        Objects.requireNonNull(term, "Term");
        int block = floorBlock(term);
        if (block < 0) {
            return null;
        }
        return scanBlock(block, term);
    }

    // Greatest block whose first term is <= target.
    // binarySearch miss returns -(insertionPoint) - 1.
    private int floorBlock(Term target) {
        if (blockFirstTerms.length == 0) {
            return -1;
        }
        int result = Arrays.binarySearch(blockFirstTerms, target);
        if (result >= 0) {
            return result;
        }
        return -result - 2;
    }

    private TermLookup scanBlock(int block, Term target) throws IOException {
        termsInput.seek(blockOffsets[block]);
        LoadedTerm[] loaded = readBlock(termsInput);
        for (LoadedTerm term : loaded) {
            int cmp = term.term.compareTo(target);
            if (cmp == 0) {
                return new TermLookup(
                        term.offset,
                        term.docFreq,
                        term.totalTermFreq
                );
            }
            if (cmp > 0) {
                return null;
            }
        }
        return null;
    }

    private void ensureOpen() throws IOException {
        if (closed) {
            throw new IOException("SegmentReader is closed");
        }
    }

    // Open still walks every block once, so a corrupt file fails here.
    // After the walk, only the sparse index stays in heap.
    private static LoadedIndex readIndex(IndexInput in, long postingsPayloadLength)
            throws IOException {
        int termCount = in.readInt();
        if (termCount < 0) {
            throw new IOException("term count is negative");
        }

        int blockCount = in.readInt();
        if (blockCount < 0) {
            throw new IOException("block count is negative");
        }
        if (blockCount != SegmentWriter.blockCount(termCount)) {
            throw new IOException("block count does not match term count");
        }

        long remaining = in.length() - in.position();
        if ((long) blockCount * MIN_INDEX_ENTRY > remaining) {
            throw new IOException("term count does not fit");
        }

        Term[] blockFirstTerms = new Term[blockCount];
        long[] blockOffsets = new long[blockCount];
        Term previousFirst = null;
        for (int i = 0; i < blockCount; i++) {
            Term first = new Term(readUtf8(in), readBytes(in));
            long offset = in.readLong();
            if (previousFirst != null && previousFirst.compareTo(first) >= 0) {
                throw new IOException("terms are not sorted");
            }
            blockFirstTerms[i] = first;
            blockOffsets[i] = offset;
            previousFirst = first;
        }

        long blocksStart = in.position();
        if (blockCount == 0) {
            if (in.position() != in.length()) {
                throw new IOException("trailing bytes");
            }
            if (postingsPayloadLength != 0) {
                throw new IOException("postings length mismatch");
            }
            return new LoadedIndex(0, blockFirstTerms, blockOffsets);
        }

        if (blockOffsets[0] != blocksStart) {
            throw new IOException("block offset is wrong");
        }

        int seen = 0;
        long expectedPostings = 0;
        Term previous = null;
        for (int block = 0; block < blockCount; block++) {
            if (blockOffsets[block] != in.position()) {
                throw new IOException("block offset is wrong");
            }
            if (block > 0 && blockOffsets[block] <= blockOffsets[block - 1]) {
                throw new IOException("block offset is wrong");
            }

            LoadedTerm[] loaded = readBlock(in);
            for (int i = 0; i < loaded.length; i++) {
                LoadedTerm term = loaded[i];
                if (term.offset != expectedPostings) {
                    throw new IOException("postings are not packed");
                }
                if (term.docFreq <= 0) {
                    throw new IOException("doc freq must be positive");
                }

                long end = pairEnd(term.offset, term.docFreq);
                if (end > postingsPayloadLength) {
                    throw new IOException("postings extend past the file");
                }
                if (term.totalTermFreq < term.docFreq) {
                    throw new IOException("total term freq is too small");
                }
                if (previous != null && previous.compareTo(term.term) >= 0) {
                    throw new IOException("terms are not sorted");
                }
                if (i == 0 && !term.term.equals(blockFirstTerms[block])) {
                    throw new IOException("block index does not match block");
                }

                previous = term.term;
                expectedPostings = end;
                seen++;
            }
        }

        if (seen != termCount) {
            throw new IOException("term count does not match blocks");
        }
        if (in.position() != in.length()) {
            throw new IOException("trailing bytes");
        }
        if (expectedPostings != postingsPayloadLength) {
            throw new IOException("postings length mismatch");
        }

        return new LoadedIndex(termCount, blockFirstTerms, blockOffsets);
    }

    private static int readBlockCount(IndexInput in) throws IOException {
        int count = in.readInt();
        if (count <= 0 || count > SegmentWriter.TERMS_PER_BLOCK) {
            throw new IOException("block term count is invalid");
        }
        return count;
    }

    private static LoadedTerm[] readBlock(IndexInput in) throws IOException {
        int count = readBlockCount(in);
        BytesRef prefix = readBytes(in);
        long remaining = in.length() - in.position();
        if ((long) count * MIN_TERM_RECORD > remaining) {
            throw new IOException("term count does not fit");
        }

        LoadedTerm[] terms = new LoadedTerm[count];
        String blockField = null;
        for (int i = 0; i < count; i++) {
            terms[i] = readTerm(in, prefix, blockField);
            if (i == 0) {
                blockField = terms[i].term.field();
            }
        }
        return terms;
    }

    private static LoadedTerm readTerm(IndexInput in, BytesRef prefix, String blockField)
            throws IOException {
        String field = readUtf8(in);
        BytesRef suffix = readBytes(in);
        if (prefix.length > 0 && blockField != null && !blockField.equals(field)) {
            throw new IOException("block prefix does not match");
        }
        BytesRef rebuilt = rebuild(prefix, suffix);
        long offset = in.readLong();
        int docFreq = in.readInt();
        long totalTermFreq = in.readLong();
        return new LoadedTerm(new Term(field, rebuilt), offset, docFreq, totalTermFreq);
    }

    private static BytesRef rebuild(BytesRef prefix, BytesRef suffix) throws IOException {
        try {
            byte[] bytes = new byte[Math.addExact(prefix.length, suffix.length)];
            System.arraycopy(prefix.bytes, prefix.offset, bytes, 0, prefix.length);
            System.arraycopy(suffix.bytes, suffix.offset, bytes, prefix.length, suffix.length);
            return new BytesRef(bytes);
        } catch (ArithmeticException ex) {
            throw new IOException("term length overflow", ex);
        }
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

    private record LoadedIndex(int numTerms, Term[] blockFirstTerms, long[] blockOffsets) {
    }

    private record LoadedTerm(Term term, long offset, int docFreq, long totalTermFreq) {
    }

    private record TermLookup(long offset, int docFreq, long totalTermFreq) {
    }

    private final class FieldTermsEnum extends TermsEnum {

        private final String field;
        private int block;
        private Term[] blockTerms;
        private int cursor;
        private Term current;
        private boolean started;
        private boolean done;

        private FieldTermsEnum(String field) {
            this.field = field;
            this.block = 0;
            this.cursor = -1;
        }

        @Override
        public boolean next() {
            if (done) {
                return false;
            }
            try {
                ensureOpen();
                if (!started) {
                    started = true;
                    block = startBlock();
                    blockTerms = null;
                    cursor = -1;
                }
                while (true) {
                    if (blockTerms == null || cursor + 1 >= blockTerms.length) {
                        if (!loadNextBlock()) {
                            done = true;
                            current = null;
                            return false;
                        }
                    } else {
                        cursor++;
                    }

                    Term term = blockTerms[cursor];
                    int cmp = term.field().compareTo(field);
                    if (cmp == 0) {
                        current = term;
                        return true;
                    }
                    if (cmp > 0) {
                        done = true;
                        current = null;
                        return false;
                    }
                }
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }

        @Override
        public Term term() {
            if (current == null) {
                throw new IllegalStateException(
                        "Iterator is not positioned on a term"
                );
            }
            return current;
        }

        private int startBlock() {
            int floor = floorBlock(new Term(field, ""));
            return Math.max(floor, 0);
        }

        private boolean loadNextBlock() throws IOException {
            if (blockTerms != null) {
                block++;
            }
            if (block >= blockFirstTerms.length) {
                return false;
            }
            termsInput.seek(blockOffsets[block]);
            LoadedTerm[] loaded = readBlock(termsInput);
            blockTerms = new Term[loaded.length];
            for (int i = 0; i < loaded.length; i++) {
                blockTerms[i] = loaded[i].term;
            }
            cursor = 0;
            return true;
        }
    }
}
