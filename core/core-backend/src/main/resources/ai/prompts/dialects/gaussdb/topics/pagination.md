# GaussDB 稳定排序、OFFSET 分页与 ROWNUM

> 取第二页、查询前几条或按排序后的记录编号时读。

四笔订单的编号为 1、2、3、4，按编号升序跳过两条取两条，得到 3、4。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

支持 OFFSET 与 FETCH FIRST/NEXT 的 SELECT 也可写 `ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY`。排序键必须能确定唯一顺序；同一成交时间可再按订单编号排序。数据在翻页之间更新时，OFFSET 可能错过或重复记录。

ROWNUM 是取数时赋予的行号。若业务要求按金额排序后取前两条，把 ORDER BY 放在内层、ROWNUM 条件放在外层，或直接 ORDER BY 后 LIMIT。

[分页查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1702.html) · [伪列](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0425.html)
