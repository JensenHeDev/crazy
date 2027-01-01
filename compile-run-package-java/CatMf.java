import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.jar.JarFile;
import java.util.zip.ZipException;

/** Print the original manifest bytes, including continuation lines. */
public final class CatMf {
    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: catmf <file.jar>");
            System.exit(1);
        }
        try (var jar = new JarFile(Path.of(args[0]).toFile(), false)) {
            var entry = jar.getJarEntry(JarFile.MANIFEST_NAME);
            if (entry == null || entry.isDirectory()) {
                throw new IOException("missing " + JarFile.MANIFEST_NAME);
            }
            try (var in = jar.getInputStream(entry)) {
                in.transferTo(System.out);
                System.out.flush();
                if (System.out.checkError()) {
                    throw new IOException("cannot write manifest to stdout");
                }
            }
            return;
        } catch (NoSuchFileException e) {
            System.err.println("catmf: file not found: " + args[0]);
        } catch (ZipException e) {
            System.err.println("catmf: invalid JAR: " + args[0] + ": " + e.getMessage());
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("catmf: " + args[0] + ": " + e.getMessage());
        }
        System.exit(2);
    }
}
