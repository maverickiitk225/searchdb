package searchdb.codec;

import java.io.ByteArrayOutputStream;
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
//
// Terms file, version 3:
//   header, term count, block count, block index, then blocks.
// Each block stores one shared prefix, then a suffix for each term.
public final class SegmentWriter {

    public static final String TERMS_FILE = "terms";

    public static final String POSTINGS_FILE = "postings";

    static final String TERMS_FORMAT = "terms";

    static final String POSTINGS_FORMAT = "postings";

    static final int TERMS_VERSION = 3;

    static final int POSTINGS_VERSION = 1;

    static final int TERMS_PER_BLOCK = 4;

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
            CodecHeader.write(out, POSTINGS_FORMAT, POSTINGS_VERSION, segmentId);
            for (PendingTerm term : pending) {
                writePostings(out, index, term.term());
            }
        }
        directory.sync(POSTINGS_TEMP);

        try (IndexOutput out = directory.createOutput(TERMS_TEMP)) {
            CodecHeader.write(out, TERMS_FORMAT, TERMS_VERSION, segmentId);
            writeTerms(out, pending);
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

    // IndexOutput cannot seek backward, so block bytes are built first.
    // The index is then written with the file offset of each block.
    private static void writeTerms(IndexOutput out, PendingTerm[] pending)
            throws IOException {
        int termCount = pending.length;
        int blockCount = blockCount(termCount);
        byte[][] blocks = new byte[blockCount][];
        for (int block = 0; block < blockCount; block++) {
            int from = block * TERMS_PER_BLOCK;
            int to = Math.min(from + TERMS_PER_BLOCK, termCount);
            blocks[block] = encodeBlock(pending, from, to);
        }

        out.writeInt(termCount);
        out.writeInt(blockCount);

        long offset = termsBlocksStart(pending, blockCount);
        for (int block = 0; block < blockCount; block++) {
            writeIndexEntry(out, pending[block * TERMS_PER_BLOCK].term(), offset);
            offset = Math.addExact(offset, blocks[block].length);
        }
        for (byte[] block : blocks) {
            out.writeBytes(block, 0, block.length);
        }
    }

    static int blockCount(int termCount) {
        if (termCount == 0) {
            return 0;
        }
        return (termCount + TERMS_PER_BLOCK - 1) / TERMS_PER_BLOCK;
    }

    // Header for "terms" is 25 bytes. Then two ints. Then the index.
    private static long termsBlocksStart(PendingTerm[] pending, int blockCount) {
        long offset = 25L + 8L;
        for (int block = 0; block < blockCount; block++) {
            Term term = pending[block * TERMS_PER_BLOCK].term();
            offset = Math.addExact(offset, indexEntryBytes(term));
        }
        return offset;
    }

    private static int indexEntryBytes(Term term) {
        int fieldBytes = term.field().getBytes(StandardCharsets.UTF_8).length;
        return 4 + fieldBytes + 4 + term.bytes().length + 8;
    }

    private static byte[] encodeBlock(PendingTerm[] pending, int from, int to) {
        BytesRef prefix = blockPrefix(pending, from, to);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        writeInt(bytes, to - from);
        writeInt(bytes, prefix.length);
        if (prefix.length > 0) {
            bytes.write(prefix.bytes, prefix.offset, prefix.length);
        }
        for (int i = from; i < to; i++) {
            writeTerm(bytes, pending[i], prefix.length);
        }
        return bytes.toByteArray();
    }

    // Shared leading bytes of every term in the block.
    // A field change clears the prefix, because those bytes belong to another field.
    static BytesRef blockPrefix(PendingTerm[] pending, int from, int to) {
        Term first = pending[from].term();
        BytesRef prefix = first.bytes();
        for (int i = from + 1; i < to; i++) {
            Term term = pending[i].term();
            if (!first.field().equals(term.field())) {
                return new BytesRef();
            }
            int shared = prefix.sharedPrefixLength(term.bytes());
            prefix = new BytesRef(prefix.bytes, prefix.offset, shared);
        }
        return prefix;
    }

    private static void writeIndexEntry(IndexOutput out, Term term, long offset)
            throws IOException {
        writeUtf8(out, term.field());
        BytesRef bytes = term.bytes();
        out.writeInt(bytes.length);
        if (bytes.length > 0) {
            out.writeBytes(bytes.bytes, bytes.offset, bytes.length);
        }
        out.writeLong(offset);
    }

    private static void writeTerm(
            ByteArrayOutputStream out,
            PendingTerm pending,
            int prefixLength
    ) {
        writeUtf8(out, pending.term().field());
        BytesRef bytes = pending.term().bytes();
        int suffixLength = bytes.length - prefixLength;
        writeInt(out, suffixLength);
        if (suffixLength > 0) {
            out.write(bytes.bytes, bytes.offset + prefixLength, suffixLength);
        }
        writeLong(out, pending.offset());
        writeInt(out, pending.docFreq());
        writeLong(out, pending.totalTermFreq());
    }

    private static void writeUtf8(IndexOutput out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        if (bytes.length > 0) {
            out.writeBytes(bytes, 0, bytes.length);
        }
    }

    private static void writeUtf8(ByteArrayOutputStream out, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeInt(out, bytes.length);
        if (bytes.length > 0) {
            out.write(bytes, 0, bytes.length);
        }
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value >>> 24);
        out.write(value >>> 16);
        out.write(value >>> 8);
        out.write(value);
    }

    private static void writeLong(ByteArrayOutputStream out, long value) {
        writeInt(out, (int) (value >>> 32));
        writeInt(out, (int) value);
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

    record PendingTerm(Term term, long offset, int docFreq, long totalTermFreq) {
    }
}
