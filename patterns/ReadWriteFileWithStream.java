import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Stream UTF-8 lines, normalizing line endings to the host platform. */
public final class ReadWriteFileWithStream {
    public static void copyLines(Path input, Path output) throws IOException {
        Path target = output.toAbsolutePath();
        if (Files.exists(target) && Files.isSameFile(input, target)) {
            throw new IOException("Input and output refer to the same file: " + input);
        }
        if (Files.isDirectory(target)) {
            throw new IOException("Output is a directory: " + output);
        }
        // Iterating Files.lines can fail after the destination has already been opened.
        // Only replace the destination after both streams have closed successfully.
        Path staged = Files.createTempFile(target.getParent(), ".lines-", ".tmp");
        try {
            try (var lines = Files.lines(input, StandardCharsets.UTF_8)) {
                Files.write(staged, (Iterable<String>) lines::iterator, StandardCharsets.UTF_8);
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    public static void main(String[] args) {
        if (args.length != 0 && args.length != 2) {
            System.err.println("Usage: ReadWriteFileWithStream [input output]");
            System.exit(2);
        }
        String input = args.length == 0 ? "file" : args[0];
        String output = args.length == 0 ? "to" : args[1];
        try {
            copyLines(Path.of(input), Path.of(output));
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Cannot copy " + input + " to " + output + ": " + e);
            System.exit(1);
        }
    }
}
