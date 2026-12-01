# 聚合与有序集合 · any_value 至 dense_rank

> 汇总分组、统计分布或计算假设排名时读。

常规聚合在每组计算一次。FILTER 决定参与行，聚合内 ORDER BY 决定输入顺序。WITHIN GROUP 包含排序表达式。聚合可用的列与整组行有关。

## any_value

从非 NULL 输入中取任意一个。不承诺稳定选择。

- `any_value(anyelement) → same as input type`

目录重载（参数 → 返回）

- `any_value(anyelement) → anyelement`

例如 `SELECT any_value(v) FROM (VALUES (10),(20)) AS t(v)`。

## array_agg

依聚合输入顺序汇集为数组，保留 NULL。数组输入提升一维，需要维度兼容。

- `array_agg(anynonarray ORDER BY input_sort_columns) → anyarray`
- `array_agg(anyarray ORDER BY input_sort_columns) → anyarray`

目录重载（参数 → 返回）

- `array_agg(anyarray) → anyarray`
- `array_agg(anynonarray) → anyarray`

例如 `SELECT array_agg(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `{10,20}`。

## avg

avg / sum，分别求非空输入的平均值、总和。整数 sum/avg 可提升类型。

- `avg(smallint) → numeric`
- `avg(integer) → numeric`
- `avg(bigint) → numeric`
- `avg(numeric) → numeric`
- `avg(real) → double precision`
- `avg(double precision) → double precision`
- `avg(interval) → interval`

目录重载（参数 → 返回）

- `avg(bigint) → numeric`
- `avg(float8) → float8`
- `avg(integer) → numeric`
- `avg(interval) → interval`
- `avg(numeric) → numeric`
- `avg(real) → float8`
- `avg(smallint) → numeric`

例如 `SELECT avg(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `15.0000000000000000`。

## bit_and

bit_and / bit_or / bit_xor，对非空输入分别按位与、或、异或。

- `bit_and(smallint) → smallint`
- `bit_and(integer) → integer`
- `bit_and(bigint) → bigint`
- `bit_and(bit) → bit`

目录重载（参数 → 返回）

- `bit_and(bigint) → bigint`
- `bit_and(bit) → bit`
- `bit_and(integer) → integer`
- `bit_and(smallint) → smallint`

例如 `SELECT bit_and(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `0`。

## bit_or

bit_and / bit_or / bit_xor，对非空输入分别按位与、或、异或。

- `bit_or(smallint) → smallint`
- `bit_or(integer) → integer`
- `bit_or(bigint) → bigint`
- `bit_or(bit) → bit`

目录重载（参数 → 返回）

- `bit_or(bigint) → bigint`
- `bit_or(bit) → bit`
- `bit_or(integer) → integer`
- `bit_or(smallint) → smallint`

例如 `SELECT bit_or(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `30`。

## bit_xor

bit_and / bit_or / bit_xor，对非空输入分别按位与、或、异或。

- `bit_xor(smallint) → smallint`
- `bit_xor(integer) → integer`
- `bit_xor(bigint) → bigint`
- `bit_xor(bit) → bit`

目录重载（参数 → 返回）

- `bit_xor(bigint) → bigint`
- `bit_xor(bit) → bit`
- `bit_xor(integer) → integer`
- `bit_xor(smallint) → smallint`

例如 `SELECT bit_xor(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `30`。

## bool_and

bool_and / every / bool_or，布尔聚合忽略 NULL，前两者检查所有非空值为真，bool_or 检查至少一个为真。

- `bool_and(boolean) → boolean`

目录重载（参数 → 返回）

- `bool_and(boolean) → boolean`

例如 `SELECT bool_and(v>10) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `f`。

## bool_or

bool_and / every / bool_or，布尔聚合忽略 NULL，前两者检查所有非空值为真，bool_or 检查至少一个为真。

- `bool_or(boolean) → boolean`

目录重载（参数 → 返回）

- `bool_or(boolean) → boolean`

例如 `SELECT bool_or(v>10) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `t`。

## corr

计算成对非空观测的相关系数、总体协方差、样本协方差。参数顺序为 Y、X。

- `corr(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `corr(float8, float8) → float8`

例如 `SELECT corr(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `1`。

## count

count(*) 数行。count(x) 数非 NULL 值。零输入返回 bigint 0。

- `count(*) → bigint`
- `count("any") → bigint`

目录重载（参数 → 返回）

- `count(*) → bigint`
- `count("any") → bigint`

例如 `SELECT count(*) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `2`。

## covar_pop

计算成对非空观测的相关系数、总体协方差、样本协方差。参数顺序为 Y、X。

- `covar_pop(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `covar_pop(float8, float8) → float8`

例如 `SELECT covar_pop(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `25`。

## covar_samp

计算成对非空观测的相关系数、总体协方差、样本协方差。参数顺序为 Y、X。

- `covar_samp(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `covar_samp(float8, float8) → float8`

例如 `SELECT covar_samp(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `50`。

## cume_dist

WITHIN GROUP 把指定假设行放入已排序的组，算其排名、紧密排名、相对排名或累计占比。直接参数与排序参数类型匹配。

- `cume_dist(args) WITHIN GROUP(ORDER BY sorted_args) → double precision`

目录重载（参数 → 返回）

- `cume_dist(VARIADIC "any") WITHIN GROUP (ORDER BY VARIADIC "any") → float8`

例如 `SELECT cume_dist(15) WITHIN GROUP (ORDER BY v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `0.6666666666666666`。

## dense_rank

WITHIN GROUP 把指定假设行放入已排序的组，算其排名、紧密排名、相对排名或累计占比。直接参数与排序参数类型匹配。

- `dense_rank(args) WITHIN GROUP(ORDER BY sorted_args) → bigint`

目录重载（参数 → 返回）

- `dense_rank(VARIADIC "any") WITHIN GROUP (ORDER BY VARIADIC "any") → bigint`

例如 `SELECT dense_rank(15) WITHIN GROUP (ORDER BY v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `2`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-aggregate.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
