# Oracle 11g 及更早版本的稳定分页

> 读取第二页、按唯一键排序、用 ROW_NUMBER 或 ROWNUM 限定行号时读。

在支持分析函数的 Oracle（包括 11g）中，先在子查询中编号，再在外层选择行号。订单号唯一时，第二页得到订单 3、4。

```sql
SELECT order_id, amount
FROM (
    SELECT order_id, amount, ROW_NUMBER() OVER (ORDER BY order_id) AS rn
    FROM orders
) ranked
WHERE rn BETWEEN 3 AND 4
ORDER BY rn
```

按非唯一业务字段排序时，将订单主键放在排序末尾。使用 ROWNUM 实现时，先在最内层排序，在中间层用 ROWNUM 限制上界并取别名，再在最外层过滤下界。
