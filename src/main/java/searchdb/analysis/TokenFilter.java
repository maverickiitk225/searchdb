package searchdb.analysis;

import java.util.Objects;

public abstract class TokenFilter extends TokenStream {

    protected final TokenStream input;

    protected TokenFilter(TokenStream input) {
        super(Objects.requireNonNull(input).attributes());

        this.input = input;
    }

    @Override
    public void close() {
        input.close();
    }
}