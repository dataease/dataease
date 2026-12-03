# MariaDB 排序与分页

> 按唯一键取第二页、区分 LIMIT 的行数和偏移量，或用 OFFSET、FETCH 保留并列行时读。

ORDER BY 的排序键组合应唯一。如果先按金额排序，同额订单再按唯一订单号排序。有四个唯一订单号 1、2、3、4 时，以下查询跳过两行，第二页返回订单 3、4。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

`LIMIT n OFFSET k` 先写行数再写偏移量，逗号形式 `LIMIT k, n` 顺序相反。
MariaDB 10.6 起，`ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY` 也能取得此页。
需要保留末位并列时才用 WITH TIES，并按决定并列的业务键排序。版本未知时使用 LIMIT。分页作用于整个结果集，在 SQL 编辑器中生成。
