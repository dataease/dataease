在数据集 SQL 中分页时，用唯一键确定稳定顺序。按成交时间排序时可再按订单号打破并列。订单编号为 1、2、3、4 时，第二页得到 3、4。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

若翻页之间数据有更新，OFFSET 可能漏行或重复。分页和分组取首行作用于整个查询。计算字段编辑器只按支持的公式计算已绑定画布字段的值。
