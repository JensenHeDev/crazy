import java.util.List;
import java.util.ArrayList;
import java.util.Optional;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.FileVisitResult;
import java.nio.file.attribute.BasicFileAttributes;

abstract class Base {
    final Path projectDir;
    final Path resourcesDir;
    final Path targetDir;

    final List<Path> sourceFiles = new ArrayList<>();
    final List<Path> jarFiles = new ArrayList<>();
    final List<Path> relativeResourceFiles = new ArrayList<>();

    Base() {
        projectDir = resolvePathProperty("projectDir", "property projectDir is null or empty");
        if (!Files.isDirectory(projectDir)) {
            throw new IllegalArgumentException("property projectDir is not a directory");
        }

        resourcesDir = projectDir.resolve("resources");

        targetDir = resolvePathProperty("targetDir", "property targetDir is null or empty");
        if (targetDir.equals(projectDir)) {
            throw new IllegalArgumentException("targetDir cannot be the same with projectDir");
        }
    }

    final private static Path resolvePathProperty(String propName, String errorMsg) {
        return Optional.ofNullable(System.getProperty(propName))
                .filter(s -> !s.isBlank())
                .map(Path::of)
                .map(Path::toAbsolutePath)
                .map(Path::normalize)
                .orElseThrow(() -> new IllegalArgumentException(errorMsg));
    }

    final void walkProjectDir() {
        try {
            Files.walkFileTree(projectDir, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    String dirName = dir.getFileName().toString();
                    if (dir.equals(targetDir) || "target".equals(dirName) || "build".equals(dirName))
                    {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;

                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    String fileName = file.getFileName().toString().toLowerCase();
                    if (fileName.endsWith(".java")) {
                        sourceFiles.add(file);
                    } else if (fileName.endsWith(".jar")) {
                        jarFiles.add(file);
                    } else if (file.normalize().startsWith(resourcesDir)) {
                        relativeResourceFiles.add(resourcesDir.relativize(file));
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new RuntimeException("method walkProjectDir error", e);
        }
    }
}
