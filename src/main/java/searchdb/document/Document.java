package searchdb.document;


import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;

public final class Document implements Iterable<Field<?>> {
    private final String id;
    private final List<Field<?>> fields = new ArrayList<>();

    public void add(Field<?> field) {
        fields.add(Objects.requireNonNull(field, "Field"));
    }

    public Document(String id) {
        this.id = Objects.requireNonNull(id, "Document id cannot be null");
        if(id.isBlank()){   
            throw new IllegalArgumentException("Document id cannot be empty");
        }

    }

    public String id() {
        return id;
    }

    public Field<?> getField(String name) {
        Objects.requireNonNull(name, "Field name");
        for (Field<?> field : fields) {
            if (field.name().equals(name)) {
                return field;
            }
        }
        return null;
    }

    public List<Field<?>> getFields(String name) {
        Objects.requireNonNull(name, "Field name");

        List<Field<?>> result = new ArrayList<>();

        for(Field<?> field: fields){
            if(field.name().equals(name)){
                result.add(field);
            }
        }
        return List.copyOf(result);
    }

    public List<Field<?>> getFields() {
        return List.copyOf(fields) ;
    }

    public Object get(String name) {
        Field<?> field = getField(name);
        return field == null ? null : field.value();
    }

    public <T> T get(String name, Class<T> valueType) {
        Objects.requireNonNull(name, "Field name");
        Object value = get(name);

        return value == null ? null : valueType.cast(value);
    }

    public void removeField(String name) {
        Objects.requireNonNull(name, "Field name");
        fields.removeIf(field -> field.name().equals(name));
    }

    public void clear() {
        fields.clear();
    }

    public boolean isEmpty() {
        return fields.isEmpty();
    }

    public int size() {
        return fields.size();
    }

    @Override
    public Iterator<Field<?>> iterator() {
        return Collections.unmodifiableList(fields).iterator();
    }
}
