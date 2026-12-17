package searchdb.store;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;

// A Directory on a real folder.
// Writes go through a FileChannel. Reads use a mapped MemorySegment.
public class FSDirectory implements Directory {

    private final Path dir;
    private boolean closed;

    public FSDirectory(Path dir) throws IOException {
        Objects.requireNonNull(dir, "dir");
        this.dir = dir.toAbsolutePath().normalize();
        Files.createDirectories(this.dir);
        if (!Files.isDirectory(this.dir)) {
            throw new IOException("not a directory: " + this.dir);
        }
    }

    @Override
    public IndexOutput createOutput(String name) throws IOException {
        ensureOpen();
        Path path = resolve(name);
        FileChannel channel = FileChannel.open(
                path,
                StandardOpenOption.WRITE,
                StandardOpenOption.CREATE_NEW
        );
        return new FSIndexOutput(channel);
    }

    @Override
    public IndexInput openInput(String name) throws IOException {
        ensureOpen();
        Path path = resolve(name);
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
            long size = channel.size();
            if (size < IndexOutput.CRC_LENGTH) {
                throw new IOException("file is missing a checksum");
            }
            Arena arena = Arena.ofShared();
            boolean opened = false;
            try {
                MemorySegment segment = channel.map(
                        FileChannel.MapMode.READ_ONLY,
                        0,
                        size,
                        arena
                );
                FSIndexInput input = new FSIndexInput(segment, arena);
                opened = true;
                return input;
            } finally {
                if (!opened) {
                    arena.close();
                }
            }
        }
    }

    @Override
    public void deleteFile(String name) throws IOException {
        ensureOpen();
        Files.delete(resolve(name));
    }

    @Override
    public String[] listAll() throws IOException {
        ensureOpen();
        ArrayList<String> names = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path path : stream) {
                if (Files.isRegularFile(path)) {
                    names.add(path.getFileName().toString());
                }
            }
        }
        String[] result = names.toArray(String[]::new);
        Arrays.sort(result);
        return result;
    }

    @Override
    public void rename(String source, String dest) throws IOException {
        ensureOpen();
        Path from = resolve(source);
        Path to = resolve(dest);
        if (Files.exists(to)) {
            throw new FileAlreadyExistsException(to.toString());
        }
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            throw new IOException("rename is not atomic", ex);
        }
    }

    @Override
    public void sync(String name) throws IOException {
        ensureOpen();
        try (FileChannel channel = FileChannel.open(resolve(name), StandardOpenOption.READ)) {
            channel.force(true);
        }
    }

    @Override
    public void syncMetaData() throws IOException {
        ensureOpen();
        try (FileChannel channel = FileChannel.open(dir, StandardOpenOption.READ)) {
            channel.force(true);
        }
    }

    @Override
    public void close() {
        closed = true;
    }

    private Path resolve(String name) {
        Objects.requireNonNull(name, "name");
        if (name.isEmpty()) {
            throw new IllegalArgumentException("file name cannot be empty");
        }
        if (name.equals(".")
                || name.equals("..")
                || name.indexOf('/') >= 0
                || name.indexOf('\\') >= 0
                || name.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("file name cannot be a path");
        }
        return dir.resolve(name);
    }

    private void ensureOpen() throws IOException {
        if (closed) {
            throw new IOException("Directory is closed");
        }
    }

    private static final class FSIndexOutput extends IndexOutput {

        private final FileChannel channel;

        private FSIndexOutput(FileChannel channel) {
            this.channel = channel;
        }

        @Override
        protected void writeRaw(byte[] bytes, int offset, int length) throws IOException {
            ByteBuffer buffer = ByteBuffer.wrap(bytes, offset, length);
            while (buffer.hasRemaining()) {
                int wrote = channel.write(buffer);
                if (wrote == 0) {
                    throw new IOException("write failed");
                }
            }
        }

        @Override
        protected void closeStore() throws IOException {
            channel.close();
        }
    }

    private static final class FSIndexInput extends IndexInput {

        private final MemorySegment segment;
        private final Arena arena;

        private FSIndexInput(MemorySegment segment, Arena arena) throws IOException {
            this.segment = segment;
            this.arena = arena;
            finishOpen(segment.byteSize());
        }

        @Override
        protected void readAt(long position, byte[] bytes, int offset, int length) {
            MemorySegment.copy(
                    segment,
                    ValueLayout.JAVA_BYTE,
                    position,
                    bytes,
                    offset,
                    length
            );
        }

        @Override
        protected void closeStore() {
            arena.close();
        }
    }
}
