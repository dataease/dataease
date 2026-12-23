`WITH [RECURSIVE] name [(cols)] AS (query), ... SELECT ...` 将关系限定在一条语句中，后一个 CTE
可引用较早的 CTE。递归项引用自己，显式写终止条件。列类型由非递归种子确定，增长的字符串应在种子中 CAST 到足够长度。

```sql
WITH RECURSIVE seq(n) AS (
  SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 3
)
SELECT n FROM seq ORDER BY n
```

返回 1、2、3。UNION DISTINCT 依据整行去重，路径或深度列发生变化时仍须主动终止。
