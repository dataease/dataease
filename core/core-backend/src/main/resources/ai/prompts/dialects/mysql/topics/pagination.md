# 排序、分页与前 N 条

> 使用 LIMIT、OFFSET 按唯一顺序分页、跳过前几行、取第二页或改用游标翻页时读。

`ORDER BY expr [ASC|DESC], ... LIMIT count OFFSET skip` 与 `LIMIT skip, count` 等价。
偏移从 0 开始。`LIMIT 2 OFFSET 2` 给出第三、四行，末页可少于两行。数量和偏移使用非负整数，预处理语句可用参数标记。没有 ORDER BY
的返回顺序没有保证。排序值相同的行，应再用唯一键确定先后。

```sql
WITH orders AS (
  SELECT 1 AS id, 10 AS amount UNION ALL SELECT 2, 20
  UNION ALL SELECT 3, 5 UNION ALL SELECT 4, 7
)
SELECT id, SUM(amount) OVER (ORDER BY id ROWS UNBOUNDED PRECEDING) AS running_total
FROM orders ORDER BY id LIMIT 2 OFFSET 2
```

MySQL 8.0 的窗口先计算四行，再截取第二页，得到 `(3,35)`、`(4,42)`。只取本页再求和会改变累计额。
若只问订单 3、4，直接按唯一订单号排序并使用 LIMIT 即可，版本未知时也无需采用 CTE 或窗口。分页在 SQL 编辑器中使用。

翻到已知位置后可用 `WHERE (day,id) > ('2025-01-01',12) ORDER BY day,id LIMIT 20`。列需非空、
排序方向与比较方向一致。混合升降序时拆开各键的比较条件。MySQL ASC 把 NULL 放在前面，DESC 放在后面。要让升序的 NULL 排后可用
`ORDER BY amount IS NULL, amount, id`。8.0 不提供 FETCH FIRST、TOP 或 LIMIT WITH TIES。
按业务规则保留并列名次可用内层 RANK 再在外层筛选。
