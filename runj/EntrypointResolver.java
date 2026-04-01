import java.io.File;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class EntrypointResolver {

    private static String rootPathString;
    private static String classPathString;
    private static List<String> binaryNames;

    private static void generateBinaryNames(String[] args) {
        binaryNames = Arrays.stream(args)
            .filter(s -> s.endsWith(".class"))
            .map(s -> s.substring(0, s.length() - 6))
            .map(s -> s.replace(File.separator, "."))
            .collect(Collectors.toList());
    }

    private static void printEntrypoints() {
        if (binaryNames.size() < 1) return;
        Path rootPath = Path.of(rootPathString);
        Path binPath = rootPath.resolve(Path.of(classPathString));
        try (
            var classLoader = URLClassLoader.newInstance(
                new URL[] { binPath.toUri().toURL() }
            )
        ) {
            for (var name : binaryNames) {
                try {
                    var clz = classLoader.loadClass(name);
                    if (clz.getEnclosingClass() == null) {
                        var method = clz.getDeclaredMethod(
                            "main",
                            String[].class
                        );
                        var mod = method.getModifiers();
                        var isMain =
                            method.getReturnType() == void.class &&
                            Modifier.isStatic(mod) &&
                            !Modifier.isPrivate(mod);

                        if (!isMain) {
                            continue;
                        }
                        System.out.println(name);
                        return;
                    }
                } catch (ClassNotFoundException | NoSuchMethodException e) {
                    continue;
                }
            }
        } catch (IOException e) {
            System.out.println("property rootPathString or classPath error");
        }
    }

    static void main(String[] args) {
        rootPathString = Optional.ofNullable(
            System.getProperty("rootPath")
        ).orElseThrow(() -> new RuntimeException("property rootPath is null"));
        classPathString = Optional.ofNullable(
            System.getProperty("classPath")
        ).orElse("bin");

        generateBinaryNames(args);
        printEntrypoints();
    }
}
