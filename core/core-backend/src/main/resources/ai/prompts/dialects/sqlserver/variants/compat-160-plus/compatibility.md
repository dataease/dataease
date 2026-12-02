# SQL Server 当前数据库兼容级别 160 及以上

> 在当前库使用 GENERATE_SERIES、命名 WINDOW、OPENJSON 或 STRING_SPLIT 时读。

在 SQL Server 2022 起或支持相应功能的 Azure SQL 上，当前库级别已满足 GENERATE_SERIES 与命名 WINDOW 的 160 门槛。例如下列数列返回 2、4、6。

```sql
SELECT value
FROM GENERATE_SERIES(2, 6, 2)
ORDER BY value OFFSET 0 ROWS
```

DE 预览会把查询放入派生表。示例中的 OFFSET 0 ROWS 让同一查询块能保留 ORDER BY 并取全部行。

OPENJSON 及 STRING_SPLIT 也满足 130 门槛。SQL Server 2022 起可使用 TRIM 的 LEADING、TRAILING、BOTH 或 LTRIM/RTRIM 的第二参数。按行计算的标量表达式可用于计算字段；生成多行的函数放在 SQL 查询的 FROM 中。
