# GaussDB 集中式版本、兼容模式与公式入口

> 出现兼容函数不可用、返回类型不同或需要区分单源与跨源执行引擎时读。

DataEase 直接连接类型为 `gaussdb`，使用华为 GaussDB JDBC 驱动。核对服务端版本、部署形态以及当前数据库的兼容设置后，再采用集中式 V2.0-8.x 手册的签名。需要分布式版或单独的 M 兼容手册时，先匹配实例对应版本。

```sql
SELECT version() AS engine_version, gs_deployment() AS deployment,
       current_setting('sql_compatibility') AS compatibility
```

当返回的模式为 B 时，还需对照 `b_format_version` 和 `b_format_dev_version`。例如当前日期时间的返回类型可随 5.7/s1 改变。A 模式的日期类函数还受 `a_format_date_timestamp` 影响。

SQL 助手的窗口、CTE 和表函数示例需要整个 SELECT。计算字段使用计算字段工具给出的字段引用和支持的公式，先用实际字段校验。切到跨源画布时查询执行方言为 Apache Calcite。

[会话信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2051.html) · [配置设置函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0382.html)
