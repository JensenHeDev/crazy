import java.io.File;
import java.io.IOException;

/**
首先, 一个概念:
canonical/kəˈnɑːnɪkl/
getCanonicalPath的定义中说明:
A canonical pathname is both absolute and unique.
The precise definition of canonical form is system-dependent.
This method first converts this pathname to absolute form if necessary,
as if by invoking the getAbsolutePath() method,
and then maps it to its unique form in a system-dependent way.
This typically involves removing redundant names
such as "." and ".." from the pathname,
resolving symbolic links,
and converting drive letters to a standard case (on Microsoft Windows platforms).
*/
public class MyClass {
    public static void main(String... args) {
        var file = new File(".");
        try {
            var canonicalFile = file.getCanonicalFile();
            System.out.println(file.getParent());
            System.out.println(canonicalFile.getParent());
            System.out.println(file.getPath()); // .
            System.out.println(file.getAbsolutePath()); // /home/gy/Projects/crazy/File/.
            System.out.println(canonicalFile.getPath()); // /home/gy/Projects/crazy/File

            //上面看到canonicalFile的path更规整, 那么, file和canonicalFile的listFiles方法有和不同
            System.out.println("---listFiles---");
            for (var f : file.listFiles()) {
                System.out.println(f.getCanonicalPath()); //和f.getPath() 都不会输出.和..
            }
            System.out.println("---------------");
        } catch(IOException e) {
            System.out.println(e.getMessage());
        }

    }
}
