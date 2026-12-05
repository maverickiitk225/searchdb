package searchdb.document;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

public class DataTypeTest {

    @Test
    void testValuesInDeclarationOrder() {
        assertArrayEquals(
                new DataType[] {
                        DataType.STRING,
                        DataType.INTEGER,
                        DataType.FLOAT,
                        DataType.DOUBLE,
                        DataType.BOOLEAN,
                        DataType.BINARY
                },
                DataType.values()
        );
    }

    @Test
    void testValueOfReturnsTheNamedConstant() {
        assertSame(DataType.STRING, DataType.valueOf("STRING"));
        assertSame(DataType.BINARY, DataType.valueOf("BINARY"));
    }

    @Test
    void testValueOfRejectsAnUnknownName() {
        assertThrows(IllegalArgumentException.class, () -> DataType.valueOf("DATE"));
    }
}
