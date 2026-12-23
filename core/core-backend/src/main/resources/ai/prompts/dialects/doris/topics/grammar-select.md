# Apache Doris 3.x SELECT 查询子句、谓词与连接

> 在 Apache Doris 3.x 查询 连接、分组、排序或分页子句时读。

### ALL / DISTINCT

ALL 保留重复记录，DISTINCT 按投影列组合去重。

示例 `SELECT DISTINCT customer_id FROM orders`

### FROM

用表别名限定来源列。

示例 `SELECT o.order_id FROM orders AS o`

### GROUP BY

每个地区一行。GROUPING SETS、ROLLUP 和 CUBE 可生成多个分组层级。

示例 `SELECT region, SUM(amount) FROM orders GROUP BY region`

### HAVING

聚合后筛选记录数大于一的分组。

示例 `SELECT region, COUNT(*) FROM orders GROUP BY region HAVING COUNT(*) > 1`

### JOIN

左外连接保留所有订单，未匹配客户的地区为 NULL。

示例 `SELECT o.order_id, c.region FROM orders AS o LEFT JOIN customers AS c ON o.customer_id = c.id`

### LIMIT

跳过前二十行，最多返回十行。也可以写 LIMIT 20, 10。

示例 `SELECT order_id FROM orders ORDER BY order_id LIMIT 10 OFFSET 20`

### ORDER BY

金额并列时按订单号确定顺序。

示例 `SELECT order_id, amount FROM orders ORDER BY amount DESC, order_id ASC`

### PARTITION

指定已存在的分区名，只读取该范围。

示例 `SELECT order_id FROM orders PARTITION (p202501)`

### REPEATABLE

给抽样指定种子，供同一数据布局下重复取样。

示例 `SELECT order_id FROM orders TABLESAMPLE (5 PERCENT) REPEATABLE 2`

### TABLESAMPLE

按内部表的 Tablet 抽样，实际行数受数据分布影响。

示例 `SELECT order_id FROM orders TABLESAMPLE (5 PERCENT)`

### TABLET

限定内部 OLAP 表已有的 Tablet ID。编号必须来自该表。

示例 `SELECT order_id FROM orders TABLET (10001)`

### UNION ALL

按列位置合并两个结果并保留重复行，UNION 可去重。

示例 `SELECT 1 AS x UNION ALL SELECT 1 AS x`

### WHERE

在聚合前按行筛选，NULL 比较不会满足此谓词。

示例 `SELECT order_id FROM orders WHERE amount > 0`

### WITH

公共表表达式可以让外层查询复用中间结果。

示例 `WITH totals AS (SELECT customer_id, SUM(amount) AS total FROM orders GROUP BY customer_id) SELECT customer_id, total FROM totals`
