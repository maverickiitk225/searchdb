# searchdb

searchdb is a Java library that indexes documents and searches them.

You add documents. Each document has an id and named fields, such as a title or a product code. You then search one field for one word. The matches come back best first, with a score.

Documents are indexed in memory. A finished memory index can be written to a folder as one segment, then opened again after the process restarts.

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

`IndexSearcher` searches a `MemoryIndex`. A disk segment can be opened and queried for terms and postings. Ranked search over a disk segment is later work.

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

A memory index can be written to a folder and opened again:

```java
try (FSDirectory directory = new FSDirectory(folder)) {
    new SegmentWriter(directory, 1L).write(index);
}

try (FSDirectory directory = new FSDirectory(folder);
        SegmentReader reader = new SegmentReader(directory)) {
    PostingsEnum postings = reader.postings(new Term("title", "apple"));
}
```

## On disk

A segment is two files in a folder: `terms` and `postings`.

`postings` holds, for each term, the documents that contain it. Each posting is a document number and a frequency, stored as two 32-bit integers. Document numbers in one list are sorted.

`terms` is the term dictionary. Terms are sorted by field name, then by term bytes. Each record stores:

- the field name
- the term bytes
- the offset of that term's postings in the postings file
- the document frequency: how many documents contain the term
- the total term frequency: how many times the term appears across all documents

Every file starts with a header: a magic number, the format name, a version, and a segment id. Every file ends with a CRC32C checksum. The current format version is 1.

When a segment is opened, `SegmentReader` loads the entire term dictionary into JVM heap:

```java
private final Term[] terms;
private final long[] offsets;
private final int[] docFreqs;
private final long[] totalTermFreqs;
```

A lookup then binary-searches that array. Postings stay in the file and are read when needed.

This lookup is fast. Heap use grows with the number of unique terms. Opening a segment reads the whole dictionary. Each term becomes a Java object. The serialized bytes may already sit in the operating system's page cache, while the decoded Java objects occupy heap as well.

The next change keeps a small navigation table in memory. The full dictionary stays in the terms file. A lookup reads one dictionary block when it needs it.

## Block term dictionary

The sorted terms are split into blocks that can be read on their own. For illustration, four terms per block:

| Block | Terms | Illustrative file offset |
|---|---|---:|
| 0 | apple, application, apply, apricot | 0 |
| 1 | banana, band, bandana, bank | 100 |
| 2 | car, card, care, carpet | 200 |

Memory holds the first term and file offset of each block. This table is a **sparse index**. The full dictionary stays in the terms file.

| First term | Block offset |
|---|---:|
| apple | 0 |
| banana | 100 |
| car | 200 |

```text
JVM heap: sparse block index
    apple  -> 0
    banana -> 100
    car    -> 200
                |
                v
Terms file: complete dictionary
    Block 0: [apple, application, apply, apricot]
    Block 1: [banana, band, bandana, bank]
    Block 2: [car, card, care, carpet]
```

The offsets above are illustrative. Real offsets depend on the serialized byte lengths and the file header.

### Prefix compression

Adjacent sorted terms often share leading bytes. A block that holds `application`, `applications`, `applied`, and `apply` shares the prefix `appl`. The writer stores that prefix once, then stores each remaining suffix.

| Term | Shared prefix | Suffix |
|---|---|---|
| application | appl | ication |
| applications | appl | ications |
| applied | appl | ied |
| apply | appl | y |

The original term bytes occupy 35 bytes. The compressed term bytes occupy 23 bytes, about 34% less, before length prefixes and metadata.

On read, the term is rebuilt by joining the prefix and the suffix: `appl` + `ication` = `application`.

Edge cases:

- If the terms share no prefix, the prefix length is zero and each suffix is the full term.
- If a block holds one term, that whole term can be the prefix and the suffix can be empty.
- If a term equals the shared prefix, its suffix is empty.
- Common prefixes are computed over `BytesRef` bytes, using `offset` and `length`. Term bytes need not be valid UTF-8.

A block can be restricted to one field. The sparse index then compares the complete `Term` key, field and term bytes, with the same order the writer uses.

### Terms file, version 2

The current version-1 layout is a flat list:

```text
[Codec header]
[Term count]

Repeated for every term:
    [Field length][Field bytes]
    [Term length][Term bytes]
    [Postings offset: long]
    [Document frequency: int]
    [Total term frequency: long]
```

An illustrative version-2 layout is:

```text
[Codec header: version 2]
[Total term count]
[Block count]

[Block index]
    [First term][Block offset]
    [First term][Block offset]
    ...

[Block 0]
    [Field]
    [Number of terms]
    [Prefix length][Prefix bytes]
    Repeated for each term:
        [Suffix length][Suffix bytes]
        [Postings offset]
        [Document frequency]
        [Total term frequency]

[Block 1]
    ...
```

This example puts the index before the blocks and uses one field per block. Another layout writes the blocks first, then writes the index and its location in a footer. That layout is easier for a streaming writer, because block offsets are known when each block is finished.

Each term keeps its own postings metadata. Prefix compression changes how term bytes are stored.

There are two kinds of offset:

| Offset | Destination |
|---|---|
| Block offset | A dictionary block in the terms file |
| Postings offset | One term's postings list in the postings file |

The postings format stays at version 1 while only the terms file changes.

### Lookup

Suppose the requested term is `bandana`.

1. Binary-search the sparse index for the greatest first term that is less than or equal to `bandana`. That is the floor entry. Here the selected block starts with `banana`.
2. Seek to that block's file offset and decode the block.
3. Search inside the decoded block. On a match, return the postings offset, the document frequency, and the total term frequency.

```java
int result = Arrays.binarySearch(blockFirstTerms, target);
int blockIndex = result >= 0 ? result : -result - 2;
```

When `binarySearch` misses, Java returns `-(insertionPoint) - 1`. Subtracting one from the insertion point gives the preceding block.

A point lookup needs at most one candidate dictionary block. Walking every term in a field is different: it moves through successive blocks.

For a small block, a sequential scan can be simpler than building a `Term[]` and binary-searching it. The scan can stop when the current term is greater than the target. A later optimization can compare the prefix and suffix with the target bytes and skip rebuilding every term.

If `IndexInput` has a mutable cursor, concurrent lookups need independent cursors, positional reads, or synchronization. Two seeks on one cursor would interfere.

### Memory and lookup cost

Let `N` be the number of unique terms, `B` the maximum terms per block, and `M` the number of blocks. For full blocks, `M = ceil(N / B)`. A field boundary can add a partial block.

For 10 million terms and 32 terms per block:

```text
Flat dictionary entries:  10,000,000
Sparse index entries:        312,500
Reduction:                    96.875%
```

That is about 32 times fewer resident dictionary entries. Exact heap savings depend on object layout, term lengths, metadata, and temporary decode buffers.

| Property | Flat dictionary | Block dictionary |
|---|---|---|
| Resident entries | N | M, about N/B |
| Segment opening | Read the whole dictionary | Read the sparse index, if full-file validation is deferred |
| Lookup | O(log N) | O(log M) + one block read + O(B) scan |
| Prefix compression | No | Yes |
| Term-file reads on lookup | None | At most one logical block read |

Both resident counts still grow with `N`. The block dictionary lowers the constant factor.

Larger blocks shrink the sparse index and can compress better. They also decode more data per lookup. Smaller blocks do the reverse.

### Mapped files and the page cache

This layout fits a memory-mapped `IndexInput`.

```text
+--------------------------------------+
| JVM heap                             |
| Sparse index: first terms + offsets  |
+-------------------+------------------+
                    |
                    | seek to block
                    v
+--------------------------------------+
| Mapped virtual address space         |
| Resident file pages in OS page cache |
+-------------------+------------------+
                    |
                    | page fault if needed
                    v
+--------------------------------------+
| SSD                                  |
| Complete compressed terms file       |
+--------------------------------------+
```

The heap holds the sparse index and temporary decode state. The complete dictionary can be mapped into the process address space without loading every page into physical RAM. Frequently used blocks can stay in the page cache. The operating system can evict colder pages.

A logical block read is a file access. It becomes a disk read only when the needed pages are absent from the page cache. One block can span more than one OS page.

The same block dictionary works with ordinary buffered file reads. Memory mapping is a separate I/O choice.

### Format version and tests

The version-1 reader expects this record order:

```java
String field = readUtf8(in);
BytesRef bytes = readBytes(in);
long offset = in.readLong();
int docFreq = in.readInt();
long totalTermFreq = in.readLong();
```

A block index and prefix-compressed records change that sequence. The terms format version must increase, for example to 2. The postings format stays at version 1 until its bytes change. An old reader should reject the new terms format.

`testTermsFileRecordsPointAtThosePairs` pins the version-1 layout. The replacement test should decode the block index and the block records, rebuild the terms, and check that each postings offset points at the correct document-id and frequency pairs.

Round-trip tests should still match `MemoryIndex` for term order, document frequencies, total term frequencies, and postings contents. Physical postings offsets are checked against the postings file.

Acceptance criteria:

- Exact lookup returns the correct postings offset, document frequency, and total term frequency.
- The reader keeps the sparse block index. It does not keep the complete term dictionary.
- A point lookup reads at most one candidate dictionary block.
- An empty index behaves correctly.
- A single-term index behaves correctly.
- The last term in a block is found.
- The first term in the next block is found.
- Terms with no shared prefix round-trip.
- Missing terms before, between, and after block boundaries return no match.
- Multiple fields and arbitrary term bytes round-trip.

An instrumented `IndexInput` can count how many logical blocks a lookup reads. Corruption checks stay in place: valid offsets, block lengths, term order, and postings bounds. If validation waits until a block is read, that change should be documented. Checking every block at open time would read the whole dictionary at startup.

### Why the FST waits

A finite state transducer (FST) is a compact automaton. It can share paths across terms and attach an output to each accepted path.

A prefix-sharing trie for `car`, `card`, `care`, and `cart` looks like this:

```text
root -- c -- a -- r* -- d*   (card)
                  |-- e*   (care)
                  `-- t*   (cart)
```

An asterisk marks a complete term. This picture is a trie. An FST also stores outputs on paths and can share equivalent states beyond a common prefix.

In a term dictionary, an FST can map a term to a dictionary block. A sparse block index already reduces heap residency. An FST can later replace that navigation table. The postings design can stay the same.

### SegmentReader after the change

The complete term arrays:

```java
private final Term[] terms;
private final long[] offsets;
private final int[] docFreqs;
private final long[] totalTermFreqs;
```

become a sparse block index:

```java
private final IndexInput termsInput;
private final IndexInput postingsInput;

private final Term[] blockFirstTerms;
private final long[] blockOffsets;
private final int numTerms;
```

Today `termsInput` can close after the dictionary is loaded. With blocks, `termsInput` stays open, because lookups and enumeration read dictionary blocks later.

## Next after blocks: compress the postings file

Version 1 stores each posting as a fixed-width document id and frequency.

| Document ID | Frequency |
|---:|---:|
| 100 | 2 |
| 103 | 1 |
| 104 | 3 |
| 110 | 1 |
| 112 | 4 |

Document ids are sorted, so the file can store the first id and then the gaps:

```text
Absolute IDs: 100, 103, 104, 110, 112
Base ID:      100
Deltas:            3,   1,   6,   2
```

To rebuild the ids, start from the base and add the deltas. Deltas are usually smaller than the absolute ids, so they fit variable-length integers or bit packing.

For deltas `[3, 1, 6, 2]`, the largest value is 6. Each delta fits in three bits:

```text
3 -> 011
1 -> 001
6 -> 110
2 -> 010

Packed bits: 011001110010
```

Four 32-bit integers use 128 bits. These deltas use 12 bits, two bytes after padding, plus the block header and the base id. Frequencies are encoded separately. Delta encoding applies to document ids because those ids are ordered. Frequencies are not necessarily ordered.

A long postings list also needs skip data. A caller may run `postings.advance(985)`. Without skip information, the iterator may decode every earlier posting. Block-level maxima and offsets let it jump:

| Block | Document IDs | Maximum doc ID | Illustrative offset |
|---|---|---:|---:|
| 0 | 100, 103, 104, 110 | 110 | 0 |
| 1 | 400, 430, 490, 520 | 520 | 40 |
| 2 | 900, 950, 985, 1000 | 1000 | 80 |

For `advance(985)`:

1. Skip blocks whose maximum document id is less than 985.
2. Select the first remaining block whose maximum is at least 985.
3. Seek to that block's file offset.
4. Decode the block and return the first document id greater than or equal to 985.

Each block must be decodable on its own. Store an absolute base document id, or store the previous block's last id in the skip metadata.

A sorted array of block maxima and offsets is enough at first. A hierarchical skip structure can come later. The iterator stays forward-only and returns the end-of-list value when no matching document remains.

This skip helps Boolean AND queries. One iterator often advances to the current document id of another iterator.

When the postings bytes change, bump the postings format version. `pairEnd(offset, docFreq)` assumes fixed-width pairs. Compressed postings need a different bounds check.

## Search path after these changes

```text
Search query: body:bandana
            |
            v
+--------------------------------------+
| Level 1: Sparse block index          |
| JVM heap                             |
| Find candidate dictionary block      |
+-------------------+------------------+
                    |
                    v
+--------------------------------------+
| Level 2: Compressed term dictionary  |
| Terms file / OS page cache           |
| Find term and its postings metadata  |
+-------------------+------------------+
                    |
                    v
+--------------------------------------+
| Level 3: Compressed postings blocks  |
| Postings file / OS page cache        |
| Retrieve matching document IDs       |
+--------------------------------------+
```

The idea is the same as a sparse index over an SSTable in an LSM-tree database. Keep a small navigation structure in memory. Keep the bulk of the data in sorted files. Read the blocks a query needs.

That lets the engine serve an index larger than the JVM heap, without turning every term and posting into a Java object.

## What is not built yet

- A block term dictionary with a sparse index and prefix compression
- Compressed postings, including delta encoding, bit packing, and skip lists
- Ranked search through `IndexSearcher` over a disk segment
- Stored fields written to disk
- A commit file that lists live segments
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
