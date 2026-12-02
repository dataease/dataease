# ClickHouse 26.11 只读方言对照

原生 ClickHouse，适配器 ck。核对日期为 2026-12-01，依据为[ClickHouse SQL 文档快照](https://github.com/ClickHouse/clickhouse-docs/tree/89036285e33b88b424ebc397cce3cb70e9c2b5a9/i18n/zh/docusaurus-plugin-content-docs/current/sql-reference) 和 26.11.1.1 嵌入引擎 system.functions 的全部 1,982 个注册名称。

[逐项来源表](ck.tsv) 包含 3560 条映射记录，其中 58 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 138 篇专题。

分别核对公开函数、聚合和窗口、类型、运算符、SELECT 子句与引擎注册项。公开别名映射至实际正文，内部注册、文件和服务端管理列明边界。使用外部模型、地理数据、字典或特殊引擎的函数有相应环境前提。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

日期专题按 23.4 的版本边界选择分钟格式。用官方 23.3.22.3 和 23.4.6.25 的 clickhouse-local 执行同一 UTC 时间 2025-01-02 09:42:00，前者的 %M 返回 42，后者的 %i 返回 42、%M 返回 January。26.11.1.1 嵌入引擎复验了新版结果。[ClickHouse formatDateTime](https://clickhouse.com/docs/sql-reference/functions/date-time-functions#formatDateTime)

在嵌入引擎 chDB 26.11.1.1 上，三个自然月的合计为 10、25、7，argMax 返回最后一笔金额 7，订单第二页的累计金额为 35、42。另用独立 ClickHouse HTTP 服务和仓库自带的 JDBC 0.4.6 驱动经正式 DataEase Provider 核对了同一份 SQL 与计算字段草稿。服务端自报 26.12.1.1353，来自官方 macOS ARM64 master 构建。SQL 预览正确返回三个自然月，ABS 返回 10、20、5、7，手动预览 toMonth 和 MONTH 均得到 1、1、1、11。助手按当前公式规则拒绝直接提议这两种月份写法。分布式表、外部字典和模型服务需按目标集群配置另验。[ClickHouse 官方平台与构建说明](https://clickhouse.com/support/platforms)
