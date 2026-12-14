# JDBC 连接参数 autoDeserialize 回归

数据源与引擎的编辑接口会先把存储配置反序列化成类型化 Bean，再序列化回表单表示；序列化会调用
`Mysql#getJdbc()`，因此 JDBC 安全策略对连接参数的处理直接决定编辑接口是否可用。
本回归固定 #20272 的问题：MySQL 用 JDBC 连接方式保存 `autoDeserialize=false` 后，编辑页
提示「操作失败，请联系管理员。」。

## 执行

已有 Maven 依赖及编译产物就绪后，在仓库根目录执行：

```sh
mvn -o -f core/core-backend/pom.xml dependency:build-classpath -Dmdep.outputFile=/private/tmp/jdbc-autodeserialize-classpath.txt -DincludeScope=test -q
python3 tests/jdbc-autodeserialize/run.py --classpath-file /private/tmp/jdbc-autodeserialize-classpath.txt
```

脚本直接编译当前生产源码（`JdbcUrlSecurityPolicy`、`Mysql`）与回归类，不启动应用、不访问数据库、
不改写 `target`。

覆盖策略只放行显式关闭的 `autoDeserialize`（含参数名大小写、`extraParams` 写法与空串），
拒绝开启、无值、非布尔值、重复键后置为真、编码后重复键；并验证带 `autoDeserialize=false` 的配置
可以被序列化成编辑表示（保留 `jdbc`、`urlType` 属性），而开启该参数的配置仍序列化失败。

序列化失败的那条断言会在标准输出打印 `JsonUtil` 记录的异常栈，这是被测行为本身，不影响
末尾的 `PASS:` 汇总。

## 边界

只验证策略与编辑表示的序列化，不启动应用、不连接真实数据库，也不覆盖前端表单渲染；发布前仍须在
隔离环境实际走一遍数据源与引擎的编辑保存流程。
