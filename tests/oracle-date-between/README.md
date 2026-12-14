# Oracle date 范围过滤回归（issue #20053）

仪表板的过滤组件对单源 Oracle 的 `date` 字段做 between 过滤时，会先把两端时间戳截断成 `yyyy-MM-dd`，再把结束值硬拼成 `" 23:59:59"`。Oracle 的 `DATE` 本身存时分秒，因此用户设置的起始时刻被丢弃，范围最少一天，无法精细查询。

`ExtWhere2Str` 现在只在「字段类型为 date 且不是单源 Oracle」时按天补齐；单源 Oracle 落回全格式 `yyyy-MM-dd HH:mm:ss`。跨源（Calcite）与 Oracle 的其他字段类型走原分支，未改动。

## 定向回归

使用 Java 21，先安装父 POM 与 SDK，再编译后端并生成依赖清单（`core/core-frontend/dist` 只需存在，内容不参与本测试）：

```sh
mvn -B -N install -DskipTests
mvn -B install -DskipTests -Dmaven.javadoc.skip=true
mkdir -p core/core-frontend/dist
mvn -B -f core/core-backend/pom.xml compile -Pstandalone -Dmaven.test.skip=true
mvn -B -f core/core-backend/pom.xml dependency:build-classpath -Pstandalone \
    -Dmdep.outputFile=oracle-date-classpath.txt
```

然后编译并运行本目录的独立回归（Windows 上 classpath 分隔符为 `;`）：

```sh
cp="core/core-backend/target/classes;sdk/common/target/classes;$(cat oracle-date-classpath.txt)"
mkdir -p /tmp/oracle-date-test
javac -proc:none -encoding UTF-8 -cp "$cp" -d /tmp/oracle-date-test tests/oracle-date-between/Regression.java
java -cp "/tmp/oracle-date-test;$cp" Regression
```

4 个场景直接调用 `ExtWhere2Str.extWhere2sqlOjb`，断言生成的条件片段：单源 Oracle 保留 `08:30:00`/`18:45:00`；MySQL 仍为整日；跨源仍走 `UNIX_TIMESTAMP`；Oracle 的 `timestamp` 字段不变。

## 未覆盖

真实 Oracle 实例上的查询结果、其他方言（DM/Kingbase/PostgreSQL/SQL Server）的同类行为、以及前端过滤组件的端到端交互未在本地执行。
