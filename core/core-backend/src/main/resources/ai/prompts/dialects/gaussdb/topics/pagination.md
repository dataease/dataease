# GaussDB 稳定排序、OFFSET 分页与 ROWNUM

> 取第二页、保留前几条的边界并列行或按排序后的记录编号时读。

四笔订单的编号为 1、2、3、4，按编号升序跳过两条取两条，得到 3、4。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

支持 OFFSET 与 FETCH FIRST/NEXT 的 SELECT 也可写 `ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY`。排序键必须能确定唯一顺序；同一成交时间可再按订单编号排序。数据在翻页之间更新时，OFFSET 可能错过或重复记录。

集中式 V2.0-8.x 的 FETCH 语法列出 ONLY。
若要让金额并列的订单一起入选，在子查询中计算 `RANK() OVER (ORDER BY amount DESC) AS place`，
外层筛选 `place <= 2`。金额为 40、30、30、10 时返回前三笔。外层可按金额及订单号排序；订单号只用于展示顺序。

ROWNUM 在取数时赋值。按金额排序后取前两条，可在内层按金额及唯一键排序，外层用 `ROWNUM <= 2` 过滤。
直接用 `WHERE ROWNUM > 2` 得不到第二页，取第二页使用上面的 OFFSET。分页属于数据集 SQL，计算字段编辑器使用绑定字段和支持的公式。
