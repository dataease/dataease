# 分组、明细小计、总计与空集

> 需要地区小计与总计、跨维组合、HAVING 筛选聚合或识别汇总产生的 NULL 时读。

### GROUP BY、GROUPING SETS、ROLLUP、CUBE、HAVING

GROUP BY region, product 每个键组合一组。ROLLUP(region,product) 生成明细、地区小计和总计；CUBE(region,product) 还生成产品小计。GROUPING SETS 可精确指定分组层级，空元组 () 表示总计。GROUPING(region) 为 1 表示该行由移除地区维度的分组集生成。

```sql
SELECT region, GROUPING(region) AS total_row, SUM(amount) AS total
FROM orders
GROUP BY GROUPING SETS ((region), ())
HAVING SUM(amount) >= 10
```

WHERE 在分组之前过滤行，HAVING 在聚合之后过滤组。分组键本身为 NULL 时 GROUPING 为 0。COUNT(*) 计行，COUNT(amount) 排除空金额。
