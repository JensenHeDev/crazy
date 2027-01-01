import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import javax.tools.ToolProvider;

/** Run from the repository root with a full JDK: java tests/RunjSmoke.java */
public final class RunjSmoke {
    private static final Path BIN = Path.of(System.getProperty("java.home"), "bin");
    private static final String EXPECTED = "hello|42|resource-ok";

    public static void main(String[] args) throws Exception {
        boolean full = args.length == 1 && args[0].equals("--all");
        require(full || args.length == 0, "Usage: java tests/RunjSmoke.java [--all]");
        Path repo = Path.of("").toAbsolutePath();
        Path work = Files.createTempDirectory(repo, ".runj-smoke-");
        try {
            check(repo, work, full);
        } finally {
            List<Path> paths;
            try (var tree = Files.walk(work)) {
                paths = tree.sorted(Comparator.reverseOrder()).toList();
            }
            for (Path path : paths) {
                Files.delete(path);
            }
        }
        System.out.println("PASS: filter, compile, run, nested resource, manifest, java -jar, cleanup");
        if (full) System.out.println("PASS: safety, CLI, classpath, relocation, concurrency, launchers, examples");
    }

    private static void check(Path repo, Path work, boolean full) throws Exception {
        Path classes = Files.createDirectory(work.resolve("classes"));
        var flags = new ArrayList<>(List.of("-encoding", "UTF-8", "-Xlint:all", "-Werror",
                "-proc:none", "-d", classes.toString()));
        for (String directory : List.of("compile-run-package-java", "patterns", "tests")) {
            try (var files = Files.walk(repo.resolve(directory))) {
                files.filter(p -> p.toString().endsWith(".java")).sorted()
                        .map(Path::toString).forEach(flags::add);
            }
        }
        int status = ToolProvider.getSystemJavaCompiler().run(null, null, null, flags.toArray(String[]::new));
        require(status == 0, "Tool or example compilation failed. Check the selected JDK.");

        Path project = Files.createDirectory(work.resolve("demo"));
        Path temp = Files.createDirectory(work.resolve("tmp"));
        Path data = Files.createDirectories(project.resolve("resources/nested"));
        Files.writeString(data.resolve("message.txt"), "resource-ok");
        Files.writeString(project.resolve("Main.java"), """
                package sample;
                import java.nio.charset.StandardCharsets;
                public class Main {
                    public static void main(String[] args) throws Exception {
                        try (var in = Main.class.getResourceAsStream("/nested/message.txt")) {
                            String value = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                            System.out.println(String.join("|", args) + "|" + value);
                        }
                    }
                }
                """);

        expect(project, temp, "FilterOutNonInt", "[1, 2, 3]", "-cp", classes.toString(), "FilterOutNonInt");
        expect(project, temp, "runj", EXPECTED, "-DprojectDir=" + project, "-Dphases=run,package",
                "-cp", classes.toString(), "CompileRunPackage", "hello", "42");
        try (var entries = Files.list(temp)) {
            require(entries.findAny().isEmpty(), "runj left temporary files after success");
        }
        Path jar = project.resolve("demo.jar");
        try (JarFile archive = new JarFile(jar.toFile())) {
            var attributes = archive.getManifest().getMainAttributes();
            require("sample.Main".equals(attributes.getValue("Main-Class")), "Wrong Main-Class");
            require(archive.getEntry("nested/message.txt") != null, "Missing resource in JAR");
        }
        expect(project, temp, "java -jar", EXPECTED, "-jar", jar.toString(), "hello", "42");
        if (full) {
            expect(work, temp, "regressions", "OK", "-cp", classes.toString(), "Regression", repo.toString());
            // HotSpot may leave an empty hsperfdata directory even after java -version.
            // Inspect its children too, so no actual files are exempt from the cleanup check.
            try (var entries = Files.walk(temp)) {
                require(entries.skip(1).allMatch(p -> p.getParent().equals(temp) && Files.isDirectory(p)
                        && p.getFileName().toString().startsWith("hsperfdata_")),
                        "Regression suite found leaked temporary files");
            }
        }
    }

    private static void expect(Path project, Path temp, String step, String expected, String... args)
            throws Exception {
        String executable = File.separatorChar == '\\' ? "java.exe" : "java";
        var command = new ArrayList<>(List.of(BIN.resolve(executable).toString(), "-Djava.io.tmpdir=" + temp));
        command.addAll(List.of(args));
        Path output = temp.getParent().resolve("stdout.txt");
        var builder = new ProcessBuilder(command).directory(project.toFile())
                .redirectError(ProcessBuilder.Redirect.INHERIT).redirectOutput(output.toFile());
        builder.environment().remove("CLASSPATH");
        Process child = builder.start();
        try {
            if (!child.waitFor(120, TimeUnit.SECONDS)) {
                throw new AssertionError(step + " timed out");
            }
        } finally {
            if (child.isAlive()) {
                child.descendants().forEach(ProcessHandle::destroyForcibly);
                child.destroyForcibly().waitFor();
            }
        }
        require(child.exitValue() == 0, step + " failed with exit code " + child.exitValue());
        String actual = Files.readString(output).strip();
        require(expected.equals(actual), step + ": expected " + expected + ", got " + actual);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
