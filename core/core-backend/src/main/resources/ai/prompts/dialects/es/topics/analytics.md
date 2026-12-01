# Elasticsearch SQL 8.17 的HISTOGRAM

> 查询 HISTOGRAM 的用途、参数或结果差异时读。

`HISTOGRAM(created_at, INTERVAL '1' MONTH)`

将日期按月分桶，在 SELECT 与 GROUP BY 使用相同表达式。COUNT(*) 对每桶计文档。查询依赖字段映射为 date 及有效的 SQL REST 许可。
