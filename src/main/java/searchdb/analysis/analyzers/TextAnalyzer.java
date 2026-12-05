package searchdb.analysis.analyzers;

import searchdb.analysis.Analyzer;
import searchdb.analysis.TokenStream;
import searchdb.analysis.Tokenizer;
import searchdb.analysis.core.LowercaseFilter;
import searchdb.analysis.core.WhitespaceTokenizer;

public final class TextAnalyzer extends Analyzer {

    @Override
    public TokenStream tokenStream(
            String fieldName,
            String value
    ) {
        Tokenizer tokenizer =
                new WhitespaceTokenizer(value);

        TokenStream stream =
                new LowercaseFilter(tokenizer);

        return stream;
    }
}
