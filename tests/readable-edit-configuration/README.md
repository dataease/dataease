# 数据源/引擎配置序列化与安全校验解耦回归

`Configuration#getJdbc()` 通过 `@JsonIgnore` 与 JSON 序列化解耦，读取/脱敏接口保留历史 `jdbc` 等配置用于编辑修复与凭据恢复，保存/校验/建连路径继续严格执行 `JdbcUrlSecurityPolicy`（`ClickHouse` 通过 `validateJdbc()` 避免落盘临时证书）。

## 执行

在依赖与编译产物就绪后执行：

```sh
mvn -o -f core/core-backend/pom.xml dependency:build-classpath -Dmdep.outputFile=/tmp/de-cp.txt -DincludeScope=test -q
python3 tests/readable-edit-configuration/run.py --classpath-file /tmp/de-cp.txt
```

`run.py` 使用 `sdk/**/target/classes` 与已编译的 `core/core-backend/target/classes`（及 `generated-sources/java`、Lombok），编译本次变更的数据源安全/服务类与 `Regression.java` 后运行全部回归断言（不启动 Spring/DB）。
