# searchdb

searchdb is a Java library that searches a set of documents you keep in memory.

You add documents. Each document has an id and named fields, such as a title or a product code. You then search one field for one word. The matches come back best first, with a score.

The index lives in the process that created it. Nothing is written to disk. When the process stops, the index is gone.

The later goal is a distributed search system. Sharding means each machine holds part of the documents. Replication means more than one machine holds the same part, so one machine can fail and the documents are still searchable.

## Documents

A document is one record you can find later. You choose its id, for example `doc-1`. The same id cannot be added twice.

A document holds fields. A field has a name, a value, and a type. The type answers two questions:

- Can this field be searched?
- Is this field returned when you load a document after a search?

A field can be searchable, stored, or both. A title you search and also want to print is both. A long body you search but do not need to print back is searchable only. A note you want to read back but never search is stored only.

Two string fields are supported.

**Text.** The value is split on whitespace into words. ASCII letters `A`–`Z` are stored as `a`–`z`. The title `Red Apple` is stored as the words `red` and `apple`. A search for `apple` in that field finds the document. Punctuation stays on the word, because the split is only on whitespace. `apple,` and `apple` are different words.

**Keyword.** The value is stored as one exact string. Case is left as written. A product code `SKU-1` matches a search for `SKU-1`. It does not match `sku-1`.

Number, boolean, and binary field types exist, but adding a document that indexes them is not supported yet. Use string fields.

## Search

A search names one field, one term, and how many hits to return.

The term is the value as it was stored. For a text field that is the lowercased word, such as `apple`. For a keyword field that is the exact string, such as `SKU-1`.

The score is how many times that term appears in that field of that document. A document where `apple` appears three times ranks above a document where it appears once. If two scores are equal, the document that was added earlier ranks first.

The result also reports how many documents matched. That count can be larger than the number of hits you asked for. You asked for the best 10, and 40 documents contained the word: you get 10 hits, and the total is 40.

Each hit has a score and an internal number. That number is assigned when the document is added, starting at 0. It is not the id you chose. Use the number to load the document. The loaded document has your id, and only the fields you marked as stored.

## Example

This adds one document and searches the title for `apple`.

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

`STORED_TEXT` indexes `title` as words and keeps the original `Red Apple` so it can be printed. `STORED_KEYWORD` indexes `sku` as the exact string `SKU-1` and keeps that string too. The search asks for at most 10 documents. This document matches once, so the score is 1, and `stored.id()` is `doc-1`.

The same index can be searched by the product code:

```java
searcher.search(new TermQuery(new Term("sku", "SKU-1")), 10);
```

## What is not built yet

- Saving the index, or opening an index from disk
- More than one process
- Sharding and replication
- A search for more than one term, including AND, OR, phrases, and ranges
- Indexing numbers, booleans, or binary values
- A score that uses anything beyond how often the term appears

## Requirements

- JDK 25, from Adoptium. If that JDK is not installed, Gradle downloads it.
- The Gradle wrapper in this repository, `./gradlew`. A separate Gradle install is not used.

## Build

Run the tests:

```sh
./gradlew test
```

Run the benchmarks:

```sh
./gradlew jmh
```
