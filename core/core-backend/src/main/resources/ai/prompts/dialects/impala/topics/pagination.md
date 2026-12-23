# Impala 排序、空值顺序与稳定分页

> 需要取第二页、按唯一键稳定排序，或判断嵌套查询的 ORDER BY、LIMIT、OFFSET 是否生效时读。

`ORDER BY key [ASC | DESC] [NULLS FIRST | NULLS LAST]` 可组合多个排序键。排序值并列时，追加唯一列打破平局。`LIMIT n OFFSET k` 先跳过 k 行再取至多 n 行，两个值均为非负整数常量表达式。OFFSET 需要 ORDER BY。根查询允许排序后只写 OFFSET，嵌套查询的 OFFSET 还需要 LIMIT。只有最外层排序确定交付顺序。

```sql
SELECT id FROM (VALUES (4 AS id), (2), (1), (3)) AS orders
ORDER BY id LIMIT 2 OFFSET 2
```

预期依次为 3、4。大量跳页仍需计算前面的排序项。连续浏览时可以在 WHERE 中用上一页最后一个排序键及其唯一键筛选后再取 LIMIT。
