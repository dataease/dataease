# 查询与诊断语句 · WITH

> 用公共表表达式拆分查询或递归生成层级时读。WITH。

## WITH

`WITH [RECURSIVE] name [(columns)] AS (query) [, ...] SELECT ...`

命名中间查询。递归 CTE 以初始分支和递归分支构成，明确终止条件。DataEase 查询仅使用以只读 SELECT 收尾的形式。

示例 `WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM seq WHERE n<3) SELECT SUM(n) FROM seq`。本例返回 `BIGINT`，`6`。
