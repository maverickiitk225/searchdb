package searchdb.document;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import searchdb.util.BytesRef;

public class Term implements Comparable<Term>{

    private final String field ;
    private final BytesRef bytes;

    public Term(String field, BytesRef bytes){
        this.field = Objects.requireNonNull(field) ;
        this.bytes = Objects.requireNonNull(bytes).deepCopy() ;
    }

    public Term(String field, String text){
        this(field, encode(text));
    }

    private static BytesRef encode(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return new BytesRef(bytes, 0, bytes.length);
    }

    public String field() {
        return field;
    }

    public BytesRef bytes() {
        return bytes.deepCopy();
    }

    public String text() {
        return bytes.utf8ToString();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }

        if (!(obj instanceof Term other)) {
            return false;
        }

        return field.equals(other.field)
                && bytes.equals(other.bytes);
    }

    @Override
    public int hashCode() {
        return 31 * field.hashCode() + bytes.hashCode();
    }

    @Override
    public int compareTo(Term other) {
        int cmp = field.compareTo(other.field);

        if (cmp != 0) {
            return cmp;
        }

        return bytes.compareTo(other.bytes);
    }

    @Override
    public String toString() {
        return field + ":" + bytes.toString();
    }
    
    
    
}
