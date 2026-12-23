要保留前 N 行边界的并列，在子查询中计算 `RANK() OVER (ORDER BY amount DESC) AS place`，外层筛选 `place <= N`。
例如金额为 40、30、30、10 时，`place <= 2` 返回前三笔。订单号仅用于外层展示排序，加入排名的排序键会拆开金额并列。
