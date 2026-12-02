# MongoDB Connector for BI 2.2 只读方言对照

DataEase MongoDB 数据源，通过 mongosqld 提供的 SQL 接口。核对日期为 2026-12-01，依据为[MongoDB Connector for BI 官方支持清单](https://www.mongodb.com/docs/bi-connector/current/supported-operations/)（归档页明确将函数与运算符表限定为 2.2）。

[逐项来源表](mongo.tsv) 包含 166 条映射记录，其中 5 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 19 篇专题。

按表行及同一单元格列出的别名核对。只纳入该连接器声明的函数、运算符、连接和聚合。MySQL 语法用于解释清单内的 SQL 拼写，BSON 文档的映射由部署的 schema 决定。用于 DataEase 的此连接器与 MongoDB Atlas SQL Interface 使用不同执行入口。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

2026-12-02 经 DataEase 单源 SQL 预览在 mongosqld 2.14.28 上实测。`VERSION()` 返回 MySQL 兼容版本 `5.7.12`，`@@version_comment` 返回连接器产品标识 `mongosqld v2.14.28`。两者均无法确定后端 MongoDB Server 版本。可在 mongosh 中直接连接目标实例，使用 `db.version()` 核实。[MongoDB 官方 db.version() 说明](https://www.mongodb.com/docs/manual/reference/method/db.version/)

同一连接中，`DATE_FORMAT` 将两个年份的一月分别汇总为 10 和 25。计算字段编辑器以合成金额 -7 运行 `ABS([合成金额])`，明细预览得到 7。
