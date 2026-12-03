# KingbaseES V8 排序与分页

> 取第二页、取每组首行，或保留前几条的边界并列行时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

在 V8 的 PostgreSQL 兼容语法中，每个客户按成交时间取最新一单可用以下查询。

```sql
SELECT DISTINCT ON (customer_id) customer_id, order_id
FROM orders
ORDER BY customer_id, sold_at DESC NULLS LAST, order_id DESC
```

ORDER BY 最左项与分组键一致，订单号用于在时间相同时确定首行。

V8 手册的 FETCH 形式为 ONLY。若要保留前两笔金额边界的并列，
在子查询中计算 `RANK() OVER (ORDER BY amount DESC) AS place`，外层筛选 `place <= 2`。
金额为 40、30、30、10 时返回三笔。采用 ROWNUM 伪列的连接须核实实例的兼容模式；
该伪列按取行顺序赋值，同层 ORDER BY 排序发生在取行之后。

分页和分组取首行适用于数据集 SQL。计算字段编辑器通过支持的公式计算已绑定画布字段的值。
