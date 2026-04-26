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
    final private List<String> phases;
    final private Path argumentFile;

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

        try {
            argumentFile = Files.createTempFile("runj-", ".argumentfile");
        } catch (IOException e) {
            throw new UncheckedIOException("can't create argument file", e);
        }
    }

    public static void main(String... args) {
        try {
            CompileRunPackage task = new CompileRunPackage();
            task.walkProjectDir();
            task.compile();

            if (!task.phases.isEmpty()) {
                task.walkTargetDir();
                task.copyRelativeResourceFilesToTargetDir();
                task.setMainBinaryName();
            }
            if (task.phases.contains("package")) {
                task.package_();
            }
            if (task.phases.contains("run") && task.mainBinaryName != null) {
                task.run(args);
            }
            Files.deleteIfExists(task.argumentFile);
        } catch (Exception e) {
            System.err.println("runj error: " + e.getMessage());
            System.exit(1);
        }
    }

    final private void compile() {
        if (this.sourceFiles.isEmpty()) {
            throw new RuntimeException("java source files not found");
        }

        try {
            try (BufferedWriter writer = Files.newBufferedWriter(this.argumentFile, StandardCharsets.UTF_8)) {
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

            ProcessBuilder processBuilder = new ProcessBuilder("javac", "@" + this.argumentFile);
            processBuilder.inheritIO();
            Process process = processBuilder.start();
            int status = process.waitFor();
            if (status != 0) {
                throw new RuntimeException("javac invocation failed");
            }

        } catch (IOException e) {
            throw new UncheckedIOException("can't write argument file", e);
        } catch (InterruptedException e) {
            //TODO
        }
    }

    final private void run(String... args) {
        if (!Files.isDirectory(this.targetDir)) {
            throw new RuntimeException("targetDir is not a directory");
        }

        if (this.mainBinaryName == null) return;
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(this.argumentFile, StandardCharsets.UTF_8)) {
                writer.write("-cp"); writer.newLine();
                var classPaths = new ArrayList<Path>(this.jarFiles.size() + 1);
                classPaths.add(this.targetDir);
                classPaths.addAll(this.jarFiles);
                writer.write(classPaths.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)));
                writer.newLine();
                writer.write(mainBinaryName); writer.newLine();
                for (var arg : args) {
                    writer.write(arg); writer.newLine();
                }
                writer.newLine();
            }

            ProcessBuilder processBuilder = new ProcessBuilder("java", "@" + this.argumentFile);
            processBuilder.inheritIO();
            Process process = processBuilder.start();
            int status = process.waitFor();
            if (status != 0) {
                throw new RuntimeException("java invocation failed");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't write argument file", e);
        } catch (InterruptedException e) {
            //TODO
        }
    }

    //TODO: use JarOutputStream or jar command to do the task
    final private void package_() {
        if (!Files.isDirectory(this.targetDir)) {
            throw new RuntimeException("targetDir is not a directory");
        }

        try {

            try (var writer = Files.newBufferedWriter(this.argumentFile)) {
                writer.write("-c"); writer.newLine();
                if (this.mainBinaryName != null) {
                    writer.write("-e"); writer.newLine();
                    writer.write(this.mainBinaryName); writer.newLine();
                }
                writer.write("-f"); writer.newLine();
                writer.write(this.projectDir.getFileName().toString() + ".jar"); writer.newLine();
                writer.write("-C"); writer.newLine();
                writer.write(this.targetDir.toString()); writer.newLine();
                writer.write("."); writer.newLine();
            }

            ProcessBuilder processBuilder = new ProcessBuilder("jar", "@" + this.argumentFile);
            processBuilder.inheritIO();
            Process process = processBuilder.start();
            int status = process.waitFor();
            if (status != 0) {
                throw new RuntimeException("jar invocation failed");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't write argumentfile", e);
        }  catch (InterruptedException e) {
            //TODO
        }
    }
}
