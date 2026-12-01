# 空值、区间与比较谓词

> 检查空值、边界或真值时读。

BETWEEN 包含两端，SYMMETRIC 自动调整端点。IS [NOT] DISTINCT FROM 总产生真或假。IS TRUE/FALSE/UNKNOWN 区分 NULL。行值 IS NULL 同时考虑整行为 NULL 和各字段均为 NULL，混合字段有特殊真值。例如 `SELECT 8 BETWEEN SYMMETRIC 9 AND 4, NULL IS NOT DISTINCT FROM NULL` 得到 true、true。

## between 与 is

- `datatype BETWEEN datatype AND datatype → boolean`
- `datatype NOT BETWEEN datatype AND datatype → boolean`
- `datatype BETWEEN SYMMETRIC datatype AND datatype → boolean`
- `datatype NOT BETWEEN SYMMETRIC datatype AND datatype → boolean`
- `datatype IS DISTINCT FROM datatype → boolean`
- `datatype IS NOT DISTINCT FROM datatype → boolean`
- `datatype IS NULL → boolean`
- `datatype IS NOT NULL → boolean`
- `datatype ISNULL → boolean`
- `datatype NOTNULL → boolean`
- `boolean IS TRUE → boolean`
- `boolean IS NOT TRUE → boolean`
- `boolean IS FALSE → boolean`
- `boolean IS NOT FALSE → boolean`
- `boolean IS UNKNOWN → boolean`
- `boolean IS NOT UNKNOWN → boolean`
- `a BETWEEN x AND y`
- `a >= x AND a <= y`
- `a IS DISTINCT FROM b
  a IS NOT DISTINCT FROM b`
- `expression IS NULL
  expression IS NOT NULL`
- `expression ISNULL
  expression NOTNULL`
- `boolean_expression IS TRUE
  boolean_expression IS NOT TRUE
  boolean_expression IS FALSE
  boolean_expression IS NOT FALSE
  boolean_expression IS UNKNOWN
  boolean_expression IS NOT UNKNOWN`

## num_nonnulls

对给定行的实参统计非空数或空值数。

- `num_nonnulls(VARIADIC "any") → integer`

目录重载（参数 → 返回）

- `num_nonnulls(VARIADIC "any") → integer`

例如 `num_nonnulls(3,NULL,0)`。该样例得到 `2`。

## num_nulls

对给定行的实参统计非空数或空值数。

- `num_nulls(VARIADIC "any") → integer`

目录重载（参数 → 返回）

- `num_nulls(VARIADIC "any") → integer`

例如 `num_nulls(3,NULL,0)`。该样例得到 `1`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-comparison.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
