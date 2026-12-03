# 排序、分页与分组取首行

> 用 LIMIT / OFFSET 稳定分页取第二页、用 FETCH WITH TIES 保留边界并列行、游标式翻页或用 DISTINCT ON 取每组首行时读。

`ORDER BY expr [ASC | DESC] [NULLS FIRST | LAST]` 可以组合多个排序键，也可用输出列名、列序号或 `USING operator`。升序默认空值靠后，降序默认靠前。分页用唯一键打破并列，否则相同输入可能在两次请求间换页。

```sql
SELECT seq, amount
FROM (VALUES (8, 30), (9, 30), (10, 20)) AS sales(seq, amount)
ORDER BY amount DESC, seq ASC OFFSET 1 ROW FETCH NEXT 1 ROW ONLY
```

结果是 `(9, 30)`。等价尾部为 `LIMIT 1 OFFSET 1`。四笔订单编号为 1 到 4 时，`ORDER BY order_id LIMIT 2 OFFSET 2` 返回 3、4。LIMIT ALL 不限制行数。大 OFFSET 仍要处理跳过的行。跨页时可记住末行排序值。对于不可空的降序二元键 `(booked_at,id)`，下一页用 `WHERE (booked_at,id) < (last_time,last_id) ORDER BY booked_at DESC,id DESC LIMIT 20`。

PostgreSQL 13 起支持 `ORDER BY amount DESC FETCH FIRST 1 ROW WITH TIES`。
上例只按金额排序时会取回两条金额 30 的记录。WITH TIES 比较全部排序键，加入唯一键会拆开金额并列。版本未知且需保留前 N 行边界的并列时，
在子查询中按金额计算 `RANK() OVER (ORDER BY amount DESC) AS place`，再在外层筛选 `place <= N`。

取各客户最新订单用 `SELECT DISTINCT ON (customer) customer,id FROM orders ORDER BY customer,booked_at DESC NULLS LAST,id DESC`。DISTINCT ON 的表达式须与最左边的排序项匹配。另可在子查询内用 ROW_NUMBER() 编号，外层筛选序号。

排序和分页作用于整个数据集 SQL。计算字段编辑器按字段清单绑定画布字段，按支持的公式计算字段值。
