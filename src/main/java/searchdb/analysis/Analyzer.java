package searchdb.analysis;

public abstract class Analyzer {

    public abstract TokenStream tokenStream(String fieldName, String value);
}
