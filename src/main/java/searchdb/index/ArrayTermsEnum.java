package searchdb.index;

import searchdb.document.Term;

final class ArrayTermsEnum extends TermsEnum {

    private final Term[] terms;

    private int cursor = -1;

    public ArrayTermsEnum(Term[] terms) {
        this.terms = terms;
    }

    @Override
    public boolean next() {
        if (cursor < terms.length) {
            cursor++;
        }

        return cursor < terms.length;
    }

    @Override
    public Term term() {
        if (cursor < 0 || cursor >= terms.length) {
            throw new IllegalStateException(
                    "Iterator is not positioned on a term"
            );
        }

        return terms[cursor];
    }
}
