import java.nio.file.FileSystems;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;
import java.io.IOException;
import java.nio.file.NoSuchFileException;

public class JavaDevUtils {
    private static final String[] commands = {"catManifestFile"};

    public static void main(String... args) throws IOException {
        try {
            if (!Arrays.asList(commands).contains(args[0])) {
                System.err.println("error: unknown command: " + args[0]);
            }
            switch (args[0]) {
                case "catManifestFile" :
                    catManifestFile(args[1]);
                    break;
            }
        } catch (ArrayIndexOutOfBoundsException e) {
            System.err.println("error: args[0] is catManifestFile. args[1] is your jar file path");
        } catch (NoSuchFileException e) {
            System.err.println("error: " + "args[1] doesn't contains MANIFEST.MF");
        }
    }


    private static void catManifestFile(String jarPath) throws IOException {
        Path jar = Path.of(jarPath);
        FileSystem fs = FileSystems.newFileSystem(jar);
        Path manifestFile = fs.getPath("/META-INF/MANIFEST.MF");
        Stream<String> lines = Files.lines(manifestFile);
        lines.forEach(System.out::println);
        lines.close();
        fs.close();
    }
}
