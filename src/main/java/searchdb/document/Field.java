package searchdb.document;

import java.util.Objects;

import searchdb.util.BytesRef;

public final class Field<T> {

    private final String name;
    private final T value;
    private final FieldType type;

    public Field(String name, T value, FieldType type) {
        this.name = Objects.requireNonNull(name, "Field name");
        this.value = Objects.requireNonNull(value, "Field value");
        this.type = Objects.requireNonNull(type, "Field type");

        if (name.isEmpty()) {
            throw new IllegalArgumentException(
                    "Field name cannot be empty"
            );
        }
        validateValue(value, type.dataType()) ;
    }


    private static void validateValue(Object value, DataType dataType) {
        boolean valid = switch (dataType) {
        case STRING  -> value instanceof String;
        case INTEGER     -> value instanceof Integer;
        case FLOAT   -> value instanceof Float;
        case DOUBLE  -> value instanceof Double;
        case BOOLEAN -> value instanceof Boolean;
        case BINARY  -> value instanceof BytesRef;
    };

        if (!valid) {
            throw new IllegalArgumentException(
                    "Value does not match data type: " + dataType
            );
        }
    }

    public String name() {
        return name;
    }

    public T value() {
        return value;
    }

    public FieldType type() {
        return type;
    }

    @Override
    public String toString() {
        return name + ":" + value;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, value, type);
    }

    @Override
    public boolean equals(Object other){
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        Field<?> field = (Field<?>) other;
        return name.equals(field.name) && value.equals(field.value) && type.equals(field.type);
    }
}
