# MongoDB Connector for BI 2.2 只读方言对照

DataEase MongoDB 数据源，通过 mongosqld 提供的 SQL 接口。核对日期为 2026-12-01，依据为[MongoDB Connector for BI 官方支持清单](https://www.mongodb.com/docs/bi-connector/current/supported-operations/)（归档页明确将函数与运算符表限定为 2.2）。

[逐项来源表](mongo.tsv) 包含 166 条映射记录，其中 5 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 19 篇专题。

按表行及同一单元格列出的别名核对。只纳入该连接器声明的函数、运算符、连接和聚合。MySQL 语法用于解释清单内的 SQL 拼写，BSON 文档的映射由部署的 schema 决定。用于 DataEase 的此连接器与 MongoDB Atlas SQL Interface 使用不同执行入口。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

本机无 mongosqld 服务。需映射后的关系表和列，包括日期、数值与可空列。
