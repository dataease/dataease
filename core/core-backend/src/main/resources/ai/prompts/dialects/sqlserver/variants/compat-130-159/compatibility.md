# SQL Server 当前数据库兼容级别 130 到 159

> 在当前库使用 OPENJSON 或 STRING_SPLIT，或判断数列函数及 WINDOW 子句能否使用时读。

OPENJSON 与 STRING_SPLIT 在 SQL Server 2016 起、数据库兼容级别至少 130 时可用。下例把 JSON 数组展开为两行整数 4、7。

```sql
SELECT j.qty FROM OPENJSON(N'[{"qty":4},{"qty":7}]')
WITH (qty int '$.qty') AS j ORDER BY j.qty OFFSET 0 ROWS
```

本库级别尚不能使用 GENERATE_SERIES 或命名 WINDOW。短序列使用 UNION ALL，窗口直接写在各表达式的 OVER 子句中。STRING_SPLIT 的两参数形式只提供 value，输出顺序无保证。计算字段需要标量，展开行集放在 SQL 查询的 FROM 中。
