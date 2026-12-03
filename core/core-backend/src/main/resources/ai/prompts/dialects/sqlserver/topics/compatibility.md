# 版本、兼容级别与计算字段

> 确认 SQL Server 版本、数据库兼容级别、组件前提或公式能否逐行计算时读。

兼容级别未知时，即使服务端版本已确认，也只能有条件地使用以下功能。固定短序列可使用跨级别的写法，示例返回 2、4、6。

```sql
SELECT TOP 3 s.value
FROM (SELECT 2 AS value UNION ALL SELECT 4 UNION ALL SELECT 6) AS s
ORDER BY s.value
```

基线为 SQL Server 2022（16.x）数据库引擎，兼容级别 160。查询 `SELECT SERVERPROPERTY('ProductVersion') AS version, compatibility_level FROM sys.databases WHERE name=DB_NAME()` 可分别核实实例主版本和本库级别。数据库升级后可能沿用较低级别。全文、图、时态、CDC、FILESTREAM 等需要相应数据库对象、组件或读取权限。
2016 引入 JSON 查询，OPENJSON 与 STRING_SPLIT 通常要求兼容级别 130。2022 的 GENERATE_SERIES 和 WINDOW 需级别 160。2022 对 TRIM 的 LEADING/TRAILING/BOTH 及 LTRIM/RTRIM 第二参数同样要求 160。STRING_AGG 从 2017 起提供，WITHIN GROUP 的排序要求至少级别 110。DATETRUNC、DATE_BUCKET、IS DISTINCT FROM、GREATEST/LEAST 是 2022 能力。
计算字段在已有绑定的日期字段上使用编辑器提供的取月份函数。绑定后逐行校验 1 到 12。行集、CTE、OVER、ORDER BY 和分页应在 SQL 助手的 SELECT 查询中表达。跨源画布按实际执行引擎读取对应方言。
