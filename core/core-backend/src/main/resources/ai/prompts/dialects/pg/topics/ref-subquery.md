# 子查询比较

> 按别的结果集筛选时读。

EXISTS 检查是否有行。= ANY 等价于 IN。ALL 遇空集为真。NOT IN 遇到 NULL 且没有匹配时变为未知。例如 `SELECT 3 > ALL (VALUES (1),(2))` 得 true。

## exists、in、all 与 any

- `EXISTS(subquery)`
- `expression IN(subquery)`
- `row_constructor IN(subquery)`
- `expression NOT IN(subquery)`
- `row_constructor NOT IN(subquery)`
- `expression operator ANY(subquery)
  expression operator SOME(subquery)`
- `row_constructor operator ANY(subquery)
  row_constructor operator SOME(subquery)`
- `expression operator ALL(subquery)`
- `row_constructor operator ALL(subquery)`
- `row_constructor operator(subquery)`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-subquery.html)
