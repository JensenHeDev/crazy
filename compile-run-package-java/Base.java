import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.ArrayList;
import java.util.Optional;
import java.net.URL;
import java.net.URLClassLoader;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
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
    final List<String> binaryNames = new ArrayList<>();

    Base() {
        this.projectDir = resolvePathProperty("projectDir", "property projectDir is null or empty");
        if (!Files.isDirectory(this.projectDir)) {
            throw new IllegalArgumentException("property projectDir is not a directory");
        }

        this.resourcesDir = this.projectDir.resolve("resources");

        this.targetDir = resolvePathProperty("targetDir", "property targetDir is null or empty");
        if (this.targetDir.equals(this.projectDir)) {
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
            Files.walkFileTree(this.projectDir, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    String dirName = dir.getFileName().toString();
                    if (dir.equals(Base.this.targetDir) || "target".equals(dirName) || "build".equals(dirName))
                    {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    String fileName = file.getFileName().toString().toLowerCase();
                    if (fileName.endsWith(".java")) {
                        Base.this.sourceFiles.add(file);
                    } else if (fileName.endsWith(".jar")) {
                        Base.this.jarFiles.add(file);
                    } else if (file.normalize().startsWith(Base.this.resourcesDir)) {
                        Base.this.relativeResourceFiles.add(Base.this.resourcesDir.relativize(file));
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException("method walkProjectDir error", e);
        }
    }

    final void walkTargetDir() {
        if (!Files.isDirectory(this.targetDir)) {
            throw new RuntimeException("targetDir is not a directory");
        }

        try {
            Files.walkFileTree(this.targetDir, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    String fileName = file.getFileName().toString().toLowerCase();
                    if (fileName.endsWith(".class")) {
                        String binaryName = Base.this.targetDir.relativize(file).toString();
                        binaryName = binaryName.substring(0, binaryName.length() - 6);
                        binaryName = binaryName.replace(File.separatorChar, '.');
                        Base.this.binaryNames.add(binaryName);
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException("method walkTargetDir error", e);
        }
    }

    final String getMainBinaryName() {
        if (!Files.isDirectory(this.targetDir)) {
            throw new RuntimeException("targetDir is not a directory");
        }

        if (this.binaryNames.isEmpty()) {
            return null;
        }

        try (URLClassLoader classLoader = URLClassLoader.newInstance(new URL[] { targetDir.toUri().toURL() })) {
            for (var binaryName : this.binaryNames) {
                try {
                    Class<?> clazz = classLoader.loadClass(binaryName);
                    if (clazz.getEnclosingClass() == null) {
                        Method method = clazz.getDeclaredMethod("main", String[].class);
                        int modifiers = method.getModifiers();
                        boolean isMain =
                            method.getReturnType() == void.class &&
                            Modifier.isStatic(modifiers) &&
                            !Modifier.isPrivate(modifiers);
                        if (!isMain) {
                            continue;
                        }
                        return binaryName;
                    }
                } catch (ClassNotFoundException e) {
                    throw new RuntimeException("can't load class " + binaryName, e);
                } catch (NoSuchMethodException ignored) {}
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't initialize classloader for targetDir", e);
        }
        return null;
    }

}
