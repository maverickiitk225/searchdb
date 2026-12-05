package searchdb.analysis.core;

import searchdb.analysis.Tokenizer;

public final class KeywordTokenizer extends Tokenizer {

    private boolean emitted = false;

    public KeywordTokenizer(String input) {
        super(input);
    }

    @Override
    public boolean incrementToken() {
        if (emitted) {
            return false;
        }

        attributes.clear();

        attributes.setTerm(input);
        attributes.setOffsets(0, input.length());

        emitted = true;

        return true;
    }
}
