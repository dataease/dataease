# GaussDB 窗口分组、跨年累计与日期截断

> 计算累计金额、部门排名、跨年自然月或按行筛选窗口结果时读。

先按年月聚合，再在外层对月总额开窗，可以区分 2024 年和 2025 年的一月。以下样本的月合计为 10、25，累计为 10、35。

```sql
WITH orders(sold, amount) AS (
  VALUES (TIMESTAMP '2024-01-07', 10), (TIMESTAMP '2025-01-07', 25)
), monthly AS (
  SELECT DATE_TRUNC('month', sold) AS period, SUM(amount) AS total
  FROM orders GROUP BY DATE_TRUNC('month', sold)
)
SELECT period, total,
       SUM(total) OVER (ORDER BY period ROWS UNBOUNDED PRECEDING) AS running
FROM monthly ORDER BY period
```

有并列值时，`RANK` 会跳号，`DENSE_RANK` 连续排名。每组只选一条用 `ROW_NUMBER() OVER (PARTITION BY shop_id ORDER BY sold DESC, order_id DESC)`，然后在外层筛选等于 1。窗口 ORDER BY 写字段名，单写数字会被当作常量。时间戳带时区时先确定报表时区，再确定自然月边界。

[时间/日期函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) · [窗口函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2046.html) · [窗口函数查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1709.html)
