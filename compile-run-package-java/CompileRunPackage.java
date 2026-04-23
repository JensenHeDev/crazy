import java.nio.file.Files;
import java.io.File;
import java.io.BufferedWriter;
import java.nio.file.Path;
import java.util.stream.Collectors;
import java.io.IOException;

public class CompileRunPackage extends Base {
    static {
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            System.err.println("error: " + throwable.getMessage());
            System.exit(1);
        });
    }
    // public static void compile() {
        // walkProjectDir();
        /*
        if (!sourceFiles.isEmpty()) {
            try {
                Path argumentFile = Files.createTempFile(null, ".javac-argumentFile");
                System.out.println("info: javac argument is: " + argumentFile);
                try (BufferedWriter writer = Files.newBufferedWriter(argumentFile)) {
                    writer.write("-d");
                    writer.newLine();
                    writer.write(targetDir.toString());
                    writer.newLine();
                    if (!jarFiles.isEmpty()) {
                        writer.write("-cp");
                        writer.newLine();
                        writer.write(jarFiles.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)));
                        writer.newLine();
                    }
                    writer.write(sourceFiles.stream().map(Path::toString).collect(Collectors.joining(System.lineSeparator())));
                    writer.newLine();
                    ProcessBuilder processBuilder = new ProcessBuilder("javac", "@" + argumentFile);
                    Process process = processBuilder.start();
                }
            } catch (IOException e) {
                System.err.println("error: compile error");
            }
        }
        */
    // }
    public static void main(String... args) {
        CompileRunPackage clazz = new CompileRunPackage();

    }
}
