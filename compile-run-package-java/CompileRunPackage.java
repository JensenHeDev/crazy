import java.io.File;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ArrayList;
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
                writer.write(this.targetDir.toString()); writer.newLine();

                if (!this.jarFiles.isEmpty()) {
                    writer.write("-cp"); writer.newLine();
                    writer.write(this.jarFiles.stream()
                            .map(Path::toString)
                            .collect(Collectors.joining(File.pathSeparator)));
                    writer.newLine();
                }

                for (var src : this.sourceFiles) {
                    writer.write(src.toString()); writer.newLine();
                }
            }

            ProcessBuilder processBuilder = new ProcessBuilder("javac", "@" + argumentFile);
            processBuilder.inheritIO();
            Process process = processBuilder.start();
            int status = process.waitFor();
            if (status != 0) {
                throw new RuntimeException("javac invocation failed");
            }

        } catch (IOException e) {
            throw new UncheckedIOException("can't create/write javac argument file", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("javac compilation was interrupted", e);
        }
    }

    final private void run() {
        String mainBinaryName = this.getMainBinaryName();
        if (mainBinaryName == null) return;
        try {
            Path argumentFile = Files.createTempFile(null, "java-argumentfile");
            try (BufferedWriter writer = Files.newBufferedWriter(argumentFile, StandardCharsets.UTF_8)) {
                writer.write("-cp");
                writer.newLine();
                var classPaths = new ArrayList<Path>(this.jarFiles.size() + 1);
                classPaths.add(this.targetDir);
                classPaths.addAll(this.jarFiles);
                writer.write(classPaths.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)));
                writer.newLine();
                writer.write(mainBinaryName);
                writer.newLine();
            }

            ProcessBuilder processBuilder = new ProcessBuilder("java", "@" + argumentFile);
            processBuilder.inheritIO();
            Process process = processBuilder.start();
            int status = process.waitFor();
            if (status != 0) {
                throw new RuntimeException("java invocation failed");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't create/write java argument file", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("java execution was interrupted", e); // 🛠 修复原注释笔误
        }
    }

    public static void main(String... args) {
        try {
            CompileRunPackage task = new CompileRunPackage();
            task.walkProjectDir();
            task.compile();

            if (task.phases.contains("run")) {
                task.walkTargetDir();
                task.run();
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
