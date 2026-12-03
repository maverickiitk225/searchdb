package searchdb.search;

import java.util.Objects;

import searchdb.document.Term;

public final class TermQuery extends Query {

    private final Term term;

    public TermQuery(Term term) {
        this.term = Objects.requireNonNull(
                term, "Term cannot be null"
        );
    }

    public Term term() {
        return term;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }

        if (!(obj instanceof TermQuery other)) {
            return false;
        }

        return term.equals(other.term);
    }

    @Override
    public int hashCode() {
        return term.hashCode();
    }

    @Override
    public String toString() {
        return "TermQuery(" + term + ")";
    }
}