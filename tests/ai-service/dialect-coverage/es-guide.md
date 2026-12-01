# Elasticsearch SQL 8.17 只读方言对照

Elasticsearch REST SQL，适配器 es。核对日期为 2026-12-01，依据为[Elasticsearch 8.17.0 SQL 的原厂手册与源码](https://github.com/elastic/elasticsearch/tree/v8.17.0/x-pack/plugin/sql)（SqlFunctionRegistry、手册语法和测试样本）。

[逐项来源表](es.tsv) 包含 299 条映射记录，其中 0 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 20 篇专题。

以 SQL 引擎注册名及别名反查 158 个名字，另记录 SELECT 各子句。按 SQL 数据类型及单值字段规则查询，日期直方图可按单个日历月分桶。TOP 与 LIMIT 互斥，REST 游标不在当前编辑器工具中。Elasticsearch 6 的旧端点及各版本支持范围需按实际服务器核验。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

本机已登记连接验证失败，未取得真实索引结果。需可调用 SQL 的集群和 mapping，包括 date、keyword 与 numeric 字段。
