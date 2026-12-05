package searchdb.analysis;

import java.util.Objects;

public abstract class Tokenizer extends TokenStream {

    protected final String input;

    protected Tokenizer(String input) {
        super(new TokenAttributes());

        this.input = Objects.requireNonNull(input);
    }
}
