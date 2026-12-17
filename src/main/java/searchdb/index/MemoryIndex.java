package searchdb.index;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import searchdb.analysis.Analyzer;
import searchdb.analysis.TokenStream;
import searchdb.analysis.analyzers.KeywordAnalyzer;
import searchdb.analysis.analyzers.TextAnalyzer;
import searchdb.document.DataType;
import searchdb.document.Document;
import searchdb.document.Field;
import searchdb.document.Term;
import searchdb.util.BytesRef;

public final class MemoryIndex {

    private static final int INITIAL_FIELD_LENGTH_CAPACITY = 4;

    private final TextAnalyzer textAnalyzer;
    private final KeywordAnalyzer keywordAnalyzer;

    public MemoryIndex(){
        this(new TextAnalyzer(), new KeywordAnalyzer());
    }

    public MemoryIndex(TextAnalyzer textAnalyzer, KeywordAnalyzer keywordAnalyzer){
        this.textAnalyzer = textAnalyzer;
        this.keywordAnalyzer = keywordAnalyzer;
    }

    private final Map<Term, PostingsList> invertedIndex =
            new HashMap<>();

    private final List<Document> documents =
            new ArrayList<>();

    private final Map<String, Integer> documentIds =
            new HashMap<>();

    private final Map<String, int[]> fieldLengths =
            new HashMap<>();

    private final Map<String, DocValueColumn> docValueColumns =
            new HashMap<>();

    public int addDocument(Document document) {
        Objects.requireNonNull(document, "Document");

        if (documentIds.containsKey(document.id())) {
            throw new IllegalArgumentException(
                    "Duplicate document ID: " + document.id()
            );
        }

        if (documents.size() == PostingsEnum.NO_MORE_DOCS) {
            throw new IllegalStateException(
                    "Document ID limit reached"
            );
        }   

        Map<Term, Integer> termFrequencies = new HashMap<>();
        Map<String, Integer> lengths = new HashMap<>();
        Map<String, Field<?>> docValueFields = new HashMap<>();
        collectTerms(document, termFrequencies, lengths);
        collectDocValues(document, docValueFields);

        Document storedDocument = copyStoredFields(document);

        int docId = documents.size();

        for (Map.Entry<Term, Integer> entry
                : termFrequencies.entrySet()) {

            PostingsList postings = invertedIndex.computeIfAbsent(
                    entry.getKey(),
                    key -> new PostingsList()
            );

            postings.add(docId, entry.getValue());
        }

        storeFieldLengths(docId, lengths);
        storeDocValues(docId, docValueFields);

        documents.add(storedDocument);
        documentIds.put(document.id(), docId);

        return docId;
    }

    private void collectTerms(
            Document document,
            Map<Term, Integer> termFrequencies,
            Map<String, Integer> lengths
    ) {
        for (Field<?> field : document) {
            if (field.type().indexed()) {
                indexField(field, termFrequencies, lengths);
            }
        }
    }

    private void indexField(
            Field<?> field,
            Map<Term, Integer> termFrequencies,
            Map<String, Integer> lengths
    ) {
        if (field.type().dataType() != DataType.STRING) {
            throw new UnsupportedOperationException(
                    "Unsupported indexed data type: "
                            + field.type().dataType()
            );
        }

        String value = (String) field.value();

        Analyzer analyzer = field.type().tokenized() ? textAnalyzer : keywordAnalyzer;

        int tokenCount = 0;

        try(TokenStream stream = analyzer.tokenStream(field.name(), value)) {
            while (stream.incrementToken()) {
                BytesRef bytes = stream.attributes().term().get() ;
                Term term = new Term(field.name(), bytes);
                termFrequencies.merge(term, 1, Math::addExact);
                tokenCount++;
            }
        }

        if (field.type().norms()) {
            lengths.merge(field.name(), tokenCount, Math::addExact);
        }
    }

    private void storeFieldLengths(int docId, Map<String, Integer> lengths) {
        for (Map.Entry<String, Integer> entry : lengths.entrySet()) {
            int length = entry.getValue();

            if (length == 0) {
                continue;
            }

            int[] values = fieldLengths.computeIfAbsent(
                    entry.getKey(),
                    key -> new int[INITIAL_FIELD_LENGTH_CAPACITY]
            );

            if (docId >= values.length) {
                int newCapacity = Math.max(docId + 1, values.length * 2);
                values = Arrays.copyOf(values, newCapacity);
                fieldLengths.put(entry.getKey(), values);
            }

            values[docId] = length;
        }
    }

    private void collectDocValues(
            Document document,
            Map<String, Field<?>> collected
    ) {
        for (Field<?> field : document) {
            if (!field.type().docValues()) {
                continue;
            }

            Field<?> previous = collected.put(field.name(), field);
            if (previous != null) {
                throw new IllegalArgumentException(
                        "Duplicate doc values field: " + field.name()
                );
            }

            DocValueColumn existing = docValueColumns.get(field.name());
            if (existing != null
                    && existing.type() != field.type().dataType()) {
                throw new IllegalArgumentException(
                        "Doc values type mismatch for field: "
                                + field.name()
                );
            }
        }
    }

    private void storeDocValues(int docId, Map<String, Field<?>> collected) {
        for (Map.Entry<String, Field<?>> entry : collected.entrySet()) {
            Field<?> field = entry.getValue();
            DocValueColumn column = docValueColumns.computeIfAbsent(
                    entry.getKey(),
                    name -> DocValueColumn.create(field.type().dataType())
            );
            column.add(docId, field.value());
        }
    }

    private Document copyStoredFields(Document document) {
        Document copy = new Document(document.id());

        for (Field<?> field : document) {
            if (field.type().stored()) {
                copy.add(field);
            }
        }

        return copy;
    }

    public String[] fields() {
        HashSet<String> names = new HashSet<>();

        for (Term term : invertedIndex.keySet()) {
            names.add(term.field());
        }

        String[] result = names.toArray(String[]::new);
        Arrays.sort(result);
        return result;
    }

    public TermsEnum terms(String field) {
        Objects.requireNonNull(field, "Field");

        Term[] terms = new Term[invertedIndex.size()];
        int count = 0;

        for (Term term : invertedIndex.keySet()) {
            if (field.equals(term.field())) {
                terms[count] = term;
                count++;
            }
        } 

        if (count < terms.length) {
            terms = Arrays.copyOf(terms, count);
        }

        Arrays.sort(terms);
        return new ArrayTermsEnum(terms);
    }

    public PostingsEnum postings(Term term) {
        Objects.requireNonNull(term, "Term");

        PostingsList postings = invertedIndex.get(term);

        return postings == null ? null : postings.iterator();
    }

    public int docFreq(Term term) {
        Objects.requireNonNull(term, "Term");

        PostingsList postings = invertedIndex.get(term);

        return postings == null ? 0 : postings.docFreq();
    }

    public long totalTermFreq(Term term) {
        Objects.requireNonNull(term, "Term");

        PostingsList postings = invertedIndex.get(term);

        return postings == null ? 0 : postings.totalTermFreq();
    }

    public int fieldLength(String field, int docId) {
        Objects.requireNonNull(field, "Field");
        Objects.checkIndex(docId, documents.size());

        int[] values = fieldLengths.get(field);

        if (values == null || docId >= values.length) {
            return 0;
        }

        return values[docId];
    }

    public DocValues docValues(String field) {
        Objects.requireNonNull(field, "Field");

        DocValueColumn column = docValueColumns.get(field);

        if (column == null) {
            return null;
        }

        return column.reader(this::numDocs);
    }

    public Document document(int docId) {
        return copyStoredFields(documents.get(docId));
    }

    public Document document(String externalId) {
        Objects.requireNonNull(externalId, "Document ID");

        Integer docId = documentIds.get(externalId);

        return docId == null ? null : document(docId);
    }

    public int numDocs() {
        return documents.size();
    }

    public int numTerms() {
        return invertedIndex.size();
    }

    public boolean containsTerm(Term term) {
        return invertedIndex.containsKey(
                Objects.requireNonNull(term, "Term")
        );
    }
}