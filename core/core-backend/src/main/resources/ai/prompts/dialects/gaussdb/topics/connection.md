# GaussDB 集中式版本、兼容模式与公式入口

> 核对 DE 生成 SQL 使用的方言，或排查实例的兼容函数及返回类型差异时读。

DE 的 GaussDB 连接使用华为 JDBC 驱动，Provider 始终按 PostgreSQL 方言生成 SQL。实例兼容模式会影响数据库接受的函数和返回类型。诊断这类差异时可查询部署形态及模式。

```sql
SELECT version() AS engine_version, gs_deployment() AS deployment,
       current_setting('sql_compatibility') AS compatibility
```

在 A、B 等模式下也使用相同的生成规则。若某个表达式失败，按该实例的版本、函数签名和实际报错调整 PostgreSQL 写法。

SQL 助手的窗口、CTE 和表函数示例需要整个 SELECT。计算字段使用计算字段工具给出的字段引用和支持的公式，先用实际字段校验。切到跨源画布时查询执行方言为 Apache Calcite。

[会话信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2051.html) · [配置设置函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0382.html)
