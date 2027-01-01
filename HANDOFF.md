# crazy 3/3 DONE
<!-- codex-relay-guard: ef54cdc8-18b0-4048-8fc3-f1f33757e532 -->
<!-- guard-check: passed -->

## 当前进度

按用户最新指示，阶段 2 和 3 在本窗口连续完成。基线为 `master` 的 `d8b70d2`。已完成体检、核心改造、启动器适配、示例修复、全量回归、文档和 CI 配置。改动留在本地工作区，未提交、推送或发布。没有需要接力实施的事项。

## 已改文件

- `compile-run-package-java/CompileRunPackage.java` 吸收原 `Base.java` 的职责，移除该旧文件。JDK 21 可直接单源启动。统一参数解析、扫描、编译、入口选择、资源处理、子进程、清理和原子打包。
- `compile-run-package-java/CatMf.java`、`runj`、`runj.cmd`、`catmf`、`catmf.cmd` 提供共用 Java 实现及 POSIX、Windows 两套入口。
- `patterns/FilterOutNonInt.java`、`patterns/ReadWriteFileWithStream.java` 增加可测接口和文件保护。`patterns/Record.java` 迁到 `patterns/foo/bar/Record.java`，包名保持不变。
- `tests/RunjSmoke.java` 和 `tests/Regression.java` 提供严格编译、冒烟和端到端回归。`.github/workflows/verify.yml` 配置三个系统与两种 JDK 的 CI 矩阵。
- `.gitattributes`、`.gitignore`、`README.md`、`docs/engineering-audit.md`、`HANDOFF.md` 分别记录换行、产物范围、运行说明、基线问题和验收结果。

## 验证结果

- Windows 11 本机，默认 JDK 8 未改变。验证进程分别选用 JDK 21.0.13.1 和 OpenJDK 23.0.2。所有测试在仓库内创建隔离夹具并自动回收。
- 阶段 2 的 `agy_fast.run_checks` 四项通过。两种 JDK 的冒烟测试、Windows CMD 和 Git Bash 运行示例均成功。
- 阶段 3 的 `agy_fast.run_checks` 在两个 JDK 上执行 `java tests/RunjSmoke.java --all` 和 `git diff --check`，三项均退出 0。涵盖严格编译、文件安全、参数、失败清理、依赖搬迁、并发发布、启动器和示例。系统不允许创建符号链接，对应测试明确跳过。硬链接已实测通过。
- 另在临时目录完整试跑两套 README 上手命令和文中 Java 样例。实测 Windows 目录联接未将外部文件打包，只读文本、只读 JAR 和无效 UTF-8 失败均保留已有内容。工作区复核未发现残留构建产物或相关后台任务。
- Linux、macOS 和 JDK 25 尚无实机或远程 CI 结果，不能视为已通过。

## 下一步清单

1. 本地交付完成。需要复核时，选择完整 JDK 21 或更高版本，在仓库根执行 `java tests/RunjSmoke.java --all`。Windows 可设置 `RUNJ_TEST_SH` 额外覆盖 Git Bash。
2. 后续若推送到 GitHub，查看 CI 的六项矩阵结果，尤其是 Unix 符号链接和 JDK 25。当前未执行远程操作。
