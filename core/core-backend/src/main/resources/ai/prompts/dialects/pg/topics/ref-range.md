# 范围与多范围

> 求区间端点、包含、相交或多范围时读。

无界、空范围和 SQL NULL 各有独立含义。range 并/差要求结果连续。需保留多个区段时先转为 multirange。

## isempty

判断是否为空范围或空多范围。

- `isempty(anyrange) → boolean`
- `isempty(anymultirange) → boolean`

目录重载（参数 → 返回）

- `isempty(anymultirange) → boolean`
- `isempty(anyrange) → boolean`

例如 `isempty(int4range(4,4))`。该样例得到 `t`。

## lower

取范围或多范围的最左、最右端点。空范围或该端无界时返回 NULL。

- `lower(anyrange) → anyelement`
- `lower(anymultirange) → anyelement`

目录重载（参数 → 返回）

- `lower(anymultirange) → anyelement`
- `lower(anyrange) → anyelement`

例如 `lower(int4range(3,7))`。该样例得到 `3`。

## lower_inc

lower_inc / upper_inc / lower_inf / upper_inf，分别测试左闭、右闭、左无界、右无界。空范围返回 false。

- `lower_inc(anyrange) → boolean`
- `lower_inc(anymultirange) → boolean`

目录重载（参数 → 返回）

- `lower_inc(anymultirange) → boolean`
- `lower_inc(anyrange) → boolean`

例如 `lower_inc(int4range(3,7))`。该样例得到 `t`。

## lower_inf

lower_inc / upper_inc / lower_inf / upper_inf，分别测试左闭、右闭、左无界、右无界。空范围返回 false。

- `lower_inf(anyrange) → boolean`
- `lower_inf(anymultirange) → boolean`

目录重载（参数 → 返回）

- `lower_inf(anymultirange) → boolean`
- `lower_inf(anyrange) → boolean`

例如 `lower_inf(int4range(3,7))`。该样例得到 `f`。

## multirange

将单个范围提升为同族的多范围。

- `multirange(anyrange) → anymultirange`

目录重载（参数 → 返回）

- `multirange(anyrange) → anymultirange`

例如 `multirange(int4range(3,7))`。该样例得到 `{[3,7)}`。

## range_merge

取包住输入的最小连续范围，可能覆盖原本空缺的部分。

- `range_merge(anyrange, anyrange) → anyrange`
- `range_merge(anymultirange) → anyrange`

目录重载（参数 → 返回）

- `range_merge(anymultirange) → anyrange`
- `range_merge(anyrange, anyrange) → anyrange`

例如 `range_merge(int4range(3,7),int4range(9,12))`。该样例得到 `[3,12)`。

## unnest

按升序展开多范围的各个连续范围。

- `unnest(anymultirange) → setof anyrange`

目录重载（参数 → 返回）

- `unnest(anymultirange) → SETOF anyrange`

例如 `unnest(int4multirange(int4range(3,7),int4range(9,12)))`。该样例得到 `[3,7)、[9,12)`。

## upper

取范围或多范围的最左、最右端点。空范围或该端无界时返回 NULL。

- `upper(anyrange) → anyelement`
- `upper(anymultirange) → anyelement`

目录重载（参数 → 返回）

- `upper(anymultirange) → anyelement`
- `upper(anyrange) → anyelement`

例如 `upper(int4range(3,7))`。该样例得到 `7`。

## upper_inc

lower_inc / upper_inc / lower_inf / upper_inf，分别测试左闭、右闭、左无界、右无界。空范围返回 false。

- `upper_inc(anyrange) → boolean`
- `upper_inc(anymultirange) → boolean`

目录重载（参数 → 返回）

- `upper_inc(anymultirange) → boolean`
- `upper_inc(anyrange) → boolean`

例如 `upper_inc(int4range(3,7))`。该样例得到 `f`。

## upper_inf

lower_inc / upper_inc / lower_inf / upper_inf，分别测试左闭、右闭、左无界、右无界。空范围返回 false。

- `upper_inf(anyrange) → boolean`
- `upper_inf(anymultirange) → boolean`

目录重载（参数 → 返回）

- `upper_inf(anymultirange) → boolean`
- `upper_inf(anyrange) → boolean`

例如 `upper_inf(int4range(3,7))`。该样例得到 `f`。

## 运算符与谓词

- `anyrange @> anyrange → boolean`
- `anyrange @> anyelement → boolean`
- `anyrange <@ anyrange → boolean`
- `anyelement <@ anyrange → boolean`
- `anyrange && anyrange → boolean`
- `anyrange << anyrange → boolean`
- `anyrange >> anyrange → boolean`
- `anyrange &< anyrange → boolean`
- `anyrange &> anyrange → boolean`
- `anyrange -|- anyrange → boolean`
- `anyrange + anyrange → anyrange`
- `anyrange * anyrange → anyrange`
- `anyrange - anyrange → anyrange`
- `anymultirange @> anymultirange → boolean`
- `anymultirange @> anyrange → boolean`
- `anymultirange @> anyelement → boolean`
- `anyrange @> anymultirange → boolean`
- `anymultirange <@ anymultirange → boolean`
- `anymultirange <@ anyrange → boolean`
- `anyrange <@ anymultirange → boolean`
- `anyelement <@ anymultirange → boolean`
- `anymultirange && anymultirange → boolean`
- `anymultirange && anyrange → boolean`
- `anyrange && anymultirange → boolean`
- `anymultirange << anymultirange → boolean`
- `anymultirange << anyrange → boolean`
- `anyrange << anymultirange → boolean`
- `anymultirange >> anymultirange → boolean`
- `anymultirange >> anyrange → boolean`
- `anyrange >> anymultirange → boolean`
- `anymultirange &< anymultirange → boolean`
- `anymultirange &< anyrange → boolean`
- `anyrange &< anymultirange → boolean`
- `anymultirange &> anymultirange → boolean`
- `anymultirange &> anyrange → boolean`
- `anyrange &> anymultirange → boolean`
- `anymultirange -|- anymultirange → boolean`
- `anymultirange -|- anyrange → boolean`
- `anyrange -|- anymultirange → boolean`
- `anymultirange + anymultirange → anymultirange`
- `anymultirange * anymultirange → anymultirange`
- `anymultirange - anymultirange → anymultirange`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-range.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
