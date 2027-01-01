import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

/** Executed by RunjSmoke inside its disposable work directory. */
public final class Regression {
    private static final Path WORK = Path.of("").toAbsolutePath();
    private static final Path HOME = Path.of(System.getProperty("java.home"));
    private static final boolean WINDOWS = java.io.File.separatorChar == '\\';
    private static final String JAVA = HOME.resolve(WINDOWS ? "bin/java.exe" : "bin/java").toString();
    private static final String CLASSES = System.getProperty("java.class.path");
    private static final String TOOL = "CompileRunPackage";
    private static final String[] ARGS = {"a b", "", "#skip", "-x", "@file"};
    private static final String APP = """
            public class App {
                public static void main(String[] args) {
                    System.out.println(java.util.Arrays.toString(args));
                }
            }
            """;

    public static void main(String[] args) throws Exception {
        Path repo = Path.of(args[0]);
        check(WORK.getParent().equals(repo) && WORK.getFileName().toString().startsWith(".runj-smoke-"),
                "Run via java tests/RunjSmoke.java --all");
        patterns();
        check(exec(WORK, 0, JAVA, repo.resolve("patterns/foo/bar/Record.java").toString())
                .equals("Record[one=A, other=B]"), "record source launch");
        failures();
        resourcesAndEntries();
        dependencies();
        launchers(repo);
        System.out.println("OK");
    }

    private static void patterns() throws Exception {
        var inputs = Arrays.asList(null, "", "+2", " 3", "0", "-4", "7 ", "2",
                "2147483647", "-2147483648", "2147483648", "-2147483649");
        var expected = List.of(2, 0, -4, 2, Integer.MAX_VALUE, Integer.MIN_VALUE);
        check(expected.equals(FilterOutNonInt.mapAndFilter(inputs)), "map/filter");
        check(expected.equals(FilterOutNonInt.flatMap(inputs)), "flatMap");
        check(expected.equals(FilterOutNonInt.mapMulti(inputs)), "mapMulti");
        check(new foo.bar.Record().equals(new foo.bar.Record("A", "B")), "record constructors");

        Path folder = Files.createDirectory(WORK.resolve("lines"));
        Path input = Files.writeString(folder.resolve("in"), "中文\nlast");
        Path output = folder.resolve("out");
        ReadWriteFileWithStream.copyLines(input, output);
        String nl = System.lineSeparator();
        check(Files.readString(output).equals("中文" + nl + "last" + nl), "line endings");
        Files.writeString(output, "keep");
        Files.write(input, new byte[] {(byte) 0xff});
        java(folder, 1, "ReadWriteFileWithStream", "in", "out");
        check(Files.readString(output).equals("keep"), "invalid input truncated destination");
        Files.writeString(input, "original");
        java(folder, 1, "ReadWriteFileWithStream", "in", "in");
        java(folder, 1, "ReadWriteFileWithStream", "missing", "out");
        java(folder, 1, "ReadWriteFileWithStream", "in", "out/nested");
        check(Files.readString(output).equals("keep"), "failed copy changed destination");
        try {
            Files.createLink(folder.resolve("alias"), input);
            java(folder, 1, "ReadWriteFileWithStream", "in", "alias");
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException e) {
            System.err.println("SKIP: hard links unavailable on this filesystem");
        }
        check(Files.readString(input).equals("original"), "same-file copy changed input");
        assertClean(folder);
    }

    private static void failures() throws Exception {
        Path root = Files.createDirectory(WORK.resolve("errors"));
        contains(java(root, 1, TOOL), "No Java source");
        contains(java(root, 2, TOOL, "--unknown"), "Usage:");
        contains(java(root, 2, TOOL, "--main"), "--main");
        contains(java(root, 2, TOOL, "-c", "unexpected"), "--run");
        Path module = Files.writeString(root.resolve("module-info.java"), "module demo {}");
        contains(java(root, 1, TOOL), "modules");
        Files.delete(module);
        Path src = Files.writeString(root.resolve("App.java"), "invalid source");
        contains(java(root, 1, TOOL, "-p"), "Compilation failed");
        Files.writeString(src, "class App { void main() {} }");
        // A non-empty directory at the destination forces the final move to fail even as admin.
        Path blocked = Files.createDirectory(root.resolve("errors.jar"));
        Path marker = Files.writeString(blocked.resolve("keep"), "preserved");
        java(root, 1, TOOL, "-p");
        check(Files.readString(marker).equals("preserved"), "damaged existing destination");
        assertClean(root);
        Files.delete(marker);
        Files.delete(blocked);
        contains(java(root, 1, TOOL, "-r"), "No public static");
        java(root, 0, TOOL, "-package");
        try (var jar = new JarFile(root.resolve("errors.jar").toFile())) {
            check(jar.getManifest().getMainAttributes().getValue("Main-Class") == null, "library has main");
        }
        Files.writeString(src, "class App { public static void main(String[] a) { System.exit(7); } }");
        java(root, 7, TOOL, "--run");
        java(root, 0, TOOL, "-compile");
        Files.writeString(root.resolve("broken.bin"), "bad");
        contains(java(root, 1, "CatMf"), "Usage:");
        contains(java(root, 2, "CatMf", "missing.jar"), "file not found");
        contains(java(root, 2, "CatMf", "broken.bin"), "invalid JAR");
        try (var jar = new JarOutputStream(Files.newOutputStream(root.resolve("empty.jar")))) {
            jar.finish();
        }
        contains(java(root, 2, "CatMf", "empty.jar"), "missing META-INF/MANIFEST.MF");
        assertClean(root);
    }

    private static void resourcesAndEntries() throws Exception {
        Path root = Files.createDirectory(WORK.resolve("build"));
        Files.writeString(root.resolve("CompileRunPackage.java"), APP.replace("App", TOOL));
        Files.writeString(root.resolve("Another.java"), """
                class Another {
                    static { if (System.nanoTime() != 0) throw new Error("must not initialize"); }
                    public static void main(String[] args) {}
                }
                """);
        for (String dir : List.of("target", "build", ".git")) {
            Files.writeString(Files.createDirectory(root.resolve(dir)).resolve("Bad.java"), "ignore");
        }
        Path resources = Files.createDirectory(root.resolve("resources"));
        for (String name : List.of("build/Raw.java", "target/test.jar", "nested/file.txt")) {
            Files.createDirectories(resources.resolve(name).getParent());
            Files.writeString(resources.resolve(name), "opaque");
        }
        Path outside = Files.writeString(WORK.resolve("external.txt"), "private fixture");
        try {
            Files.createSymbolicLink(resources.resolve("link.txt"), outside);
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException e) {
            System.err.println("SKIP: symbolic links unavailable on this filesystem");
        }
        contains(java(root, 1, TOOL, "-r"), "Another, CompileRunPackage");
        contains(java(root, 1, TOOL, "-r", "--main", "Missing"), "Missing");
        String result = java(root, 0, TOOL, "-p", "-r", "--main", TOOL, "--", "a b", "", "#skip", "-x", "@file");
        check(result.equals(Arrays.toString(ARGS)), "arguments: " + result);
        Path jarPath = root.resolve("build.jar");
        try (var archive = new JarFile(jarPath.toFile())) {
            for (String name : List.of("build/Raw.java", "target/test.jar", "nested/file.txt")) {
                check(archive.getEntry(name) != null, "missing resource " + name);
            }
            check(archive.getEntry("link.txt") == null, "followed a resource symlink");
            check(TOOL.equals(archive.getManifest().getMainAttributes().getValue("Main-Class")), "selected entry");
        }
        byte[] previous = Files.readAllBytes(jarPath);
        Files.writeString(resources.resolve("CompileRunPackage.class"), "conflict");
        contains(java(root, 1, TOOL, "-p", "--main", TOOL), "conflicts");
        check(Arrays.equals(previous, Files.readAllBytes(jarPath)), "replaced good JAR on failure");
        assertClean(root);
    }

    private static void dependencies() throws Exception {
        Path root = Files.createDirectory(WORK.resolve("portable # 中文"));
        Path lib = Files.createDirectory(root.resolve("helper # 库"));
        Files.writeString(lib.resolve("Api.java"), """
                package lib;
                public class Api { public static String text() { return "from library"; } }
                """);
        java(lib, 0, TOOL, "-p");
        Files.writeString(lib.resolve("Ignored.java"), "do not compile twice");
        Files.writeString(root.resolve("Main.java"), """
                public class Main {
                    public static void main(String[] args) { System.out.println(lib.Api.text()); }
                }
                """);
        boolean nativeUtf = canEncodeNative("中文库");
        if (nativeUtf) {
            String output = exec(root, 0, JAVA, "-Dphases=run,package", "-cp", CLASSES, TOOL);
            check(output.equals("from library"), "project classpath: " + output);
        } else {
            // Windows java.exe decodes argv (-cp/-jar) with the ANSI code page (e.g. Cp1252).
            java(root, 0, TOOL, "-p");
        }
        Path ext = Files.createDirectory(WORK.resolve("portable # ext"));
        Path extLib = Files.createDirectory(ext.resolve("helper # lib"));
        Files.writeString(extLib.resolve("Api.java"), """
                package lib;
                public class Api { public static String text() { return "ext-ok"; } }
                """);
        java(extLib, 0, TOOL, "-p");
        Files.writeString(ext.resolve("Ext.java"), """
                public class Ext { public static void main(String[] args) { System.out.println(lib.Api.text()); } }
                """);
        check(exec(WORK, 0, JAVA, "-DprojectDir=" + ext, "-Dphases=run", "-cp", CLASSES, TOOL).equals("ext-ok"),
                "explicit projectDir");
        String jar = root.getFileName() + ".jar";
        check(!Files.exists(WORK.resolve(jar)), "wrote to caller directory");
        try (var archive = new JarFile(root.resolve(jar).toFile())) {
            String cp = archive.getManifest().getMainAttributes().getValue("Class-Path");
            check(cp.startsWith("helper%20%23%20") && !cp.contains("\\") && !cp.contains("库"), cp);
        }
        // Move the archive with its dependency tree, without rebuilding it first.
        Path moved = Files.move(root, WORK.resolve("moved"));
        if (nativeUtf) {
            check(exec(moved, 0, JAVA, "-jar", jar).equals("from library"), "relocated JAR");
        }
        Files.delete(moved.resolve(jar));
        // Two publishers must use independent staging files and leave a complete archive.
        var cmd = List.of(JAVA, "-cp", CLASSES, TOOL, "--package");
        Process first = start(moved, cmd);
        try {
            exec(moved, 0, cmd.toArray(String[]::new));
            finish(first, 0, "concurrent package");
        } finally {
            stop(first);
        }
        check(exec(moved, 0, JAVA, "-jar", "moved.jar").equals("from library"), "concurrent JAR");
        assertClean(moved);
    }

    private static void launchers(Path repo) throws Exception {
        Path dir = Files.createDirectory(WORK.resolve(canEncodeNative("中文") ? "tools # 中文" : "tools # dir"));
        Path project = Files.createDirectory(WORK.resolve("app with spaces"));
        Files.writeString(project.resolve("App.java"), APP);
        for (String file : List.of("runj", "catmf", "runj.cmd", "catmf.cmd", "CompileRunPackage.java", "CatMf.java")) {
            Files.copy(repo.resolve("compile-run-package-java").resolve(file), dir.resolve(file));
        }
        if (WINDOWS) {
            verifyLauncher(project, dir, List.of("cmd.exe", "/d", "/c", "call"), ".cmd");
        }
        String shell = System.getenv("RUNJ_TEST_SH");
        if (!WINDOWS || shell != null) {
            verifyLauncher(project, dir, List.of(shell == null ? "sh" : shell), "");
        }
        assertClean(project);
    }

    private static void verifyLauncher(Path project, Path dir, List<String> command, String suffix) throws Exception {
        var run = new ArrayList<>(command);
        run.add(dir.resolve("runj" + suffix).toString().replace('\\', '/'));
        run.addAll(List.of("-run", "--package", "--"));
        run.addAll(List.of(ARGS));
        String output = exec(project, 0, run.toArray(String[]::new));
        check(output.equals(Arrays.toString(ARGS)), "launcher args: " + output);
        var cat = new ArrayList<>(command);
        cat.add(dir.resolve("catmf" + suffix).toString().replace('\\', '/'));
        cat.add("app with spaces.jar");
        contains(exec(project, 0, cat.toArray(String[]::new)), "Main-Class: App");
    }

    private static String java(Path cwd, int status, String... args) throws Exception {
        var cmd = new ArrayList<>(List.of(JAVA, "-cp", CLASSES));
        cmd.addAll(List.of(args));
        return exec(cwd, status, cmd.toArray(String[]::new));
    }

    private static Process start(Path cwd, List<String> command) throws IOException {
        if (command.getFirst().equals(JAVA)) {
            var local = new ArrayList<>(command);
            local.add(1, "-Djava.io.tmpdir=" + WORK.resolve("tmp"));
            command = local;
        }
        var builder = new ProcessBuilder(command).directory(cwd.toFile()).redirectErrorStream(true);
        var env = builder.environment();
        env.put("JAVA_HOME", HOME.toString());
        for (String key : List.of("TMPDIR", "TMP", "TEMP")) {
            env.put(key, WORK.resolve("tmp").toString());
        }
        return builder.start();
    }

    private static String exec(Path cwd, int status, String... command) throws Exception {
        Process child = start(cwd, List.of(command));
        try {
            return finish(child, status, cwd.getFileName().toString());
        } finally {
            stop(child);
        }
    }

    private static String finish(Process process, int status, String context) throws Exception {
        check(process.waitFor(30, TimeUnit.SECONDS), "timeout in " + context);
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        check(process.exitValue() == status, context + " expected exit " + status
                + ", got " + process.exitValue() + ": " + output);
        return output;
    }

    private static void stop(Process process) throws InterruptedException {
        if (process.isAlive()) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly().waitFor();
        }
    }

    private static void assertClean(Path path) throws IOException {
        try (var files = Files.list(path)) {
            check(files.noneMatch(p -> p.toString().endsWith(".tmp")), "temporary files left in " + path);
        }
        try (var files = Files.list(WORK.resolve("tmp"))) {
            check(files.noneMatch(p -> p.getFileName().toString().startsWith(".runj-")), "leaked workspace");
        }
    }

    private static void contains(String text, String expected) {
        check(text.contains(expected), "missing " + expected + " in " + text);
    }

    private static boolean canEncodeNative(String text) {
        return Charset.forName(System.getProperty("sun.jnu.encoding", "UTF-8")).newEncoder().canEncode(text);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
