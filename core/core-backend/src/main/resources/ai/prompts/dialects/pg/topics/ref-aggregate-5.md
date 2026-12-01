# 聚合与有序集合 · var_samp 至 xmlagg

> 汇总分组、统计分布或计算假设排名时读。

常规聚合在每组计算一次。FILTER 决定参与行，聚合内 ORDER BY 决定输入顺序。WITHIN GROUP 包含排序表达式。聚合可用的列与整组行有关。

## var_samp

方差。variance 是样本版本别名。样本版本至少需要两条非空观测。

- `var_samp(numeric_type) double precision for real or double precision, otherwise numeric`

目录重载（参数 → 返回）

- `var_samp(bigint) → numeric`
- `var_samp(float8) → float8`
- `var_samp(integer) → numeric`
- `var_samp(numeric) → numeric`
- `var_samp(real) → float8`
- `var_samp(smallint) → numeric`

例如 `SELECT var_samp(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `50.0000000000000000`。

## variance

方差。variance 是样本版本别名。样本版本至少需要两条非空观测。

- `variance(numeric_type) double precision for real or double precision, otherwise numeric`

目录重载（参数 → 返回）

- `variance(bigint) → numeric`
- `variance(float8) → float8`
- `variance(integer) → numeric`
- `variance(numeric) → numeric`
- `variance(real) → float8`
- `variance(smallint) → numeric`

例如 `SELECT variance(v) FROM (VALUES (10),(20)) AS t(v)`。该样例得到 `50.0000000000000000`。

## xmlagg

按聚合顺序串接非空 XML 片段。

- `xmlagg(xml ORDER BY input_sort_columns) → xml`

目录重载（参数 → 返回）

- `xmlagg(xml) → xml`

例如 `SELECT xmlagg(xmlelement(name v,v)) FROM (VALUES (10),(20)) AS t(v)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-aggregate.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
