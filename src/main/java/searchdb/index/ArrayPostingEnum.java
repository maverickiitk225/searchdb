package searchdb.index;


final class ArrayPostingEnum extends PostingsEnum {

    private final int[] docIds;
    private final int[] freqs;
    private final int size;

    private int cursor = -1 ;

    public ArrayPostingEnum(int[] docIds, int[] freqs, int size) {
        this.docIds = docIds;
        this.freqs = freqs;
        this.size = size;
    }

    @Override
    public int nextDoc() {
        if(cursor<size){
            cursor++;
        }
        return docId();
    }

    @Override
    public int docId() {
        if(cursor<0)return -1 ;
        if(cursor>=size) return NO_MORE_DOCS;
        return docIds[cursor];
    }

    @Override
    public int freq() {
        if(cursor<0 || cursor>=size){
            throw new IllegalStateException(
                "Iterator is not positioned on a document"
        );
        }
        return freqs[cursor];

    }

    @Override
    public long cost() {
        return size;
    }
    
}