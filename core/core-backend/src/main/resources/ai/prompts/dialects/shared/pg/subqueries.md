只需判断客户是否下过单，用 `WHERE EXISTS (SELECT 1 FROM orders o WHERE o.client_id = c.id)`，多笔订单不会增加客户行数。排除匹配项可按关联键用 NOT EXISTS 做反连接。
右侧含 NULL 且未匹配时，例如 `2 NOT IN (1, NULL)`，结果为未知，WHERE 会滤掉该行。用 IS NULL 检查空值。

标量子查询只取一列，零行得到 SQL NULL，超过一行会报错。
