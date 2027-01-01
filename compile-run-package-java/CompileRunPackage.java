import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Collectors;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Single source file so the JDK 21 source launcher can run it from any directory. */
public final class CompileRunPackage {
    private static final String USAGE =
            "Usage: runj [-c|--compile] [-p|--package] [-r|--run] [--main CLASS] [--] [args...]";

    public static void main(String[] args) {
        int status;
        try {
            Options options = Options.parse(args);
            if (options.help()) {
                System.out.println(USAGE);
                return;
            }
            Path root = Path.of(System.getProperty("projectDir", ".")).toRealPath();
            if (!Files.isDirectory(root) || root.getFileName() == null) {
                throw new IOException("Expected a project directory below a filesystem root: " + root);
            }
            status = build(new Project(root), options);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("runj: interrupted");
            status = 130;
        } catch (IllegalArgumentException e) {
            System.err.println("runj: " + e.getMessage() + "\n" + USAGE);
            status = 2;
        } catch (IOException | UncheckedIOException | LinkageError e) {
            System.err.println("runj: " + e);
            for (Throwable cause : e.getSuppressed()) {
                System.err.println("runj: cleanup failed: " + cause);
            }
            status = 1;
        }
        System.exit(status);
    }

    private record Options(boolean run, boolean pack, boolean help, String main, List<String> args) {
        static Options parse(String[] argv) {
            boolean run = false;
            boolean pack = false;
            String main = null;
            int i = 0;
            // Preserve the original Java entry point, where all arguments belong to the application.
            String phases = System.getProperty("phases");
            if (phases != null) {
                for (String phase : phases.split(",")) {
                    switch (phase.strip()) {
                        case "run" -> run = true;
                        case "package" -> pack = true;
                        case "", "compile" -> { }
                        default -> throw new IllegalArgumentException("Unknown phase: " + phase);
                    }
                }
            } else {
                while (i < argv.length && argv[i].startsWith("-")) {
                    String flag = argv[i++];
                    if (flag.equals("--")) break;
                    switch (flag) {
                        case "-c", "-compile", "--compile" -> { }
                        case "-r", "-run", "--run" -> run = true;
                        case "-p", "-package", "--package" -> pack = true;
                        case "-h", "--help" -> { return new Options(false, false, true, null, List.of()); }
                        case "--main" -> {
                            if (main != null || i == argv.length || argv[i].isBlank() || argv[i].startsWith("-")) {
                                throw new IllegalArgumentException("Specify --main CLASS once");
                            }
                            main = argv[i++];
                        }
                        default -> throw new IllegalArgumentException("Unknown option: " + flag);
                    }
                }
            }
            if (!run && i < argv.length) throw new IllegalArgumentException("Arguments require --run");
            if (main != null && !run && !pack) throw new IllegalArgumentException("--main requires --run or --package");
            return new Options(run, pack, false, main, Arrays.asList(argv).subList(i, argv.length));
        }
    }

    private static int build(Project project, Options options) throws IOException, InterruptedException {
        project.scan();
        try (Workspace work = new Workspace()) {
            project.compile(work.classes);
            if (!options.run() && !options.pack()) return 0;

            var classpath = new ArrayList<Path>();
            classpath.add(work.classes);
            classpath.addAll(project.jars);
            if (options.run()) {
                for (Path entry : classpath) {
                    if (entry.toString().contains(File.pathSeparator)) {
                        throw new IOException("Classpath entry contains '" + File.pathSeparator + "': " + entry);
                    }
                }
            }
            String main = findMain(classpath, options);
            project.copyResources(work.classes);
            if (options.pack()) project.pack(work, main);
            if (!options.run()) return 0;

            String java = File.separatorChar == '\\' ? "java.exe" : "java";
            var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", java).toString(),
                    "-cp", classpath.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)), main));
            command.addAll(options.args());
            return work.start(new ProcessBuilder(command).directory(project.root.toFile()).inheritIO()).waitFor();
        }
    }

    private static final class Project extends SimpleFileVisitor<Path> {
        private final Path root;
        private final Path resources;
        private final Path output;
        private final List<Path> sources = new ArrayList<>();
        private final List<Path> jars = new ArrayList<>();
        private final List<Path> assets = new ArrayList<>();

        Project(Path root) {
            this.root = root;
            resources = root.resolve("resources");
            output = root.resolve(root.getFileName() + ".jar");
        }

        void scan() throws IOException {
            Files.walkFileTree(root, this);
            if (sources.isEmpty()) throw new IOException("No Java source files found in " + root);
            sources.sort(null);
            jars.sort(null);
            assets.sort(null);
        }

        @Override
        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
            if (attrs.isSymbolicLink() || attrs.isOther()) return FileVisitResult.SKIP_SUBTREE;
            if (dir.equals(root) || dir.startsWith(resources)) return FileVisitResult.CONTINUE;
            String name = dir.getFileName().toString();
            if (name.startsWith(".") || name.equals("target") || name.equals("build")) {
                return FileVisitResult.SKIP_SUBTREE;
            }
            // A previously packaged subproject contributes its JAR, not a second copy of its sources.
            Path jar = dir.resolve(name + ".jar");
            if (Files.isRegularFile(jar, NOFOLLOW_LINKS)) {
                jars.add(jar);
                return FileVisitResult.SKIP_SUBTREE;
            }
            return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
            if (!attrs.isRegularFile()) return FileVisitResult.CONTINUE;
            String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            if (file.startsWith(resources)) {
                if (file.equals(resources)) throw new IOException("resources must be a directory");
                assets.add(resources.relativize(file));
            } else if (name.equals("module-info.java")) {
                throw new IOException("Java modules are not supported: " + file);
            } else if (name.endsWith(".java")) {
                sources.add(file);
            } else if (name.endsWith(".jar") && !file.equals(output)) {
                jars.add(file);
            }
            return FileVisitResult.CONTINUE;
        }

        void compile(Path classes) throws IOException {
            var compiler = ToolProvider.getSystemJavaCompiler();
            if (compiler == null) throw new IOException("A full JDK 21 or later is required");
            try (var files = compiler.getStandardFileManager(null, Locale.ROOT, StandardCharsets.UTF_8)) {
                files.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(classes));
                files.setLocationFromPaths(StandardLocation.CLASS_PATH, jars);
                files.setLocationFromPaths(StandardLocation.SOURCE_PATH, List.of());
                var units = files.getJavaFileObjectsFromPaths(sources);
                var flags = List.of("-encoding", "UTF-8", "-Xlint:all", "-proc:none");
                if (!compiler.getTask(null, files, null, flags, null, units).call()) {
                    throw new IOException("Compilation failed");
                }
            }
        }

        void copyResources(Path classes) throws IOException {
            for (Path relative : assets) {
                if (JarFile.MANIFEST_NAME.equalsIgnoreCase(entryName(relative))
                        || Files.exists(classes.resolve(relative), NOFOLLOW_LINKS)) {
                    throw new IOException("Resource conflicts with generated output: " + relative);
                }
            }
            for (Path relative : assets) {
                Path target = classes.resolve(relative);
                Files.createDirectories(target.getParent());
                Files.copy(resources.resolve(relative), target, NOFOLLOW_LINKS);
            }
        }

        void pack(Workspace work, String main) throws IOException {
            var manifest = new Manifest();
            var attributes = manifest.getMainAttributes();
            attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
            attributes.putValue("Created-By", "runj");
            if (main != null) attributes.put(Attributes.Name.MAIN_CLASS, main);
            if (!jars.isEmpty()) {
                var base = root.toUri();
                String paths = jars.stream().map(path -> base.relativize(path.toUri()).toASCIIString())
                        .collect(Collectors.joining(" "));
                attributes.put(Attributes.Name.CLASS_PATH, paths);
            }
            // Publish only a completely closed archive. Keep any previous JAR on failure.
            Path staged = work.stageJar(root);
            try (var archive = new JarOutputStream(Files.newOutputStream(staged), manifest)) {
                for (Path file : regularFiles(work.classes)) {
                    archive.putNextEntry(new JarEntry(entryName(work.classes.relativize(file))));
                    Files.copy(file, archive);
                    archive.closeEntry();
                }
            }
            publish(staged, output);
        }
    }

    private static void publish(Path staged, Path output) throws IOException {
        for (int attempt = 1; ; attempt++) {
            try {
                Files.move(staged, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (AccessDeniedException e) {
                if (attempt >= 8) throw new IOException("Cannot publish " + output + ": " + e, e);
                try {
                    Thread.sleep(50L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Cannot publish " + output + ": " + e, e);
                }
            } catch (IOException e) {
                throw new IOException("Cannot publish " + output + ": " + e, e);
            }
        }
    }

    private static String entryName(Path relative) {
        return relative.toString().replace(File.separatorChar, '/');
    }

    private static List<Path> regularFiles(Path dir) throws IOException {
        try (var files = Files.walk(dir)) {
            return files.filter(path -> Files.isRegularFile(path, NOFOLLOW_LINKS)).sorted().toList();
        }
    }

    private static String findMain(List<Path> classpath, Options options) throws IOException {
        URL[] urls = new URL[classpath.size()];
        for (int i = 0; i < urls.length; i++) {
            urls[i] = classpath.get(i).toUri().toURL();
        }
        Path classes = classpath.getFirst();
        List<String> candidates = new ArrayList<>();
        // Use the same ordering as the application JVM. Do not load tool classes or run initializers.
        try (var loader = new URLClassLoader(urls, ClassLoader.getPlatformClassLoader())) {
            for (Path file : regularFiles(classes)) {
                String name = entryName(classes.relativize(file));
                if (!name.endsWith(".class")) continue;
                String binary = name.substring(0, name.length() - ".class".length()).replace('/', '.');
                if (options.main() != null && !options.main().equals(binary)) continue;
                try {
                    Class<?> type = Class.forName(binary, false, loader);
                    if (type.getEnclosingClass() != null) continue;
                    var method = type.getDeclaredMethod("main", String[].class);
                    int flags = method.getModifiers();
                    if (Modifier.isPublic(flags) && Modifier.isStatic(flags) && method.getReturnType() == void.class) {
                        candidates.add(binary);
                    }
                } catch (NoSuchMethodException ignored) {
                    // Most compiled types do not declare an entry point.
                } catch (ClassNotFoundException | LinkageError e) {
                    throw new IOException("Cannot inspect " + binary + ": " + e, e);
                }
            }
        }
        if (candidates.size() > 1) {
            candidates.sort(null);
            throw new IOException("Multiple entry points: " + String.join(", ", candidates) + ". Use --main CLASS");
        }
        if (candidates.isEmpty() && (options.run() || options.main() != null)) {
            String where = options.main() == null ? "" : " in " + options.main();
            throw new IOException("No public static void main(String[]) found" + where);
        }
        return candidates.isEmpty() ? null : candidates.getFirst();
    }

    /** Own only this invocation's files and child. Also clean up on an ordinary JVM shutdown signal. */
    private static final class Workspace implements AutoCloseable {
        final Path classes;
        private final Thread hook = new Thread(this::shutdown, "runj-cleanup");
        private Path staged;
        private Process child;
        private boolean closed;

        Workspace() throws IOException {
            classes = Files.createTempDirectory(".runj-");
            Runtime.getRuntime().addShutdownHook(hook);
        }

        synchronized Path stageJar(Path root) throws IOException {
            if (closed) throw new IOException("Build interrupted");
            staged = Files.createTempFile(root, ".runj-", ".tmp");
            return staged;
        }

        synchronized Process start(ProcessBuilder builder) throws IOException {
            if (closed) throw new IOException("Build interrupted");
            child = builder.start();
            return child;
        }

        private void shutdown() {
            try {
                close();
            } catch (IOException e) {
                System.err.println("runj: cleanup failed: " + e);
            }
        }

        @Override
        public synchronized void close() throws IOException {
            if (closed) return;
            closed = true;
            if (child != null && child.isAlive()) {
                child.destroyForcibly().onExit().join();
            }
            try {
                if (staged != null) Files.deleteIfExists(staged);
            } finally {
                List<Path> files;
                try (var tree = Files.walk(classes)) {
                    files = tree.sorted(Comparator.reverseOrder()).toList();
                }
                for (Path file : files) Files.deleteIfExists(file);
            }
            try {
                Runtime.getRuntime().removeShutdownHook(hook);
            } catch (IllegalStateException ignored) {
                // Shutdown already in progress.
            }
        }
    }
}
