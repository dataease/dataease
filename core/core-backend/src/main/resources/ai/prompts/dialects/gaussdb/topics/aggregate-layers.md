# GaussDB 两层聚合与 NULL 计数

> 计算分组均值、各门店汇总后的均值、筛选分组或区分零行时读。

明确写成两个查询层次可看清中间结果。金额 7、5 同属门店 A，门店 B 的金额是 18。先按门店分组得到 12、18，再求平均得到 15。

```sql
WITH sales(shop, amount) AS (VALUES ('A',7), ('A',5), ('B',18))
SELECT AVG(shop_total) FROM (
  SELECT shop, SUM(amount) AS shop_total FROM sales GROUP BY shop
) grouped
```

优先使用上面的两层查询。若等价的 PG 写法仍无法解决问题，且版本和模式支持，可考虑集中式的一次嵌套。该写法要求在含 GROUP BY 的 SELECT 列表中使用支持的聚集函数，其他输出项应为嵌套聚集或常量。若还要展示每个门店一行，在外层使用 AVG(shop_total) OVER ()；此时每行仍代表一家门店。

{{shared:pg/counts}}

两个查询层次写在原生 SQL 中。
