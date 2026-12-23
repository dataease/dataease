# Impala 窗口、并列名次与累计额

> 按组排名、比较前后行、计算滑动或累计汇总，以及在产生窗口结果后筛选排名时读。

`function(...) OVER ([PARTITION BY keys] [ORDER BY sort_keys] [ROWS | RANGE ...])` 在行上生成列。窗口不改变行数。按组排名用 `RANK / DENSE_RANK / ROW_NUMBER`。前两者根据排序键处理并列。只保留每组第一条时，在内层 SELECT 计算 ROW_NUMBER，外层 WHERE 再筛 rn = 1。LAG 和 LEAD 用 ORDER BY 定义相邻顺序，不接窗框。

`ROWS BETWEEN 2 PRECEDING AND CURRENT ROW` 按物理行移动，`ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW` 从分区首行累加。聚合窗口带 ORDER BY 省略窗框时，默认 RANGE 从分区起点到当前同值组，可能一次计入多笔同分订单。RANGE 支持无界到当前、当前到无界或双无界，数值偏移用 ROWS。取整个分区的末值时指定 `ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING`。

```sql
SELECT id, SUM(amount) OVER (ORDER BY id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS running_total
FROM (VALUES (2 AS id, 15 AS amount), (1, 10), (3, 5)) AS t
ORDER BY id LIMIT 2 OFFSET 1
```

按 id 先累计、再分页，预期 (2,25)、(3,30)。窗口中的 ORDER BY 和最终展示的 ORDER BY 分别定义计算顺序和输出顺序。
