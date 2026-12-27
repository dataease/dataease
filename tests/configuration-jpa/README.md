# 配置存储 JPA 回归

使用 Java 21、当前 SDK 和已编译的后端。将后端运行依赖及 H2 驱动加入环境变量 `DE_TEST_CP`，在主仓根目录执行以下命令。

```sh
out=$(mktemp -d)
cp="core/core-backend/target/classes:sdk/common/target/classes:$DE_TEST_CP"
javac -proc:none -cp "$cp" -d "$out" tests/configuration-jpa/StorageJpaRegression.java
java -cp "$out:$cp" StorageJpaRegression
```

测试仅使用临时实例密钥和内存 H2 库。覆盖数据源与引擎实体、历史格式与新格式混读、只读及局部更新不重写配置列、实体更新重写、异常格式拒绝，以及 Excel 本地和远程配置解析。测试不连接远程 Excel 服务。
