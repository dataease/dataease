# SQL Server 2012 以前的分页

> 在 SQL Server 2005、2008 或 2008 R2 读取第二页、用 ROW_NUMBER 或 TOP 限定结果时读。

SQL Server 2005 至 2008 R2 可以按唯一订单号编号，再在外层取出第二页。订单 1、2、3、4 中得到 3、4。

```sql
SELECT TOP (2) order_id, amount
FROM (
    SELECT order_id, amount, ROW_NUMBER() OVER (ORDER BY order_id) AS rn
    FROM orders
) AS ranked
WHERE rn BETWEEN 3 AND 4
ORDER BY rn
```

页长为 2，因此外层 TOP (2) 与行号范围一致，也让 ORDER BY 能用于 DE 的派生表预览。

SQL Server 2000 需用 TOP 和游标键续页。例如上一页最后一个订单号为 2 时，用 `SELECT TOP 2 order_id, amount FROM orders WHERE order_id > 2 ORDER BY order_id`。业务排序值有重复时，使用包括主键的完整排序键。

SQL Server 2005 起，每组前 N 行可先用 ROW_NUMBER() OVER (PARTITION BY ... ORDER BY ...) 编号，再在外层筛选。TOP (n) PERCENT 按比例取行，分数行向上取整。需要包含边界上的全部并列行时，配合 ORDER BY 使用 TOP WITH TIES。
