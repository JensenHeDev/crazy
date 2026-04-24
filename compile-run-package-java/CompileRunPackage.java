import java.io.File;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;

public class CompileRunPackage extends Base {
    private final List<String> phases;

    public CompileRunPackage() {
        String phasesString = Optional.ofNullable(System.getProperty("phases"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .orElse("");
        this.phases = Arrays.stream(phasesString.split(","))
            .map(String::trim)
            .filter(List.of("run", "package")::contains)
            .distinct()
            .collect(Collectors.toList());

    }

    final private void compile() {
        if (this.sourceFiles.isEmpty()) {
            throw new RuntimeException("java source files not found");
        }

        try {
            Path argumentFile = Files.createTempFile(null, "javac-argumentfile");
            try (BufferedWriter writer = Files.newBufferedWriter(argumentFile, StandardCharsets.UTF_8)) {
                writer.write("-encoding UTF-8"); writer.newLine();
                writer.write("-d"); writer.newLine();
                writer.write(targetDir.toString()); writer.newLine();

                if (!jarFiles.isEmpty()) {
                    writer.write("-cp"); writer.newLine();
                    writer.write(jarFiles.stream()
                            .map(Path::toString)
                            .collect(Collectors.joining(File.pathSeparator)));
                    writer.newLine();
                }

                for (var src : sourceFiles) {
                    writer.write(src.toString()); writer.newLine();
                }
            }

            ProcessBuilder pb = new ProcessBuilder("javac", "@" + argumentFile);
            Process process = pb.start();
            int status = process.waitFor();
            if (status != 0) {
                try (var errorReader = new BufferedReader(process.errorReader(StandardCharsets.UTF_8))) {
                    throw new RuntimeException("javac invocation " + String.join(System.lineSeparator(), errorReader.readAllLines()));
                }
            }

        } catch (IOException e) {
            throw new RuntimeException("can't create/write javac argument file", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("javac compilation was interrupted", e);
        }
    }


    public static void main(String... args) {
        try {
            CompileRunPackage task = new CompileRunPackage();
            task.walkProjectDir();
            task.compile();

            if (task.phases.contains("run")) {
                // task.run();
            }
            if (task.phases.contains("package")) {
                // task.package_();
            }
        } catch (Exception e) {
            System.err.println("error: " + e.getMessage());
            System.exit(1);
        }
    }
}
