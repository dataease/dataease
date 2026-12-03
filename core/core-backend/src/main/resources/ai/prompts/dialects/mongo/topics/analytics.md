# MongoDB Connector for BI 的 IFNULL 与空值补零

> 对映射后的金额空值补零、保留实际的零，或用 IFNULL 设置默认值时读。

在数据集 SQL 中，`IFNULL(amount, 0)` 将映射为 SQL NULL 的金额替换为 0；原值为 0 或 −7 时仍返回 0 或 −7。
先确认连接器暴露的列类型与粒度。统计记录用 COUNT(*)，统计已映射的非空值用 COUNT(amount)。数组拆为多行会改变计数。

计算字段助手可用 `COALESCE([金额], 0)` 表达同一数值回退，由抽屉绑定实际字段并校验明细。SQL 中的 IFNULL 拼写不在助手公式函数清单内。
