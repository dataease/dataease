# Elasticsearch SQL 8.17 SELECT、TOP、分组与 PIVOT 行转列

> 按关键词限量、筛选汇总、按相关度排序、将季度透视为列时读。

### SELECT

指定映射列或聚合表达式，AS 设置结果列名。

示例 `SELECT order_id AS id FROM "orders"`

### *

读取可见字段；已知字段时显式投影便于控制类型与结果。

示例 `SELECT * FROM "orders" LIMIT 3`

### TOP

TOP 与 LIMIT 都限制整条语句行数，在同一查询中只能选择其一。

示例 `SELECT TOP 3 order_id FROM "orders" ORDER BY order_id`

### FROM

FROM 接受单个表名或可解析为一致 mapping 的索引模式。带特殊字符的索引名用双引号。

示例 `SELECT order_id FROM "orders-*"`

### WHERE

按文档过滤，字段与字面量类型必须兼容。

示例 `SELECT order_id FROM "orders" WHERE amount >= 100`

### GROUP BY

分组键采用可聚合字段，text 字段通常需要 keyword 子字段。

示例 `SELECT city.keyword, COUNT(*) FROM "orders" GROUP BY city.keyword`

### 隐式分组

没有显式分组键的聚合会生成一个总组。

示例 `SELECT SUM(amount) FROM "orders"`

### HAVING

按聚合结果筛选分组。

示例 `SELECT city.keyword, COUNT(*) AS n FROM "orders" GROUP BY city.keyword HAVING COUNT(*) > 1`

### 无分组键 HAVING

按条件保留或过滤整组的汇总结果。

示例 `SELECT SUM(amount) AS total FROM "orders" HAVING SUM(amount) > 0`

### ORDER BY

多列排序时按列顺序处理并列，稳定分页需要唯一的末级键。

示例 `SELECT amount, order_id FROM "orders" ORDER BY amount DESC, order_id`

### 聚合排序

分组后可按键或聚合值排序；大量聚合结果的排序和分页受引擎上限约束。

示例 `SELECT city.keyword, COUNT(*) AS n FROM "orders" GROUP BY city.keyword ORDER BY n DESC LIMIT 10`

### SCORE

按全文查询相关度排序，用 MATCH 等全文谓词生成分数。

示例 `SELECT title, SCORE() FROM "orders" WHERE MATCH(title, 'summer') ORDER BY SCORE() DESC`

### LIMIT

这是 SQL 结果总量；fetch_size 单独控制 REST 每次取回的行数。

示例 `SELECT order_id FROM "orders" ORDER BY order_id LIMIT 2`

### PIVOT

将 IN 中列举的类别变为结果列，支持一个聚合表达式。先投影想保留的列，未参与透视的列成为隐式分组键。

示例 `SELECT * FROM (SELECT region, quarter, amount FROM "orders") PIVOT (SUM(amount) FOR quarter IN (1 AS q1, 2 AS q2))`
