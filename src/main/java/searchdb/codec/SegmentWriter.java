package searchdb.codec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import searchdb.document.Term;
import searchdb.index.MemoryIndex;
import searchdb.index.PostingsEnum;
import searchdb.index.TermsEnum;
import searchdb.store.Directory;
import searchdb.store.IndexOutput;
import searchdb.util.BytesRef;

// Writes one segment from a MemoryIndex.
// terms is the lookup table. postings is the (docId, freq) pairs.
// Each file goes to a temporary name, is synced, then renamed.
public final class SegmentWriter {

    public static final String TERMS_FILE = "terms";

    public static final String POSTINGS_FILE = "postings";

    static final String TERMS_FORMAT = "terms";

    static final String POSTINGS_FORMAT = "postings";

    private static final String TERMS_TEMP = "terms.tmp";

    private static final String POSTINGS_TEMP = "postings.tmp";

    private final Directory directory;
    private final long segmentId;

    public SegmentWriter(Directory directory, long segmentId) {
        this.directory = Objects.requireNonNull(directory, "Directory");
        this.segmentId = segmentId;
    }

    public void write(MemoryIndex index) throws IOException {
        Objects.requireNonNull(index, "Index");
        PendingTerm[] pending = collect(index);

        deleteIfPresent(POSTINGS_TEMP);
        deleteIfPresent(TERMS_TEMP);

        try (IndexOutput out = directory.createOutput(POSTINGS_TEMP)) {
            CodecHeader.write(out, POSTINGS_FORMAT, segmentId);
            for (PendingTerm term : pending) {
                writePostings(out, index, term.term());
            }
        }
        directory.sync(POSTINGS_TEMP);

        try (IndexOutput out = directory.createOutput(TERMS_TEMP)) {
            CodecHeader.write(out, TERMS_FORMAT, segmentId);
            out.writeInt(pending.length);
            for (PendingTerm term : pending) {
                writeTerm(out, term);
            }
        }
        directory.sync(TERMS_TEMP);

        // rename does not replace. The old name is deleted first.
        // A crash between the delete and the rename can drop that file.
        publish(POSTINGS_TEMP, POSTINGS_FILE);
        publish(TERMS_TEMP, TERMS_FILE);
        directory.syncMetaData();
    }

    private PendingTerm[] collect(MemoryIndex index) {
        PendingTerm[] pending = new PendingTerm[index.numTerms()];
        int count = 0;
        long offset = 0;
        Term previous = null;

        for (String field : index.fields()) {
            TermsEnum terms = index.terms(field);
            while (terms.next()) {
                Term term = terms.term();
                if (previous != null && previous.compareTo(term) >= 0) {
                    throw new IllegalStateException("terms are not sorted");
                }

                int docFreq = index.docFreq(term);
                long totalTermFreq = index.totalTermFreq(term);
                pending[count] = new PendingTerm(term, offset, docFreq, totalTermFreq);
                count++;
                offset = Math.addExact(
                        offset,
                        (long) docFreq * V1PostingsEnum.PAIR_BYTES
                );
                previous = term;
            }
        }

        if (count != pending.length) {
            throw new IllegalStateException("term count mismatch");
        }
        return pending;
    }

    private static void writePostings(IndexOutput out, MemoryIndex index, Term term)
            throws IOException {
        PostingsEnum postings = index.postings(term);
        if (postings == null) {
            throw new IllegalStateException("missing postings");
        }

        int count = 0;
        int previous = -1;
        int doc = postings.nextDoc();
        while (doc != PostingsEnum.NO_MORE_DOCS) {
            if (doc <= previous) {
                throw new IllegalStateException("document ids are not sorted");
            }
            int freq = postings.freq();
            if (freq <= 0) {
                throw new IllegalStateException("frequency must be positive");
            }
            out.writeInt(doc);
            out.writeInt(freq);
            previous = doc;
            count++;
            doc = postings.nextDoc();
        }

        if (count != index.docFreq(term)) {
            throw new IllegalStateException("doc freq mismatch");
        }
    }

    private static void writeTerm(IndexOutput out, PendingTerm pending) throws IOException {
        writeUtf8(out, pending.term().field());
        BytesRef bytes = pending.term().bytes();
        out.writeInt(bytes.length);
        if (bytes.length > 0) {
            out.writeBytes(bytes.bytes, bytes.offset, bytes.length);
        }
        out.writeLong(pending.offset());
        out.writeInt(pending.docFreq());
        out.writeLong(pending.totalTermFreq());
    }

    private static void writeUtf8(IndexOutput out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        if (bytes.length > 0) {
            out.writeBytes(bytes, 0, bytes.length);
        }
    }

    private void publish(String temp, String dest) throws IOException {
        deleteIfPresent(dest);
        directory.rename(temp, dest);
    }

    private void deleteIfPresent(String name) throws IOException {
        for (String existing : directory.listAll()) {
            if (name.equals(existing)) {
                directory.deleteFile(name);
                return;
            }
        }
    }

    private record PendingTerm(Term term, long offset, int docFreq, long totalTermFreq) {
    }
}
