package searchdb.analysis.analyzers;

import searchdb.analysis.Analyzer;
import searchdb.analysis.TokenStream;
import searchdb.analysis.core.KeywordTokenizer;

public final class KeywordAnalyzer extends Analyzer {

    @Override
    public TokenStream tokenStream(
            String fieldName,
            String value
    ) {
        return new KeywordTokenizer(value);
    }
}
