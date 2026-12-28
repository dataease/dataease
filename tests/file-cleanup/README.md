# 文件清理回归

在支持符号链接及 POSIX 权限的系统上使用 Java 21。先编译主仓 SDK 和核心后端，按 tests/excel-file-access/README.md 生成核心依赖清单。分别启动独立 JVM，避免测试用的路径配置和 FTP 协议处理器影响其他测试。

```sh
out=$(mktemp -d)
repo="$HOME/.m2/repository"
agent="$repo/org/mockito/mockito-core/5.17.0/mockito-core-5.17.0.jar"
cp="core/core-backend/target/classes:sdk/common/target/classes:sdk/api/api-base/target/classes:$(cat /tmp/excel-file-access-classpath):$agent"
cp="$cp:$repo/net/bytebuddy/byte-buddy/1.17.8/byte-buddy-1.17.8.jar:$repo/net/bytebuddy/byte-buddy-agent/1.17.8/byte-buddy-agent-1.17.8.jar:$repo/org/objenesis/objenesis/3.3/objenesis-3.3.jar"
javac -proc:none -cp "$cp" -d "$out" tests/file-cleanup/*.java
java -javaagent:"$agent" -cp "$out:$cp" StreamRegression
java -javaagent:"$agent" -cp "$out:$cp" CleanupRegression
java -javaagent:"$agent" -cp "$out:$cp" RemoteCleanupRegression
```

- StreamRegression 检查 UTF-8 读取、递归复制与覆盖，以及读取中断、目标打开失败和写入中断后的资源关闭及异常处理。
- CleanupRegression 在临时目录内检查普通文件、相邻目录、符号链接、字体权限、重复清理及旧 SDK 兼容。只读目录用例需以普通用户运行。
- RemoteCleanupRegression 使用本机随机端口 HTTP 服务、模拟 FTP 数据流和 SMB 下载结果。验证预览与保留快照、状态检查、批量读取、解析失败和传输中断后的清理。
