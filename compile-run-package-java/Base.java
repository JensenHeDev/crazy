import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Optional;
import java.util.ArrayList;
import java.util.stream.Stream;
import java.util.stream.Collectors;
import java.net.URL;
import java.net.URI;
import java.net.URLClassLoader;
import java.net.MalformedURLException;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.FileVisitResult;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;

abstract class Base {
    final Path projectDir;
    final Path resourcesDir;
    final Path targetDir;

    final List<Path> sourceFiles = new ArrayList<>();
    final List<Path> jarFiles = new ArrayList<>();
    final List<Path> relativeResourceFiles = new ArrayList<>();
    final List<String> binaryNames = new ArrayList<>();
    String mainBinaryName;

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
                .map(Path::of)
                .map(Path::toAbsolutePath)
                .map(Path::normalize)
                .orElseThrow(() -> new IllegalArgumentException(errorMsg));
    }

    final String getJarName(Path projectDir) {
        return projectDir.getFileName().toString() + ".jar";
    }

    final void walkProjectDir() {
        this.sourceFiles.clear();
        this.jarFiles.clear();
        this.relativeResourceFiles.clear();

        try {
            Files.walkFileTree(this.projectDir, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    var dirName = dir.getFileName().toString();
                    if (dir.equals(Base.this.targetDir) || "target".equals(dirName) || "build".equals(dirName))
                    {
                        return FileVisitResult.SKIP_SUBTREE;
                    }

                    //handle sub project, if sub project is packaged, Do not compile the souce files of sub project.
                    //Instead, include the jar file.
                    var jarPath = dir.resolve(Base.this.getJarName(dir));
                    if (!dir.equals(Base.this.projectDir) && Files.exists(jarPath)) {
                        Base.this.jarFiles.add(jarPath);
                        return FileVisitResult.SKIP_SUBTREE;
                    }

                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    var fileName = file.getFileName().toString().toLowerCase();
                    if (fileName.endsWith(".java")) {
                        Base.this.sourceFiles.add(file);
                    } else if (fileName.endsWith(".jar")) {
                        if (!file.equals(Base.this.projectDir.resolve(Base.this.getJarName(Base.this.projectDir)))) {
                            Base.this.jarFiles.add(file);
                        }
                    } else if (file.startsWith(Base.this.resourcesDir)) {
                        Base.this.relativeResourceFiles.add(Base.this.resourcesDir.relativize(file));
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException("can't walk projectDir", e);
        }
    }

    final void walkTargetDir() {
        if (!Files.isDirectory(this.targetDir)) {
            throw new RuntimeException("targetDir is not a directory");
        }

        this.binaryNames.clear();

        try {
            Files.walkFileTree(this.targetDir, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    var fileName = file.getFileName().toString().toLowerCase();
                    if (fileName.endsWith(".class")) {
                        var binaryName = Base.this.targetDir.relativize(file).toString();
                        binaryName = binaryName.substring(0, binaryName.length() - 6)
                            .replace(File.separatorChar, '.');
                        Base.this.binaryNames.add(binaryName);
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException("can't walk targetDir error", e);
        }
    }

    final void copyRelativeResourceFilesToTargetDir() {
        if (!Files.isDirectory(this.targetDir)) {
            throw new RuntimeException("targetDir is not a directory");
        }

        if (this.relativeResourceFiles.isEmpty()) {
            return;
        }

        for (var relativeFile : this.relativeResourceFiles) {
            try {
                var directory = relativeFile.getParent();
                if (directory != null && Files.notExists(this.targetDir.resolve(directory))) {
                    Files.createDirectories(this.targetDir.resolve(directory));
                }
                Files.copy(
                    this.resourcesDir.resolve(relativeFile),
                    this.targetDir.resolve(relativeFile),
                    StandardCopyOption.REPLACE_EXISTING
                );
            } catch (IOException e) {
                e.printStackTrace();
                throw new UncheckedIOException("can't copy resource file to targetDir", e);
            }
        }
    }

    final void setMainBinaryName() {
        if (!Files.isDirectory(this.targetDir)) {
            throw new RuntimeException("targetDir is not a directory");
        }

        if (this.binaryNames.isEmpty()) {
            return;
        }

        var tempJarFiles = new ArrayList<Path>(this.jarFiles);
        tempJarFiles.add(this.targetDir);
        var urls = tempJarFiles.stream()
            .map(Path::toUri)
            // .map(URI::toURL)
            .flatMap(uri -> {
                try {
                    return Stream.of(uri.toURL());
                } catch (MalformedURLException _) {}
                return Stream.empty();
            })
            .toArray(URL[]::new);
        try (URLClassLoader classLoader = URLClassLoader.newInstance(urls)) {
            for (var binaryName : this.binaryNames) {
                if ("module-info".equals(binaryName)) {
                    continue;
                }
                try {
                    Class<?> clazz = classLoader.loadClass(binaryName);
                    if (clazz.getEnclosingClass() == null) {
                        Method mainMethod;
                        try {
                            mainMethod = clazz.getDeclaredMethod("main", String[].class);
                        } catch (NoSuchMethodException e) {
                            try {
                                mainMethod = clazz.getDeclaredMethod("main");
                            } catch (NoSuchMethodException ee) {
                                continue;
                            }
                        }

                        int modifiers = mainMethod.getModifiers();
                        boolean isMain =
                            mainMethod.getReturnType() == void.class &&
                            // Modifier.isStatic(modifiers) &&
                            !Modifier.isPrivate(modifiers);
                        if (!isMain) {
                            continue;
                        }
                        this.mainBinaryName = binaryName;
                        return;
                    }
                } catch (ClassNotFoundException _) {}
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't initialize classloader for targetDir", e);
        }
    }
}
