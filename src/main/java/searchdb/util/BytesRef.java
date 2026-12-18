package searchdb.util;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

public final class BytesRef implements Comparable<BytesRef> {
    public byte[] bytes;
    public int offset;
    public int length;

    public static final byte[] EMPTY_BYTES = new byte[0];

    public BytesRef() {
        this(EMPTY_BYTES);
    }

    public BytesRef(byte[] bytes) {
        this(bytes, 0 ,bytes.length);
    }

    public BytesRef(byte[] bytes, int offset, int length) {
        Objects.requireNonNull(bytes);
        Objects.checkFromIndexSize(offset, length, bytes.length);
        this.bytes = bytes;
        this.offset = offset;
        this.length = length;
    }

    public byte byteAt(int index) {
        Objects.checkIndex(index, length);
        return bytes[offset + index];
    }

    // Count of equal leading bytes. Uses offset and length, not the whole array.
    public int sharedPrefixLength(BytesRef other) {
        Objects.requireNonNull(other, "other");
        int limit = Math.min(length, other.length);
        int shared = 0;
        while (shared < limit
                && bytes[offset + shared] == other.bytes[other.offset + shared]) {
            shared++;
        }
        return shared;
    }

    @Override
    public boolean equals(Object obj){
        if (this == obj) return true;

        if(!(obj instanceof BytesRef other)) return false;

        return Arrays.equals(bytes, offset, offset + length, 
        other.bytes, other.offset, other.offset + other.length) ;
    }

    @Override
    public int hashCode() {
        int hash = 1 ;
        for (int i = offset; i < offset + length; i++) {
            hash = 31 * hash + bytes[i];
        }
        return hash;
    }

    @Override
    public int compareTo(BytesRef other) {
        return Arrays.compareUnsigned(bytes, offset, offset + length, other.bytes, other.offset, other.offset + other.length);
    }

    public BytesRef deepCopy() {
        return new BytesRef(toByteArray());
    }

    public byte[] toByteArray() {
        return Arrays.copyOfRange(bytes, offset, offset + length);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("[");

        for (int i = offset; i < offset + length; i++) {
            if (i > offset) {
                sb.append(' ');
            }

            sb.append(Integer.toHexString(bytes[i] & 0xFF));
        }

        return sb.append(']').toString();
    }

    public String utf8ToString() {
        return new String(
            bytes, offset, length, StandardCharsets.UTF_8
        );
    }

}