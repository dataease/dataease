# 排序、分页与前 N 条

> 使用 LIMIT、OFFSET 按唯一顺序分页、跳过前几行、取第二页或改用游标翻页时读。

{{shared:mysql/pagination}}

{{shared:mysql/keyset}}

只取第二页无需 CTE 或窗口。数量和偏移使用非负整数，预处理语句可用参数标记。下面在 MySQL 8.0 中先计算累计额。

```sql
WITH orders AS (
  SELECT 1 AS id, 10 AS amount UNION ALL SELECT 2, 20
  UNION ALL SELECT 3, 5 UNION ALL SELECT 4, 7
)
SELECT id, SUM(amount) OVER (ORDER BY id ROWS UNBOUNDED PRECEDING) AS running_total
FROM orders ORDER BY id LIMIT 2 OFFSET 2
```

MySQL 8.0 的窗口先计算四行，再截取第二页，得到 `(3,35)`、`(4,42)`。只取本页再求和会改变累计额。

MySQL ASC 把 NULL 放在前面，DESC 放在后面。要让升序的 NULL 排后可用
`ORDER BY amount IS NULL, amount, id`。8.0 不提供 FETCH FIRST、TOP 或 LIMIT WITH TIES。
按业务规则保留并列名次可用内层 RANK 再在外层筛选。
