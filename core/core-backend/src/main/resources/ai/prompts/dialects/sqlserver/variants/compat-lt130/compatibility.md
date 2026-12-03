# SQL Server 当前数据库兼容级别低于 130

> 确认 OPENJSON、STRING_SPLIT、GENERATE_SERIES、WINDOW 的可用性，或需要兼容查询时读。

当前库不能使用 OPENJSON、STRING_SPLIT、GENERATE_SERIES 或命名 WINDOW 子句。已知少量固定值时，可以用 UNION ALL 构造行集。下面返回 2、4、6。

```sql
SELECT TOP 3 s.value
FROM (SELECT 2 AS value UNION ALL SELECT 4 UNION ALL SELECT 6) AS s
ORDER BY s.value
```

要生成较长序列，可使用有权读取的数字表。JSON 或分隔文本应先确认是否已有规范化明细表。服务端主版本仍需独立核对，不能从本库的较低兼容级别推断服务器年代。计算字段使用已绑定列上的逐行标量表达式。
