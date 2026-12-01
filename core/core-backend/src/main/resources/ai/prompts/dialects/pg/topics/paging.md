# 排序、分页与分组取首行

> 需要稳定分页、LIMIT / OFFSET、FETCH WITH TIES、游标式翻页或 DISTINCT ON 时读。

`ORDER BY expr [ASC | DESC] [NULLS FIRST | LAST]` 可以组合多个排序键，也可用输出列名、列序号或 `USING operator`。升序默认空值靠后，降序默认靠前。分页用唯一键打破并列，否则相同输入可能在两次请求间换页。

```sql
SELECT seq, amount
FROM (VALUES (8, 30), (9, 30), (10, 20)) AS sales(seq, amount)
ORDER BY amount DESC, seq ASC OFFSET 1 ROW FETCH NEXT 1 ROW ONLY
```

结果是 `(9, 30)`。等价尾部为 `LIMIT 1 OFFSET 1`。只按 `amount DESC FETCH FIRST 1 ROW WITH TIES` 取两条金额 30 的行。WITH TIES 需要 ORDER BY，比较全部排序键。LIMIT ALL 不限制行数。大 OFFSET 仍要处理跳过的行。跨页时可记住末行排序值。对于不可空的降序二元键 `(booked_at,id)`，下一页用 `WHERE (booked_at,id) < (last_time,last_id) ORDER BY booked_at DESC,id DESC LIMIT 20`。

取各客户最新订单用 `SELECT DISTINCT ON (customer) customer,id FROM orders ORDER BY customer,booked_at DESC NULLS LAST,id DESC`。DISTINCT ON 的表达式须与最左边的排序项匹配。另可在子查询内用 ROW_NUMBER() 编号，外层筛选序号。

PostgreSQL 17.12，2026-12-01 核对。[排序和分页](https://www.postgresql.org/docs/17/sql-select.html) · [LIMIT 与 OFFSET](https://www.postgresql.org/docs/17/queries-limit.html)
