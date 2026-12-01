# 聚合与有序集合 · max 至 regr_avgx

> 汇总分组、统计分布或计算假设排名时读。

常规聚合在每组计算一次。FILTER 决定参与行，聚合内 ORDER BY 决定输入顺序。WITHIN GROUP 包含排序表达式。聚合可用的列与整组行有关。

## max

取可排序非空值的最大、最小值。

- `max(see text) → same as input type`

目录重载（参数 → 返回）

- `max(anyarray) → anyarray`
- `max(anyenum) → anyenum`
- `max(bigint) → bigint`
- `max(character) → character`
- `max(date) → date`
- `max(float8) → float8`
- `max(inet) → inet`
- `max(integer) → integer`
- `max(interval) → interval`
- `max(money) → money`
- `max(numeric) → numeric`
- `max(oid) → oid`
- `max(pg_lsn) → pg_lsn`
- `max(real) → real`
- `max(smallint) → smallint`
- `max(text) → text`
- `max(tid) → tid`
- `max(timetz) → timetz`
- `max(time) → time`
- `max(timestamptz) → timestamptz`
- `max(timestamp) → timestamp`
- `max(xid8) → xid8`

例如 `SELECT max(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `20`。

## min

取可排序非空值的最大、最小值。

- `min(see text) → same as input type`

目录重载（参数 → 返回）

- `min(anyarray) → anyarray`
- `min(anyenum) → anyenum`
- `min(bigint) → bigint`
- `min(character) → character`
- `min(date) → date`
- `min(float8) → float8`
- `min(inet) → inet`
- `min(integer) → integer`
- `min(interval) → interval`
- `min(money) → money`
- `min(numeric) → numeric`
- `min(oid) → oid`
- `min(pg_lsn) → pg_lsn`
- `min(real) → real`
- `min(smallint) → smallint`
- `min(text) → text`
- `min(tid) → tid`
- `min(timetz) → timetz`
- `min(time) → time`
- `min(timestamptz) → timestamptz`
- `min(timestamp) → timestamp`
- `min(xid8) → xid8`

例如 `SELECT min(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `10`。

## mode

在有序组中取出现最多的值。多个众数时选择其中一个。

- `mode() WITHIN GROUP(ORDER BY anyelement) → anyelement`

目录重载（参数 → 返回）

- `mode() WITHIN GROUP (ORDER BY anyelement) → anyelement`

例如 `SELECT mode() WITHIN GROUP (ORDER BY v) FROM (VALUES (10),(20)) AS t(v)`。

## percent_rank

WITHIN GROUP 把指定假设行放入已排序的组，算其排名、紧密排名、相对排名或累计占比。直接参数与排序参数类型匹配。

- `percent_rank(args) WITHIN GROUP(ORDER BY sorted_args) → double precision`

目录重载（参数 → 返回）

- `percent_rank(VARIADIC "any") WITHIN GROUP (ORDER BY VARIADIC "any") → float8`

例如 `SELECT percent_rank(15) WITHIN GROUP (ORDER BY v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `0.5`。

## percentile_cont

连续百分位可插值，离散百分位选满足比例的输入值。比例范围 0 至 1，数组参数返回多个分位。

- `percentile_cont(fraction double precision) WITHIN GROUP(ORDER BY double precision) → double precision`
- `percentile_cont(fraction double precision) WITHIN GROUP(ORDER BY interval) → interval`
- `percentile_cont(fractions double precision[]) WITHIN GROUP(ORDER BY double precision) → double precision[]`
- `percentile_cont(fractions double precision[]) WITHIN GROUP(ORDER BY interval) → interval[]`

目录重载（参数 → 返回）

- `percentile_cont(float8) WITHIN GROUP (ORDER BY float8) → float8`
- `percentile_cont(float8) WITHIN GROUP (ORDER BY interval) → interval`
- `percentile_cont(float8[]) WITHIN GROUP (ORDER BY float8) → float8[]`
- `percentile_cont(float8[]) WITHIN GROUP (ORDER BY interval) → interval[]`

例如 `SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `15`。

## percentile_disc

连续百分位可插值，离散百分位选满足比例的输入值。比例范围 0 至 1，数组参数返回多个分位。

- `percentile_disc(fraction double precision) WITHIN GROUP(ORDER BY anyelement) → anyelement`
- `percentile_disc(fractions double precision[]) WITHIN GROUP(ORDER BY anyelement) → anyarray`

目录重载（参数 → 返回）

- `percentile_disc(float8) WITHIN GROUP (ORDER BY anyelement) → anyelement`
- `percentile_disc(float8[]) WITHIN GROUP (ORDER BY anyelement) → anyarray`

例如 `SELECT percentile_disc(0.5) WITHIN GROUP (ORDER BY v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `10`。

## range_agg

range_agg / range_intersect_agg，分别求输入范围的并集（返回多范围）及所有范围或多范围的交集。

- `range_agg(value anyrange) → anymultirange`
- `range_agg(value anymultirange) → anymultirange`

目录重载（参数 → 返回）

- `range_agg(anymultirange) → anymultirange`
- `range_agg(anyrange) → anymultirange`

例如 `SELECT range_agg(int4range(v,v+1)) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `{[10,11),[20,21)}`。

## range_intersect_agg

range_agg / range_intersect_agg，分别求输入范围的并集（返回多范围）及所有范围或多范围的交集。

- `range_intersect_agg(value anyrange) → anyrange`
- `range_intersect_agg(value anymultirange) → anymultirange`

目录重载（参数 → 返回）

- `range_intersect_agg(anymultirange) → anymultirange`
- `range_intersect_agg(anyrange) → anyrange`

例如 `SELECT range_intersect_agg(int4range(v,30)) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `[20,30)`。

## rank

WITHIN GROUP 把指定假设行放入已排序的组，算其排名、紧密排名、相对排名或累计占比。直接参数与排序参数类型匹配。

- `rank(args) WITHIN GROUP(ORDER BY sorted_args) → bigint`

目录重载（参数 → 返回）

- `rank(VARIADIC "any") WITHIN GROUP (ORDER BY VARIADIC "any") → bigint`

例如 `SELECT rank(15) WITHIN GROUP (ORDER BY v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `2`。

## regr_avgx

对 X、Y 都非空的样本求 X 均值、Y 均值或样本数。参数顺序 Y、X。

- `regr_avgx(Y double precision, X double precision) → double precision`

目录重载（参数 → 返回）

- `regr_avgx(float8, float8) → float8`

例如 `SELECT regr_avgx(v,v+1) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `16`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-aggregate.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
