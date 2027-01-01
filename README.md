# crazy · Java 工具与示例

用 `runj` 编译、运行和打包小型 Java 项目，用 `catmf` 查看 JAR 的原始清单。`patterns/` 演示整数过滤、文件流和 record 构造器。

需要**完整 JDK 21 或更高版本**，无需开启预览功能、安装构建工具或下载依赖。源码使用 UTF-8。脚本优先使用 `JAVA_HOME`，未设置时使用 PATH 中的 Java。先在仓库根目录核对版本。

```sh
java -version
javac -version
java tests/RunjSmoke.java
```

两条版本命令都应显示 21 或更高版本。最后一条会真实编译并运行示例项目、验证资源和可执行 JAR，成功后输出 `PASS` 并清理测试目录。

## 五分钟跑通

以下两组命令任选一组。它们使用仓库自带的 `patterns` 作为项目，在该目录中生成 `patterns.jar`。重复打包会替换同名文件。

**Windows PowerShell**

```powershell
Set-Location patterns
..\compile-run-package-java\runj.cmd -c
..\compile-run-package-java\runj.cmd -r --main FilterOutNonInt
..\compile-run-package-java\runj.cmd -p --main foo.bar.Record
..\compile-run-package-java\catmf.cmd patterns.jar
java -jar patterns.jar
Set-Location ..
```

**Linux、macOS 或 Git Bash**

```sh
cd patterns
../compile-run-package-java/runj -c
../compile-run-package-java/runj -r --main FilterOutNonInt
../compile-run-package-java/runj -p --main foo.bar.Record
../compile-run-package-java/catmf patterns.jar
java -jar patterns.jar
cd ..
```

过滤示例输出 `[1, 2, 3]`，清单包含 `Main-Class: foo.bar.Record`，最后输出 `Record[one=A, other=B]`。如果通过 ZIP 下载导致脚本缺少执行位，可在仓库根目录执行 `chmod +x compile-run-package-java/runj compile-run-package-java/catmf`。

## 在自己的项目中使用

把整个 `compile-run-package-java` 目录加入 PATH，保留脚本和两个 Java 源文件的相邻位置。也可直接用脚本的完整路径。从**待编译项目的根目录**执行。Windows 下可把以下命令的 `runj`、`catmf` 写为 `runj.cmd`、`catmf.cmd`。

```text
hello/
├── src/demo/Main.java
├── resources/config/greeting.txt
└── lib/helper.jar                 （可选）
```

将下列内容保存为 `src/demo/Main.java`，并在 `resources/config/greeting.txt` 中写一行问候语。示例不需要额外 JAR。

```java
package demo;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class Main {
    public static void main(String[] args) throws Exception {
        try (var input = Main.class.getResourceAsStream("/config/greeting.txt")) {
            if (input == null) throw new IllegalStateException("Missing greeting.txt");
            System.out.println(new String(input.readAllBytes(), StandardCharsets.UTF_8).strip());
        }
        System.out.println(Arrays.toString(args));
    }
}
```

```sh
runj
runj -r -- "two words" --verbose
runj -p
catmf hello.jar
java -jar hello.jar "two words" --verbose
```

两种运行方式都应打印问候语和 `[two words, --verbose]`。源码或目录名含中文时，请使用能正确显示 UTF-8 的终端。

| 用法 | 行为 |
| --- | --- |
| 无参数、`-c`、`-compile`、`--compile` | 只检查编译，退出时清理临时 class 文件 |
| `-r`、`-run`、`--run` | 重新编译并运行，应用退出码传给调用方 |
| `-p`、`-package`、`--package` | 重新编译并在项目根生成 `<目录名>.jar` |
| `-p -r --main demo.Main -- args...` | 先打包再运行，指定入口并转交应用参数 |
| `-h`、`--help` | 查看用法 |
| `catmf <文件.jar>` | 输出原始清单，保留折行。无清单、路径错误和损坏包会给出不同诊断 |

### 边界和故障排查

- 只对可信的本地项目运行工具。按当前 JDK 的默认语言级别编译，不启用注解处理器，不支持 `module-info.java`。大型项目可继续使用自己的构建系统。
- 扫描项目中的 Java 和 JAR 文件，跳过子目录 `build`、`target`、点号开头的目录和符号链接。子项目已有 `子目录/子目录.jar` 时直接引用该包。项目根自己的输出 JAR 不会被重复引入。
- 根目录的 `resources/` 独立处理，内容直接映射到类路径根。资源中的 `.java`、`.jar` 也原样复制。与编译产物或 `META-INF/MANIFEST.MF` 重名时停止，避免覆盖。
- 入口是顶层类声明的 `public static void main(String[] args)` 或等价的可变参数方法。多个候选需用 `--main 包名.类名` 指定。没有入口可以打库包。运行时若首个参数以 `-` 开头，请先写 `--`。
- 依赖不会嵌入成品。清单使用相对于成品 JAR 的 URI。分发时请保留依赖的相对目录。类路径条目不能含本机类路径分隔符，Windows 为 `;`，Unix 为 `:`。
- 打包先写同目录临时文件，再原子替换目标。若文件被占用、目录不可写或文件系统不支持原子移动，先排除存储问题再重试。并发打包时最后一次成功发布的完整文件生效。
- `runj` 参数错误返回 2，构建失败返回 1，应用的退出码原样返回。`catmf` 参数错误返回 1，读取失败返回 2。遇到 `--source` 无法识别时，检查 JAVA_HOME 是否仍指向旧 JDK。
- 无法启动脚本时，可在项目根用 `java --source 21 /path/to/CompileRunPackage.java -r` 或 `java --source 21 /path/to/CatMf.java hello.jar`，将占位路径替换为实际源文件位置。

## 单独运行示例

从仓库根目录执行。文件流示例需要先准备一个 UTF-8 的 `input.txt`。输出路径若已存在，成功后会被替换。

```sh
java patterns/FilterOutNonInt.java
java patterns/foo/bar/Record.java
java patterns/ReadWriteFileWithStream.java input.txt output.txt
```

- 整数过滤比较 map/filter、flatMap 和 mapMulti。保留有效值的顺序和重复项，跳过 null、空白、格式错误和超出 int 范围的值。
- `foo.bar.Record` 展示紧凑规范构造器中的非空校验，以及无参构造器的委托调用。
- 文件流示例逐行读写 UTF-8 文本，统一为当前平台的换行符，并给每行补终止符。它拒绝同文件和硬链接别名，无效输入不会清空原有输出。无参数时沿用 `file` 和 `to`。

## 开发验证

```sh
java tests/RunjSmoke.java --all
```

全量命令用 `-Xlint:all -Werror` 编译所有工具、示例和测试，覆盖失败清理、文件保护、资源冲突、入口选择、依赖搬迁、并发打包和当前系统启动器。测试只在仓库内的随机临时目录创建夹具。Windows 默认执行 CMD 测试，可额外将 `RUNJ_TEST_SH` 设为 Git Bash 的可执行文件路径。文件系统不允许建立链接时会显示对应的跳过提示。

CI 配置覆盖 Windows、Linux、macOS 和 JDK 21、25。早期故障复现及验收依据见[工程体检记录](docs/engineering-audit.md)。

## 许可证

[MIT](LICENSE)
