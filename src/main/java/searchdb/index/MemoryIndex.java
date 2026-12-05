package searchdb.index;

import java.util.ArrayList;
import java.util.HashMap;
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

        Map<Term, Integer> termFrequencies =
                collectTerms(document);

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

        documents.add(storedDocument);
        documentIds.put(document.id(), docId);

        return docId;
    }

    private Map<Term, Integer> collectTerms(Document document) {
        Map<Term, Integer> termFrequencies = new HashMap<>();

        for (Field<?> field : document) {
            if (field.type().indexed()) {
                indexField(field, termFrequencies);
            }
        }

        return termFrequencies;
    }

    private void indexField(
            Field<?> field,
            Map<Term, Integer> termFrequencies
    ) {
        if (field.type().dataType() != DataType.STRING) {
            throw new UnsupportedOperationException(
                    "Unsupported indexed data type: "
                            + field.type().dataType()
            );
        }

        String value = (String) field.value();

        Analyzer analyzer = field.type().tokenized() ? textAnalyzer : keywordAnalyzer;

        try(TokenStream stream = analyzer.tokenStream(field.name(), value)) {
            while (stream.incrementToken()) {
                BytesRef bytes = stream.attributes().term().get() ;
                Term term = new Term(field.name(), bytes);
                termFrequencies.merge(term, 1, Math::addExact);
            }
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