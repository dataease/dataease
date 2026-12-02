# Oracle 分页与版本条件

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

Oracle 11g 与 12c 起均可先用 ROW_NUMBER 编号，再取第二页。版本未知时可用下例，订单号 1、2、3、4 中得到 3、4。

```sql
SELECT order_id, amount
FROM (SELECT order_id, amount, ROW_NUMBER() OVER (ORDER BY order_id) AS rn FROM orders) ranked
WHERE rn BETWEEN 3 AND 4 ORDER BY rn
```

从 12c 起也可在查询末尾写 `ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY`。两种写法都需要唯一且稳定的排序键。
