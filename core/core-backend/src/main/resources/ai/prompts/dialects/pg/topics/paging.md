# 排序、分页与分组取首行

> 用 LIMIT / OFFSET 稳定分页取第二页、用 FETCH WITH TIES 保留边界并列行、游标式翻页或用 DISTINCT ON 取每组首行时读。

{{shared:pg/pagination}}

`ORDER BY expr [ASC | DESC] [NULLS FIRST | LAST]` 可以组合多个排序键，也可用输出列名、列序号或 `USING operator`。升序默认空值靠后，降序默认靠前。

```sql
SELECT seq, amount
FROM (VALUES (8, 30), (9, 30), (10, 20)) AS sales(seq, amount)
ORDER BY amount DESC, seq ASC OFFSET 1 ROW FETCH NEXT 1 ROW ONLY
```

结果是 `(9, 30)`。等价尾部为 `LIMIT 1 OFFSET 1`。LIMIT ALL 不限制行数。大 OFFSET 仍要处理跳过的行。跨页时可记住末行排序值。对于不可空的降序二元键 `(booked_at,id)`，下一页用 `WHERE (booked_at,id) < (last_time,last_id) ORDER BY booked_at DESC,id DESC LIMIT 20`。

PostgreSQL 13 起支持 `ORDER BY amount DESC FETCH FIRST 1 ROW WITH TIES`。
上例只按金额排序时会取回两条金额 30 的记录。WITH TIES 比较全部排序键。版本未知时可用以下排名写法。

{{shared:pg/rank-ties}}

{{shared:pg/distinct-on}}
