# 数据源/引擎读取接口的配置格式化兜底回归

读取数据源与引擎时，服务端会先把存储配置反序列化成类型化 Bean，再序列化回表单表示，序列化过程会触达
`Mysql#getJdbc()` 等计算型 getter，从而进入 `JdbcUrlSecurityPolicy#validate`。升级前保存的配置可能带着
当前策略拒绝的连接参数（例如 `allowLoadLocalInfile=true`、`maxAllowedPacket=0`、`allowMultiQueries=true`），
此时 `JsonUtil#toJSONString` 记录日志并返回 `null`，调用方对 `null` 调用 `toString()` 抛
`NullPointerException`，最终变成「操作失败，请联系管理员。」。

本回归固定这次的兜底行为：格式化失败时返回存储原文，读取接口继续返回一份完整配置，而不是整体失败。
策略本身没有放宽——被拒绝的参数依旧无法通过 `JdbcUrlSecurityPolicy#validate`，也无法用于建立连接。

## 执行

已有 Maven 依赖及编译产物就绪后，在仓库根目录执行：

```sh
mvn -o -f core/core-backend/pom.xml dependency:build-classpath -Dmdep.outputFile=/private/tmp/readable-edit-classpath.txt -DincludeScope=test -q
python3 tests/readable-edit-configuration/run.py --classpath-file /private/tmp/readable-edit-classpath.txt
```

脚本直接编译当前生产源码（`JsonUtil`、`Mysql`）与回归类，不启动应用、不访问数据库、不改写 `target`。
覆盖的场景：被拒参数仍导致序列化失败、兜底返回存储原文、通过校验的配置仍正常重新格式化并保留 `jdbc` 属性。

## 未覆盖

- 端点级验证（`GET /datasource/get/{id}`、`GET /datasource/getHidePwById/{id}`、引擎编辑）需要完整应用与存储配置，
  本回归不启动 Spring 上下文。
- `CalciteProvider#hidePW` 的同类 `toString()` 站点没有改动：那里格式化失败会退回未脱敏配置，
  宁可报错也不能漏密码，属于需要单独设计的行为。
