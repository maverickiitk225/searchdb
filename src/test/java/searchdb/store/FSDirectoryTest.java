package searchdb.store;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class FSDirectoryTest {

    @TempDir
    Path folder;

    @Test
    void testWriteIntReopensFromANewDirectory() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            out.writeInt(0x01020304);
            out.close();
            directory.sync("terms");
            directory.syncMetaData();
        }

        try (FSDirectory directory = new FSDirectory(folder);
                IndexInput in = directory.openInput("terms")) {
            assertEquals(4, in.length());
            assertEquals(0x01020304, in.readInt());
        }
    }

    @Test
    void testEmptyFileHasLengthZero() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("empty");
            out.close();
            directory.sync("empty");

            try (IndexInput in = directory.openInput("empty")) {
                assertEquals(0, in.length());
            }
        }
    }

    @Test
    void testSeekReadsTheLastByte() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("bytes");
            out.writeBytes(new byte[] {1, 2, 3}, 0, 3);
            out.close();

            try (IndexInput in = directory.openInput("bytes")) {
                in.seek(2);
                byte[] got = new byte[1];
                in.readBytes(got, 0, 1);
                assertEquals(3, got[0]);
            }
        }
    }

    @Test
    void testListAllIsEmpty() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            assertArrayEquals(new String[0], directory.listAll());
        }
    }

    @Test
    void testListAllSortsNames() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            directory.createOutput("b").close();
            directory.createOutput("a").close();

            assertArrayEquals(new String[] {"a", "b"}, directory.listAll());
        }
    }

    @Test
    void testDeleteRemovesTheName() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            directory.createOutput("terms").close();
            directory.deleteFile("terms");

            assertArrayEquals(new String[0], directory.listAll());
        }
    }

    @Test
    void testDeleteMissingFileThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            assertThrows(NoSuchFileException.class, () -> directory.deleteFile("missing"));
        }
    }

    @Test
    void testRenameReplacesTheName() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms.tmp");
            out.writeInt(7);
            out.close();
            directory.sync("terms.tmp");
            directory.rename("terms.tmp", "terms");
            directory.syncMetaData();

            assertArrayEquals(new String[] {"terms"}, directory.listAll());
            try (IndexInput in = directory.openInput("terms")) {
                assertEquals(7, in.readInt());
            }
        }
    }

    @Test
    void testRenameWhenDestExistsThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            directory.createOutput("terms").close();
            directory.createOutput("terms.tmp").close();

            assertThrows(
                    FileAlreadyExistsException.class,
                    () -> directory.rename("terms.tmp", "terms")
            );
        }
    }

    @Test
    void testCreateWhenNameExistsThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            directory.createOutput("terms").close();

            assertThrows(FileAlreadyExistsException.class, () -> directory.createOutput("terms"));
        }
    }

    @Test
    void testOpenMissingFileThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            assertThrows(NoSuchFileException.class, () -> directory.openInput("missing"));
        }
    }

    @Test
    void testChecksumMismatchThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IndexOutput out = directory.createOutput("terms");
            out.writeInt(1);
            out.close();
        }
        Path file = folder.resolve("terms");
        byte[] bytes = Files.readAllBytes(file);
        bytes[0] = (byte) (bytes[0] + 1);
        Files.write(file, bytes);

        try (FSDirectory directory = new FSDirectory(folder)) {
            IOException ex = assertThrows(IOException.class, () -> directory.openInput("terms"));
            assertEquals("checksum mismatch", ex.getMessage());
        }
    }

    @Test
    void testNullNameThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            NullPointerException ex = assertThrows(
                    NullPointerException.class,
                    () -> directory.createOutput(null)
            );
            assertEquals("name", ex.getMessage());
        }
    }

    @Test
    void testEmptyNameThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IllegalArgumentException ex = assertThrows(
                    IllegalArgumentException.class,
                    () -> directory.createOutput("")
            );
            assertEquals("file name cannot be empty", ex.getMessage());
        }
    }

    @Test
    void testNameWithSeparatorThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            IllegalArgumentException ex = assertThrows(
                    IllegalArgumentException.class,
                    () -> directory.createOutput("a/b")
            );
            assertEquals("file name cannot be a path", ex.getMessage());
        }
    }

    @Test
    void testSyncMissingFileThrows() throws IOException {
        try (FSDirectory directory = new FSDirectory(folder)) {
            assertThrows(NoSuchFileException.class, () -> directory.sync("missing"));
        }
    }

    @Test
    void testUseAfterCloseThrows() throws IOException {
        FSDirectory directory = new FSDirectory(folder);
        directory.close();

        IOException ex = assertThrows(IOException.class, directory::listAll);
        assertEquals("Directory is closed", ex.getMessage());
    }
}
