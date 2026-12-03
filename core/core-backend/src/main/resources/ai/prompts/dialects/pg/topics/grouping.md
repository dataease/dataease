# 分组、聚合过滤与有序集合

> 计算小计、总计、百分位、条件聚合、聚合排序或 GROUPING 掩码时读。

{{shared:pg/grouping}}

SELECT 中的非聚合列应属于分组键，或满足 PostgreSQL 可识别的函数依赖。GROUP BY DISTINCT 可去重重复的分组集合。GROUPING(a,b) 用位标志识别被汇总掉的列，最右参数占最低位。

```sql
SELECT region, grouping(region) AS total, sum(qty) FILTER (WHERE qty > 1) AS bulk
FROM (VALUES ('华东',2),('华东',1),('华南',4)) AS t(region,qty)
GROUP BY ROLLUP(region) ORDER BY total,region
```

地区小计为 2、4，总计为 6。

{{shared:pg/counts}}

大多数普通聚合在零个输入时返回 NULL。普通聚合加 OVER 可成为窗口聚合。

{{shared:pg/string-agg}}

使用 DISTINCT 时，聚合内排序表达式须满足对应限制。

{{shared:pg/percentiles}}
