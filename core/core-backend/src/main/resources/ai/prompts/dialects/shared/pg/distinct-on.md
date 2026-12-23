每个客户只取最新一单时，用 DISTINCT ON 保留每组排序后的首行。ORDER BY 最左侧与 DISTINCT ON 的去重键一致，时间并列时用唯一订单号确定首行。

```sql
SELECT DISTINCT ON (customer_id) customer_id, order_id, sold_at
FROM orders
ORDER BY customer_id, sold_at DESC NULLS LAST, order_id DESC
```

也可在子查询中用 ROW_NUMBER() 按客户分区编号，外层筛选序号为 1 的行。
