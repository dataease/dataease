# GaussDB DISTINCT ON、分组集合、抽样与递归 CTE

> 每个客户取最新一单、计算分级小计、抽样或展开层级时读。

DISTINCT ON 为每组保留排序后的第一行。让去重键与 ORDER BY 的起始项一致，再按时间和唯一订单号排序，保证并列时的选择稳定。

```sql
SELECT DISTINCT ON (customer_id) customer_id, order_id, sold_at
FROM orders
ORDER BY customer_id, sold_at DESC NULLS LAST, order_id DESC
```

用 `GROUP BY GROUPING SETS ((shop, channel), (shop), ())` 一次得到门店渠道明细、门店小计和总计。ROLLUP 按顺序逐层去掉右侧键，CUBE 生成全部键组合。需要稳定输出顺序时在结果上另写 ORDER BY。

`WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM seq WHERE n<3) SELECT n FROM seq ORDER BY n` 依次得到 1、2、3。多个 CTE 只在 WITH 后写一次 RECURSIVE。MATERIALIZED 或 NOT MATERIALIZED 约束中间结果的物化策略。需要重用窗口定义可用 WINDOW；使用 TABLESAMPLE 或 REPEATABLE 抽样时记录所用方法、比例及种子。

[SELECT 语法](https://support.huaweicloud.com/intl/zh-cn/centralized-devg-v8-gaussdb/gaussdb-42-0681.html)
