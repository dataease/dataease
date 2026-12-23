# data query · EXPLAIN 至 SELECT

> 在 Apache Doris 3.x 查询 data query 的参数、写法或返回值时读。

### EXPLAIN

`EXPLAIN SELECT expression`

返回查询执行计划，适合检查数据扫描、连接和聚合节点。

### SELECT

`SELECT expression FROM table_name`

从当前连接中可读取的表投影所需字段，按需增加过滤、分组和排序子句。

示例 `SELECT order_id FROM orders ORDER BY order_id LIMIT 5`
