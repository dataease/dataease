# KingbaseES PG 兼容模式下的自然年月与月份数字

> 按年月汇总、比较跨年一月、提取月份数字，或排查 TO_CHAR 的兼容模式差异时读。

DataEase 的 KingbaseES Provider 默认按 PostgreSQL（PG）方言生成 SQL。SQL 助手和计算字段助手沿用这一约定。其他兼容模式也能打开编辑器，连接实例的模式不会自动切换生成方言。

按自然月分组时，在 SELECT 与 GROUP BY 同时使用 `{{month_bucket}}`，返回年月文本。2024 年 1 月和 2025 年 1 月分为两组。

原生 SQL 的 `EXTRACT(MONTH FROM date_column)` 对这两行均返回 1，取值范围 1 至 12。仅用该数字分组会合并不同年份。

在 KingbaseES V009R001C010 的 PG 模式下，三笔金额按自然月汇总得到 2024-01 合计 17、2025-01 合计 25。同版本的 SQL Server 兼容模式执行相同的 `TO_CHAR` 日期写法会报函数不存在。遇到此错误时，应说明 PG 示例的适用条件，并核对当前库的兼容模式。
