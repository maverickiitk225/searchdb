package searchdb;

import java.util.Objects;

public final class Field {

    private final String name;
    private final String value;
    private final FieldType type;

    public Field(String name, String value, FieldType type) {
        this.name = Objects.requireNonNull(name, "Field name");
        this.value = Objects.requireNonNull(value, "Field value");
        this.type = Objects.requireNonNull(type, "Field type");

        if (name.isEmpty()) {
            throw new IllegalArgumentException(
                    "Field name cannot be empty"
            );
        }
    }

    public String name() {
        return name;
    }

    public String value() {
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
        Field field = (Field) other;
        return name.equals(field.name) && value.equals(field.value) && type.equals(field.type);
    }
}
