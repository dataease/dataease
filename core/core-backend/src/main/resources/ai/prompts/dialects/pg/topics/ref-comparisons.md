# 数组与行的比较

> 比较数组元素、多列行或集合时读。

数组 ANY/SOME 检查是否有匹配，ALL 检查是否全部符合。含 NULL 的比较结果可能未知。行比较从左到右，可用 IS DISTINCT FROM 比较空值。例如 `SELECT 4 = ANY(ARRAY[2,4]), ROW(2,4)<ROW(2,6)` 均为 true。

## in、any 与行比较

- `expression IN(value [, ...])`
- `expression = value1
  OR
  expression = value2
  OR
  ...`
- `expression NOT IN(value [, ...])`
- `expression <> value1
  AND
  expression <> value2
  AND
  ...`
- `expression operator ANY(array expression)
  expression operator SOME(array expression)`
- `expression operator ALL(array expression)`
- `row_constructor operator row_constructor`
- `row_constructor IS DISTINCT FROM row_constructor`
- `row_constructor IS NOT DISTINCT FROM row_constructor`
- `record operator record`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-comparisons.html)
