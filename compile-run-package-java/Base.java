import java.util.ArrayList;
import java.util.Optional;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.FileVisitResult;
import java.nio.file.attribute.BasicFileAttributes;

public class Base {
    final Path projectDir;
    final Path resourcesDir;
    final Path targetDir;

    final ArrayList<Path> sourceFiles = new ArrayList<>();
    final ArrayList<Path> jarFiles = new ArrayList<>();
    final ArrayList<Path> relativeResourceFiles = new ArrayList<>();

    Base() {
        projectDir = Path.of(
            Optional.ofNullable(System.getProperty("projectDir"))
                .filter(s -> !s.isEmpty())
                .orElseThrow(() ->
                    new RuntimeException(
                        "property projectDir is null or empty string"
                    )
                )
        ).toAbsolutePath().normalize();
        if (!Files.isDirectory(projectDir)) {
            throw new RuntimeException("property projectDir is not a directory");
        }

        resourcesDir = projectDir.resolve("resources");

        targetDir = Path.of(
            Optional.ofNullable(System.getProperty("targetDir"))
                .filter(s -> !s.isEmpty())
                .orElseThrow(() ->
                    new RuntimeException(
                        "property targetDir is null or empty string"
                    )
                )
        ).toAbsolutePath().normalize();
        if (targetDir.equals(projectDir)) {
            throw new RuntimeException("targetDir cannot be the same with projectDir");
        }
    }

    final void walkProjectDir() {
        try {
            Files.walkFileTree(projectDir, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (
                        dir.equals(targetDir) ||
                        dir.equals(projectDir.resolve("target")) || //maven
                        dir.equals(projectDir.resolve("build")) //gradle
                    ) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;

                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (file.toString().endsWith(".java")) {
                        sourceFiles.add(file);
                    } else if (file.toString().endsWith(".jar")) {
                        jarFiles.add(file);
                    } else if (file.startsWith(resourcesDir)) {
                        relativeResourceFiles.add(resourcesDir.relativize(file));
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new RuntimeException("method walkProjectDir error");
        }
    }
}
