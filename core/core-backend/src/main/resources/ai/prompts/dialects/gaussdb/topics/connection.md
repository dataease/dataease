# GaussDB 集中式版本、兼容模式与公式入口

> 查询兼容模式、sql_compatibility 或部署版本，或排查同一表达式在不同模式下结果不同时读。

GaussDB 单源通过华为 JDBC 驱动连接，DataEase Provider 按 PostgreSQL 方言生成表达式。

{{shared:pg/postgresql-first}}

A、B 等模式会影响函数能否执行及其返回类型，具体取决于 GaussDB 版本和参数。模式未知时可直接按上述规则起草常规筛选。需要确认模式限定的专用写法时，可用下面的诊断查询核对集中式实例。

```sql
SELECT version() AS engine_version, gs_deployment() AS deployment,
       current_setting('sql_compatibility') AS compatibility
```

SQL 助手的窗口、CTE 和表函数示例需要整个 SELECT。计算字段使用计算字段工具给出的字段引用和支持的公式，先用实际字段校验。切到跨源画布时查询执行方言为 Apache Calcite。
