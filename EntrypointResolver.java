import java.io.File;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Arrays;

public class EntrypointResolver {

    static void main(String[] args) {
        Path projectRoorPath = Path.of(System.getProperty("projectRoorPath"));
        var binPath = projectRoorPath.resolve(Path.of("bin"));

        try (
            var classLoader = URLClassLoader.newInstance(
                new URL[] { binPath.toUri().toURL() }
            )
        ) {
            for (var arg : args) {
                var name = arg
                    .substring(0, arg.lastIndexOf('.'))
                    .replace(File.separator, ".");
                try {
                    var clazz = classLoader.loadClass(name);
                    var methods = clazz.getDeclaredMethods();
                    var count = Arrays.stream(methods)
                        .filter(m -> !Modifier.isPrivate(m.getModifiers()))
                        .filter(m -> Modifier.isStatic(m.getModifiers()))
                        .filter(m -> m.getReturnType() == void.class)
                        .filter(m -> "main".equals(m.getName()))
                        .filter(m -> m.getParameterCount() == 1)
                        .filter(m -> m.getParameterTypes()[0] == String[].class)
                        .count();
                    if (count == 1) {
                        System.out.println(name);
                    }
                } catch (ClassNotFoundException e) {
                    e.printStackTrace();
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
