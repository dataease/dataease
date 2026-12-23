# Impala 内外连接、半连接与反连接

> 按键合并两表、保留无匹配的订单、判断存在或排除已匹配记录时读。

`INNER JOIN ... ON predicate` 保留匹配对，`LEFT / RIGHT / FULL OUTER JOIN` 为无匹配的一侧补 NULL，`CROSS JOIN` 返回笛卡尔积。等名列可用 `USING (customer_id)`。外连接需要保留缺失匹配时，把对非保留侧的过滤写在 ON 内。多个同名键匹配会放大事实行，汇总金额前先明确每个键的粒度。

`LEFT SEMI JOIN` 为左行测试有无匹配，`LEFT ANTI JOIN` 保留无匹配的左行。投影只引用保留侧。`RIGHT SEMI JOIN` 和 `RIGHT ANTI JOIN` 对调两侧角色。`STRAIGHT_JOIN` 跟在 SELECT 之后控制当前查询块连接顺序，`/* +BROADCAST */` 和 `/* +SHUFFLE */` 是连接分发提示，谨慎依查询计划使用。

```sql
SELECT o.id FROM (VALUES (1 AS id), (2), (3)) AS o
LEFT ANTI JOIN (VALUES (1 AS id), (3), (3)) AS paid ON o.id = paid.id
```

预期只返回 2。右侧重复的 3 不改变存在性。
