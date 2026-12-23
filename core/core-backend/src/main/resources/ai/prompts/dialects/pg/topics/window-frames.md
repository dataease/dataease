# 窗口排名、累计与窗口帧

> 按组排名、逐行累计、移动平均，或区分 ROWS 和默认帧时读。

```sql
SELECT id, amount,
       row_number() OVER (ORDER BY amount DESC, id) AS position,
       rank() OVER (ORDER BY amount DESC) AS sales_rank,
       sum(amount) OVER (ORDER BY id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS running
FROM (VALUES (1,20), (2,20), (3,5)) AS sales(id,amount)
ORDER BY id
```

position 为 1、2、3。sales_rank 为 1、1、3。running 为 20、40、45。ROW_NUMBER 返回 bigint。若改为只按 amount DESC 排序且省略帧，前两行都累计到 40。只按该列使用 ROWS 也无法确定并列行谁先累计。PARTITION BY key 为每组重算。窗口计算发生在分组和 HAVING 后面。WINDOW w AS (...) 可复用窗口定义。

{{shared:pg/ranking}}

{{shared:pg/running-total}}

ROWS 按实际行，GROUPS 按相同排序键的同伴组，RANGE 按排序值界定。带距离的 RANGE 要求单个排序键和兼容的偏移类型。边界可用 UNBOUNDED PRECEDING、n PRECEDING、CURRENT ROW、n FOLLOWING、UNBOUNDED FOLLOWING。EXCLUDE CURRENT ROW / GROUP / TIES / NO OTHERS 控制排除行。带 ORDER BY 的默认帧截止当前同伴组末行。取整个分区最后值用 `last_value(x) OVER (PARTITION BY k ORDER BY id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING)`。

{{shared:pg/lag-lead}}
