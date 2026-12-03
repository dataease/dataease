# GaussDB 集中式版本、兼容模式与公式入口

> 查询兼容模式、sql_compatibility 或部署版本，或排查同一表达式在不同模式下结果不同时读。

GaussDB 单源通过华为 JDBC 驱动连接。
DataEase 的 Provider、SQL 助手和计算字段助手均按 PostgreSQL 方言生成数据库表达式。
已知实例为 A、B 等兼容模式时仍按这条规则起草。具体函数能否执行及其返回类型取决于 GaussDB 版本、兼容模式和参数。下面的诊断查询用于核对集中式实例。

```sql
SELECT version() AS engine_version, gs_deployment() AS deployment,
       current_setting('sql_compatibility') AS compatibility
```

模式未知时，常规筛选可直接按 PostgreSQL 起草。表达式报错时先核对参数、签名，并尝试等价的 PostgreSQL 写法。只有 PostgreSQL 写法无法解决当前问题时，再核实实际版本及模式，按该模式的函数条件起草。

SQL 助手的窗口、CTE 和表函数示例需要整个 SELECT。计算字段使用计算字段工具给出的字段引用和支持的公式，先用实际字段校验。切到跨源画布时查询执行方言为 Apache Calcite。
