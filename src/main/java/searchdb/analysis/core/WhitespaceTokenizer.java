package searchdb.analysis.core;

import searchdb.analysis.Tokenizer;

public final class WhitespaceTokenizer extends Tokenizer {

    private int cursor = 0;

    public WhitespaceTokenizer(String input) {
        super(input);
    }

    @Override
    public boolean incrementToken() {
        attributes.clear();

        int length = input.length();

        // Skip leading whitespace.
        while (cursor < length
                && Character.isWhitespace(input.charAt(cursor))) {
            cursor++;
        }

        if (cursor == length) {
            return false;
        }

        int start = cursor;

        // Find the end of the token.
        while (cursor < length
                && !Character.isWhitespace(input.charAt(cursor))) {
            cursor++;
        }

        int end = cursor;

        attributes.setTerm(input.substring(start, end));
        attributes.setOffsets(start, end);

        return true;
    }
}
