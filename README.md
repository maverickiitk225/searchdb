# searchdb

Java search index. The current code follows Lucene's model at a small scale: documents, analysis, an in-memory inverted index, and term queries. The long-term goal is a distributed search system.

**Now:** one process, memory only. A hit's score is the term frequency.

**Later:** multiple nodes, with sharding and replication.

## Requirements

- JDK 25 (Adoptium). Gradle downloads it through the toolchain if needed.
- `./gradlew` only. No separate Gradle install.

## Build

```sh
./gradlew test
./gradlew jmh
```

## Usage

Text fields are split on whitespace. ASCII `A`–`Z` is lowercased. Keyword fields are stored as one term, unchanged.

Pass the analyzed term in the query. `IndexSearcher` does not analyze it.

`TEXT` and `KEYWORD` are indexed only. `STORED_TEXT` and `STORED_KEYWORD` are indexed and returned by `document()`. Only `STRING` fields can be indexed.

```java
Document document = new Document("doc-1");
document.add(new Field<>("title", "Red Apple", FieldType.STORED_TEXT));
document.add(new Field<>("sku", "SKU-1", FieldType.STORED_KEYWORD));

MemoryIndex index = new MemoryIndex();
index.addDocument(document);

IndexSearcher searcher = new IndexSearcher(index);
TopDocs hits = searcher.search(
        new TermQuery(new Term("title", "apple")),
        10);

for (ScoreDoc hit : hits.scoreDocs()) {
    Document stored = searcher.document(hit.docId());
    String title = stored.get("title", String.class);
    System.out.println(stored.id() + " " + title + " " + hit.score());
}
```

`addDocument` assigns internal ids from 0 in insertion order. The `Document` id is the external id. A duplicate external id throws `IllegalArgumentException`.

```java
searcher.search(new TermQuery(new Term("sku", "SKU-1")), 10);
```

## Packages

| Package | Contents |
|---|---|
| `searchdb.document` | `Document`, `Field`, `FieldType`, `Term` |
| `searchdb.analysis` | Tokenizers, filters, `TextAnalyzer`, `KeywordAnalyzer` |
| `searchdb.index` | `MemoryIndex`, postings, `TopDocs`, `ScoreDoc` |
| `searchdb.search` | `IndexSearcher`, `TermQuery` |
| `searchdb.util` | `BytesRef` |
