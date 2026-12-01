# Elasticsearch SQL 8.17 表名与列名

> 物理名称包含空格、保留字、大小写或模式限定符时读。

SQL REST 接口用双引号引用带连字符的索引及保留字字段，如 `FROM "sales-2025"`。精确比较、分组和排序用可聚合的 keyword 子字段，全文检索使用 MATCH。
