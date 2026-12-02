# Oracle 12c 起的稳定分页

> 按唯一键取第二页、用 OFFSET 和 FETCH 限定返回行数时读。

订单号唯一时，按下列顺序跳过两行、取后两行。订单 1、2、3、4 中返回 3、4。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY
```

取首页可写 `FETCH FIRST 2 ROWS ONLY`。业务排序列有重复值时，在 ORDER BY 末尾补上主键，以保持页边界稳定。
