package searchdb.analysis.core;

import searchdb.analysis.TokenFilter;
import searchdb.analysis.TokenStream;
import searchdb.util.BytesRef;

public final class LowercaseFilter extends TokenFilter {

    public LowercaseFilter(TokenStream input) {
        super(input);
    }

    @Override
    public boolean incrementToken() {
        if (!input.incrementToken()) {
            return false;
        }

        BytesRef ref = attributes.term().get();

        int end = ref.offset + ref.length;

        for (int i = ref.offset; i < end; i++) {
            byte b = ref.bytes[i];

            if (b >= 'A' && b <= 'Z') {
                ref.bytes[i] = (byte) (b + ('a' - 'A'));
            }
        }

        return true;
    }
}
