import java.io.File;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.FileVisitResult;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Arrays;
import java.util.Optional;
import java.util.ArrayList;
import java.util.jar.Manifest;
import java.util.jar.Attributes;
import java.util.stream.Collectors;

public class CompileRunPackage extends Base {
    private final List<String> phases;
    private final Path argumentFile;
    private final Path manifestFile;
    private final Path moduleDescriptor = this.targetDir.resolve("module-info.class");

    public CompileRunPackage() {
        String phasesString = Optional.ofNullable(System.getProperty("phases"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .orElse("");
        this.phases = Arrays.stream(phasesString.split(","))
            .map(String::trim)
            .filter(List.of("run", "package")::contains)
            .distinct()
            .toList();

        try {
            this.argumentFile = Files.createTempFile("runj-", ".argumentfile");
        } catch (IOException e) {
            throw new UncheckedIOException("can't create argument file", e);
        }

        try {
            this.manifestFile = Files.createTempFile("runj-", ".manifestfile");
        } catch (IOException e) {
            throw new UncheckedIOException("can't create manifest file", e);
        }
    }

    public static void main(String... args) {
        try {
            var task = new CompileRunPackage();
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
            if (task.phases.contains("run")) {
                if (task.mainBinaryName != null) {
                    task.run(args);
                } else {
                    throw new RuntimeException("can't resolve entrypoint method");
                }
            }
            Files.deleteIfExists(task.argumentFile);
            Files.deleteIfExists(task.manifestFile);
            /*
            var processBuilder = new ProcessBuilder("rm", "-rf", task.targetDir.toString());
            processBuilder.start();
            */
            //delete the targetDir
            Files.walkFileTree(task.targetDir, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (RuntimeException | IOException e) {
            System.err.println("runj error: " + e.getMessage());
            System.exit(1);
        }
    }

    final private void compile() {
        if (this.sourceFiles.isEmpty()) {
            throw new RuntimeException("java source files not found");
        }
        try {
            try (var writer = Files.newBufferedWriter(this.argumentFile)) {
                writer.write("-Xlint"); writer.newLine();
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

            var processBuilder = new ProcessBuilder("javac", "@" + this.argumentFile);
            processBuilder.inheritIO();
            Process process = processBuilder.start();
            int status = process.waitFor();
            if (status != 0) {
                throw new RuntimeException("javac invocation failed");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't write argument file", e);
        } catch (InterruptedException e) {
            throw new RuntimeException("InterruptedException occur", e);
        }
    }

    final private void run(String... args) {
        if (!Files.isDirectory(this.targetDir)) {
            throw new RuntimeException("targetDir is not a directory");
        }

        if (this.mainBinaryName == null) return;
        try {
            try (var writer = Files.newBufferedWriter(this.argumentFile)) {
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

            var processBuilder = new ProcessBuilder("java", "@" + this.argumentFile);
            processBuilder.inheritIO();
            Process process = processBuilder.start();
            int status = process.waitFor();
            if (status != 0) {
                throw new RuntimeException("java invocation failed");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't write argument file", e);
        } catch (InterruptedException e) {
            throw new RuntimeException("InterruptedException occur", e);
        }
    }

    final private void package_() {
        if (!Files.isDirectory(this.targetDir)) {
            throw new RuntimeException("targetDir is not a directory");
        }

        try {
            try (var writer = Files.newBufferedWriter(this.argumentFile)) {
                writer.write("-c"); writer.newLine();
                writer.write("-f"); writer.newLine();
                writer.write(this.getJarName(this.projectDir)); writer.newLine();

                var manifest = new Manifest();
                var mainAttrs = manifest.getMainAttributes();
                mainAttrs.put(Attributes.Name.MANIFEST_VERSION, "1.0");
                if (this.mainBinaryName != null) {
                    if (Files.notExists(this.moduleDescriptor)) {
                        mainAttrs.put(Attributes.Name.MAIN_CLASS, this.mainBinaryName);
                    }
                }
                if (!this.jarFiles.isEmpty()) {
                    if (this.mainBinaryName != null) {
                        mainAttrs.put(Attributes.Name.CLASS_PATH, this.jarFiles.stream()
                            // .map(jarPath -> this.projectDir.relativize(jarPath))
                            .map(Path::toString)
                            .collect(Collectors.joining(" "))
                        );
                    }
                }
                mainAttrs.putValue("Created-By", "runj");
                try (var manifestOutputStream = Files.newOutputStream(this.manifestFile)) {
                    manifest.write(manifestOutputStream);
                } catch (IOException e) {
                    throw new UncheckedIOException("can't write manifest file", e);
                }

                if (this.mainBinaryName != null) {
                    if (Files.exists(this.moduleDescriptor)) { // also write Main-Class to the manifest file
                        writer.write("--main-class"); writer.newLine();
                        writer.write(this.mainBinaryName); writer.newLine();
                    }
                }

                writer.write("-m"); writer.newLine();
                writer.write(this.manifestFile.toString()); writer.newLine();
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
            throw new RuntimeException("InterruptedException occur", e);
        }
    }
}
