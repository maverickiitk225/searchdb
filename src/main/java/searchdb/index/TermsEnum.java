package searchdb.index;

import searchdb.document.Term;

public abstract class TermsEnum {

    public abstract boolean next();

    public abstract Term term();
}
