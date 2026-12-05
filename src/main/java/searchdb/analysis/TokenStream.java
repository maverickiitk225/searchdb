package searchdb.analysis;

import java.util.Objects;

public abstract class TokenStream implements AutoCloseable {

    protected final TokenAttributes attributes;

    protected TokenStream(TokenAttributes attributes) {
        this.attributes = Objects.requireNonNull(attributes);
    }

    public final TokenAttributes attributes() {
        return attributes;
    }

    public abstract boolean incrementToken();

    @Override
    public void close() {
        // No resources to release by default.
    }
}
