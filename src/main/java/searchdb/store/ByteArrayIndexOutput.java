package searchdb.store;

import java.io.IOException;
import java.util.Arrays;

// IndexOutput that keeps the file in a byte array.
public class ByteArrayIndexOutput extends IndexOutput {

    private static final int INITIAL_CAPACITY = 16;

    private byte[] buf = new byte[INITIAL_CAPACITY];
    private int size;

    @Override
    protected void writeRaw(byte[] bytes, int offset, int length) throws IOException {
        int end;
        try {
            end = Math.addExact(size, length);
        } catch (ArithmeticException ex) {
            throw new IOException("file is too large");
        }

        if (end > buf.length) {
            int cap = buf.length;
            while (cap < end) {
                if (cap > Integer.MAX_VALUE / 2) {
                    cap = end;
                    break;
                }
                cap *= 2;
            }
            buf = Arrays.copyOf(buf, cap);
        }

        System.arraycopy(bytes, offset, buf, size, length);
        size = end;
    }

    public byte[] toByteArray() throws IOException {
        if (!isClosed()) {
            throw new IOException("IndexOutput is not closed");
        }
        return Arrays.copyOf(buf, size);
    }
}
