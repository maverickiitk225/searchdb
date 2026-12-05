package searchdb.index;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.IntSupplier;

import searchdb.document.DataType;
import searchdb.util.BytesRef;

abstract class DocValueColumn {

    private static final int INITIAL_CAPACITY = 4;

    static DocValueColumn create(DataType type) {
        return switch (type) {
            case INTEGER -> new IntColumn();
            case FLOAT -> new FloatColumn();
            case DOUBLE -> new DoubleColumn();
            case BOOLEAN -> new BooleanColumn();
            case STRING -> new StringColumn();
            case BINARY -> new BinaryColumn();
        };
    }

    abstract DataType type();

    abstract void add(int docId, Object value);

    abstract DocValues reader(IntSupplier numDocs);

    private static int grownLength(int currentLength, int minCapacity) {
        return Math.max(minCapacity, currentLength * 2);
    }

    private static final class IntColumn extends DocValueColumn {

        private boolean[] present = new boolean[INITIAL_CAPACITY];
        private int[] values = new int[INITIAL_CAPACITY];

        @Override
        DataType type() {
            return DataType.INTEGER;
        }

        @Override
        void add(int docId, Object value) {
            grow(docId + 1);
            present[docId] = true;
            values[docId] = (Integer) value;
        }

        @Override
        DocValues reader(IntSupplier numDocs) {
            return new IntReader(this, numDocs);
        }

        private void grow(int minCapacity) {
            if (minCapacity <= present.length) {
                return;
            }

            int newCapacity = grownLength(present.length, minCapacity);
            present = Arrays.copyOf(present, newCapacity);
            values = Arrays.copyOf(values, newCapacity);
        }
    }

    private static final class IntReader extends DocValues {

        private final IntColumn column;
        private final IntSupplier numDocs;

        private IntReader(IntColumn column, IntSupplier numDocs) {
            this.column = column;
            this.numDocs = numDocs;
        }

        @Override
        public DataType type() {
            return DataType.INTEGER;
        }

        @Override
        public boolean advanceExact(int docId) {
            Objects.checkIndex(docId, numDocs.getAsInt());
            moveTo(docId);
            return positioned();
        }

        @Override
        public int intValue() {
            requirePositioned(positioned());
            return column.values[current()];
        }

        private boolean positioned() {
            int docId = current();
            return docId >= 0
                    && docId < column.present.length
                    && column.present[docId];
        }
    }

    private static final class FloatColumn extends DocValueColumn {

        private boolean[] present = new boolean[INITIAL_CAPACITY];
        private float[] values = new float[INITIAL_CAPACITY];

        @Override
        DataType type() {
            return DataType.FLOAT;
        }

        @Override
        void add(int docId, Object value) {
            grow(docId + 1);
            present[docId] = true;
            values[docId] = (Float) value;
        }

        @Override
        DocValues reader(IntSupplier numDocs) {
            return new FloatReader(this, numDocs);
        }

        private void grow(int minCapacity) {
            if (minCapacity <= present.length) {
                return;
            }

            int newCapacity = grownLength(present.length, minCapacity);
            present = Arrays.copyOf(present, newCapacity);
            values = Arrays.copyOf(values, newCapacity);
        }
    }

    private static final class FloatReader extends DocValues {

        private final FloatColumn column;
        private final IntSupplier numDocs;

        private FloatReader(FloatColumn column, IntSupplier numDocs) {
            this.column = column;
            this.numDocs = numDocs;
        }

        @Override
        public DataType type() {
            return DataType.FLOAT;
        }

        @Override
        public boolean advanceExact(int docId) {
            Objects.checkIndex(docId, numDocs.getAsInt());
            moveTo(docId);
            return positioned();
        }

        @Override
        public float floatValue() {
            requirePositioned(positioned());
            return column.values[current()];
        }

        private boolean positioned() {
            int docId = current();
            return docId >= 0
                    && docId < column.present.length
                    && column.present[docId];
        }
    }

    private static final class DoubleColumn extends DocValueColumn {

        private boolean[] present = new boolean[INITIAL_CAPACITY];
        private double[] values = new double[INITIAL_CAPACITY];

        @Override
        DataType type() {
            return DataType.DOUBLE;
        }

        @Override
        void add(int docId, Object value) {
            grow(docId + 1);
            present[docId] = true;
            values[docId] = (Double) value;
        }

        @Override
        DocValues reader(IntSupplier numDocs) {
            return new DoubleReader(this, numDocs);
        }

        private void grow(int minCapacity) {
            if (minCapacity <= present.length) {
                return;
            }

            int newCapacity = grownLength(present.length, minCapacity);
            present = Arrays.copyOf(present, newCapacity);
            values = Arrays.copyOf(values, newCapacity);
        }
    }

    private static final class DoubleReader extends DocValues {

        private final DoubleColumn column;
        private final IntSupplier numDocs;

        private DoubleReader(DoubleColumn column, IntSupplier numDocs) {
            this.column = column;
            this.numDocs = numDocs;
        }

        @Override
        public DataType type() {
            return DataType.DOUBLE;
        }

        @Override
        public boolean advanceExact(int docId) {
            Objects.checkIndex(docId, numDocs.getAsInt());
            moveTo(docId);
            return positioned();
        }

        @Override
        public double doubleValue() {
            requirePositioned(positioned());
            return column.values[current()];
        }

        private boolean positioned() {
            int docId = current();
            return docId >= 0
                    && docId < column.present.length
                    && column.present[docId];
        }
    }

    private static final class BooleanColumn extends DocValueColumn {

        private boolean[] present = new boolean[INITIAL_CAPACITY];
        private boolean[] values = new boolean[INITIAL_CAPACITY];

        @Override
        DataType type() {
            return DataType.BOOLEAN;
        }

        @Override
        void add(int docId, Object value) {
            grow(docId + 1);
            present[docId] = true;
            values[docId] = (Boolean) value;
        }

        @Override
        DocValues reader(IntSupplier numDocs) {
            return new BooleanReader(this, numDocs);
        }

        private void grow(int minCapacity) {
            if (minCapacity <= present.length) {
                return;
            }

            int newCapacity = grownLength(present.length, minCapacity);
            present = Arrays.copyOf(present, newCapacity);
            values = Arrays.copyOf(values, newCapacity);
        }
    }

    private static final class BooleanReader extends DocValues {

        private final BooleanColumn column;
        private final IntSupplier numDocs;

        private BooleanReader(BooleanColumn column, IntSupplier numDocs) {
            this.column = column;
            this.numDocs = numDocs;
        }

        @Override
        public DataType type() {
            return DataType.BOOLEAN;
        }

        @Override
        public boolean advanceExact(int docId) {
            Objects.checkIndex(docId, numDocs.getAsInt());
            moveTo(docId);
            return positioned();
        }

        @Override
        public boolean booleanValue() {
            requirePositioned(positioned());
            return column.values[current()];
        }

        private boolean positioned() {
            int docId = current();
            return docId >= 0
                    && docId < column.present.length
                    && column.present[docId];
        }
    }

    private static final class StringColumn extends DocValueColumn {

        private boolean[] present = new boolean[INITIAL_CAPACITY];
        private String[] values = new String[INITIAL_CAPACITY];

        @Override
        DataType type() {
            return DataType.STRING;
        }

        @Override
        void add(int docId, Object value) {
            grow(docId + 1);
            present[docId] = true;
            values[docId] = (String) value;
        }

        @Override
        DocValues reader(IntSupplier numDocs) {
            return new StringReader(this, numDocs);
        }

        private void grow(int minCapacity) {
            if (minCapacity <= present.length) {
                return;
            }

            int newCapacity = grownLength(present.length, minCapacity);
            present = Arrays.copyOf(present, newCapacity);
            values = Arrays.copyOf(values, newCapacity);
        }
    }

    private static final class StringReader extends DocValues {

        private final StringColumn column;
        private final IntSupplier numDocs;

        private StringReader(StringColumn column, IntSupplier numDocs) {
            this.column = column;
            this.numDocs = numDocs;
        }

        @Override
        public DataType type() {
            return DataType.STRING;
        }

        @Override
        public boolean advanceExact(int docId) {
            Objects.checkIndex(docId, numDocs.getAsInt());
            moveTo(docId);
            return positioned();
        }

        @Override
        public String stringValue() {
            requirePositioned(positioned());
            return column.values[current()];
        }

        private boolean positioned() {
            int docId = current();
            return docId >= 0
                    && docId < column.present.length
                    && column.present[docId];
        }
    }

    private static final class BinaryColumn extends DocValueColumn {

        private boolean[] present = new boolean[INITIAL_CAPACITY];
        private BytesRef[] values = new BytesRef[INITIAL_CAPACITY];

        @Override
        DataType type() {
            return DataType.BINARY;
        }

        @Override
        void add(int docId, Object value) {
            grow(docId + 1);
            present[docId] = true;
            values[docId] = ((BytesRef) value).deepCopy();
        }

        @Override
        DocValues reader(IntSupplier numDocs) {
            return new BinaryReader(this, numDocs);
        }

        private void grow(int minCapacity) {
            if (minCapacity <= present.length) {
                return;
            }

            int newCapacity = grownLength(present.length, minCapacity);
            present = Arrays.copyOf(present, newCapacity);
            values = Arrays.copyOf(values, newCapacity);
        }
    }

    private static final class BinaryReader extends DocValues {

        private final BinaryColumn column;
        private final IntSupplier numDocs;

        private BinaryReader(BinaryColumn column, IntSupplier numDocs) {
            this.column = column;
            this.numDocs = numDocs;
        }

        @Override
        public DataType type() {
            return DataType.BINARY;
        }

        @Override
        public boolean advanceExact(int docId) {
            Objects.checkIndex(docId, numDocs.getAsInt());
            moveTo(docId);
            return positioned();
        }

        @Override
        public BytesRef binaryValue() {
            requirePositioned(positioned());
            return column.values[current()].deepCopy();
        }

        private boolean positioned() {
            int docId = current();
            return docId >= 0
                    && docId < column.present.length
                    && column.present[docId];
        }
    }
}
