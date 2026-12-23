在数据集 SQL 中用 `ORDER BY expr [ASC|DESC], ... LIMIT n OFFSET k` 跳过 k 行，最多取 n 行。
排序和分页作用于查询结果。偏移从 0 开始，末页可少于 n 行。没有 ORDER BY 时顺序没有保证。排序键组合应唯一，例如先按金额排序时追加唯一订单号。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

每笔订单一行且订单号是 1、2、3、4 时，每页两行，第二页返回订单 3、4。
