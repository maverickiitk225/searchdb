package searchdb;

public record FieldType(
    boolean indexed,
    boolean tokenized,
    boolean positions,
    boolean norms,
    boolean stored,
    boolean docValues
) {

public static final FieldType TEXT =
        new FieldType(true, true, true, true, false, false);

public static final FieldType KEYWORD =
        new FieldType(true, false, false, false, false, false);

public static final FieldType STORED =
        new FieldType(false, false, false, false, true, false);

public static final FieldType DOC_VALUES =
        new FieldType(false, false, false, false, false, true);

public static final FieldType STORED_TEXT = TEXT.withStored();

public static final FieldType STORED_KEYWORD = KEYWORD.withStored();

public FieldType {
    if (tokenized && !indexed) {
        throw new IllegalArgumentException(
                "A tokenized field must be indexed"
        );
    }

    if (positions && !indexed) {
        throw new IllegalArgumentException(
                "A field with positions must be indexed"
        );
    }

    if (norms && !indexed) {
        throw new IllegalArgumentException(
                "A field with norms must be indexed"
        );
    }
}

public FieldType withStored() {
    return new FieldType(
            indexed,
            tokenized,
            positions,
            norms,
            true,
            docValues
    );
}
}