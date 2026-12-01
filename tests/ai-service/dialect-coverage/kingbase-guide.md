# KingbaseES V8 只读方言对照

KingbaseES 单源关系查询。核对日期为 2026-12-01，依据为[KingbaseES V8 SQL 手册的函数页](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html)及同一手册的查询、类型、条件、表达式与运算符章节。

[逐项来源表](kingbase.tsv) 包含 666 条映射记录，其中 24 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 28 篇专题。

按产品函数标题、兼容模式和语法章节核对，另拆出 REGR 家族。Oracle/MySQL 模式专用项保留模式标记，实际数据库的模式影响名称、空字符串、隐式类型与部分函数。文件、写入和运维操作列入范围外。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

本机无 KingbaseES，需要版本、兼容模式和只读样本表。
