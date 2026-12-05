package searchdb.util;

import java.util.Arrays;
import java.util.Objects;

public class BytesRefBuilder {
    private final BytesRef ref = new BytesRef();

    public void grow(int capacity) {
        if (ref.bytes.length < capacity) {
            ref.bytes = Arrays.copyOf(ref.bytes, capacity);
        }
    }

    public void append(byte b) {
        grow(ref.length + 1);
        ref.bytes[ref.length++] = b;
    }

    public void clear() {
        ref.length = 0;
    }

    public BytesRef get() {
        return ref;
    }

    public void append(byte[] bytes, int offset, int length) {
        Objects.requireNonNull(bytes);
        Objects.checkFromIndexSize(offset, length, bytes.length);
    
        grow(ref.length + length);
    
        System.arraycopy(
            bytes,       // Source array
            offset,      // Source starting position
            ref.bytes,   // Destination array
            ref.length,  // Destination starting position
            length       // Number of bytes to copy
        );
    
        ref.length += length;
    }
}
