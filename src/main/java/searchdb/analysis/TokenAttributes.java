package searchdb.analysis;

import java.nio.charset.StandardCharsets;

import searchdb.util.BytesRefBuilder;

public final class TokenAttributes {

    private final BytesRefBuilder term = new BytesRefBuilder();

    private int positionIncrement = 1;

    private int startOffset;
    private int endOffset;

    public BytesRefBuilder term() {
        return term;
    }

    public int positionIncrement() {
        return positionIncrement;
    }

    public void setPositionIncrement(int increment) {
        this.positionIncrement = increment;
    }

    public int startOffset() {
        return startOffset;
    }

    public int endOffset() {
        return endOffset;
    }

    public void setOffsets(int start, int end) {
        this.startOffset = start;
        this.endOffset = end;
    }

    public void setTerm(String text) {
        term.clear();

        byte[] bytes = text.getBytes(
                StandardCharsets.UTF_8
        );

        term.append(bytes, 0, bytes.length);
    }

    public void clear() {
        term.clear();
        positionIncrement = 1;
        startOffset = 0;
        endOffset = 0;
    }
}