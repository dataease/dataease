# MongoDB Connector for BI 的IFNULL

> 查询 IFNULL 的用途、参数或结果差异时读。

`IFNULL(amount, 0)`

对关系映射后为 NULL 的数值返回 0；统计记录用 COUNT(*)，统计已映射非空值用 COUNT(amount)。数组拆为多行会改变计数。
