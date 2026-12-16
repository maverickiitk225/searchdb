package searchdb.store;

import java.io.Closeable;
import java.io.IOException;

// A set of named files. Index code calls this instead of opening a file itself.
//
// A name is one file name, not a path. Null, an empty name, and any name
// that contains a separator are rejected.
public interface Directory extends Closeable {

    // Creates a new file. The name must not already exist.
    IndexOutput createOutput(String name) throws IOException;

    // Opens a file for reading. The name must already exist.
    IndexInput openInput(String name) throws IOException;

    // Deletes a file. The name must already exist.
    void deleteFile(String name) throws IOException;

    // Every file name, sorted by String.compareTo.
    // An empty directory returns a zero-length array.
    String[] listAll() throws IOException;

    // Renames source to dest. dest must not already exist.
    // The new name appears all at once.
    void rename(String source, String dest) throws IOException;

    // fsync of one file. The kernel writes that file's bytes to the drive.
    //
    // On macOS, fsync does not wait for the drive's own cache. A power loss
    // can still drop those bytes, and the drive may write them out of order.
    // F_FULLFSYNC (fcntl) waits for that cache. This method is fsync, not
    // F_FULLFSYNC. It also does not record the file's name. syncMetaData does.
    void sync(String name) throws IOException;

    // fsync of the directory itself, so a create, delete, or rename is
    // recorded on the drive. Same macOS limit as sync.
    void syncMetaData() throws IOException;
}
