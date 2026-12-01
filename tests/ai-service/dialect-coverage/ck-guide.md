# ClickHouse 26.11 只读方言对照

原生 ClickHouse，适配器 ck。核对日期为 2026-12-01，依据为[ClickHouse SQL 文档快照](https://github.com/ClickHouse/clickhouse-docs/tree/89036285e33b88b424ebc397cce3cb70e9c2b5a9/i18n/zh/docusaurus-plugin-content-docs/current/sql-reference) 和 26.11.1.1 嵌入引擎 system.functions 的全部 1,982 个注册名称。

[逐项来源表](ck.tsv) 包含 3560 条映射记录，其中 58 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 138 篇专题。

分别核对公开函数、聚合和窗口、类型、运算符、SELECT 子句与引擎注册项。公开别名映射至实际正文，内部注册、文件和服务端管理列明边界。使用外部模型、地理数据、字典或特殊引擎的函数有相应环境前提。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

合成 SQL 的 toStartOfMonth 三个月桶金额分别为 10、25、7。argMax 返回最后一笔的金额 7。稳定排序后第二页的累计值为 35、42。26.11.1.1 使用 chDB 本地执行，远程 ClickHouse 连接、JDBC 和集群特有资源须单独验收。
