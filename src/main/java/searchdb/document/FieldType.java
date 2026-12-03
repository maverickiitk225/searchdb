package searchdb.document;

public record FieldType(
    DataType dataType,
    boolean indexed,
    boolean tokenized,
    boolean positions,
    boolean norms,
    boolean stored,
    boolean docValues
) {

public static final FieldType TEXT =
        new FieldType(DataType.STRING, true, true, true, true, false, false);

public static final FieldType INT = 
        new FieldType(DataType.INTEGER, true, false, false, false, false, false);

public static final FieldType DOUBLE =
        new FieldType(DataType.DOUBLE,
                    true, false, false, false, false, false);

public static final FieldType FLOAT =
        new FieldType(DataType.FLOAT,
                    true, false, false, false, false, false);

public static final FieldType BOOLEAN =
        new FieldType(DataType.BOOLEAN,
                    true, false, false, false, false, false);

public static final FieldType BINARY = 
        new FieldType(DataType.BINARY, 
            true, false, false, false, false, false
        );

public static final FieldType KEYWORD =
        new FieldType(DataType.STRING, true, false, false, false, false, false);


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
            dataType,
            indexed,
            tokenized,
            positions,
            norms,
            true,
            docValues
    );
}
}