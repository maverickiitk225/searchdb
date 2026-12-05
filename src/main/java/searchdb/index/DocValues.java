package searchdb.index;

import searchdb.document.DataType;
import searchdb.util.BytesRef;

public abstract class DocValues {

    private int docId = -1;

    public abstract DataType type();

    public final int docId() {
        return docId;
    }

    public abstract boolean advanceExact(int docId);

    public int intValue() {
        throw unsupported("int");
    }

    public float floatValue() {
        throw unsupported("float");
    }

    public double doubleValue() {
        throw unsupported("double");
    }

    public boolean booleanValue() {
        throw unsupported("boolean");
    }

    public String stringValue() {
        throw unsupported("string");
    }

    public BytesRef binaryValue() {
        throw unsupported("binary");
    }

    protected final void moveTo(int docId) {
        this.docId = docId;
    }

    protected final int current() {
        return docId;
    }

    protected final void requirePositioned(boolean present) {
        if (!present) {
            throw new IllegalStateException(
                    "Iterator is not positioned on a value"
            );
        }
    }

    private UnsupportedOperationException unsupported(String read) {
        return new UnsupportedOperationException(
                "Cannot read " + read + " from " + type() + " doc values"
        );
    }
}
