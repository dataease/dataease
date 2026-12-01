# 窗口分析函数

> 按组排名、前后行与窗口帧取值时读。

使用 OVER ([PARTITION BY ...] ORDER BY ...)。取值函数依赖窗口帧。例如 `row_number() OVER (ORDER BY sale_id)` 从 1 起编号，唯一键使并列行顺序稳定。

## cume_dist

percent_rank / cume_dist，分别给出 (rank-1)/(行数-1) 和截至本同伴组的累计行数占比。单行分区分别为 0、1。

- `cume_dist() → double precision`

目录重载（参数 → 返回）

- `cume_dist() OVER (…) → float8`

例如 `SELECT cume_dist() OVER (ORDER BY v) FROM (VALUES (10),(10),(20)) AS t(v)`。该样例得到 `0.6666666666666666、0.6666666666666666、1`。

## dense_rank

在分区内按排序键排名，同伴同名次。rank 在并列后跳号，dense_rank 连续。

- `dense_rank() → bigint`

目录重载（参数 → 返回）

- `dense_rank() OVER (…) → bigint`

例如 `SELECT dense_rank() OVER (ORDER BY v) FROM (VALUES (10),(10),(20)) AS t(v)`。该样例得到 `1、1、2`。

## first_value

取当前帧首、末或从 1 起第 n 行的值。帧内行数不足时返回 NULL。

- `first_value(value anyelement) → anyelement`

目录重载（参数 → 返回）

- `first_value(anyelement) OVER (…) → anyelement`

例如 `SELECT first_value(v) OVER (ORDER BY v) FROM (VALUES (10),(10),(20)) AS t(v)`。该样例得到 `10、10、10`。

## lag

向前或后取偏移行的值，默认 1 行。越界使用第三参数，默认 NULL。

- `lag(value anycompatible [, offset integer [, default anycompatible ]]) → anycompatible`

目录重载（参数 → 返回）

- `lag(anycompatible, integer, anycompatible) OVER (…) → anycompatible`
- `lag(anyelement) OVER (…) → anyelement`
- `lag(anyelement, integer) OVER (…) → anyelement`

例如 `SELECT lag(v) OVER (ORDER BY v,id) FROM (VALUES (1,10),(2,10),(3,20)) AS t(id,v) ORDER BY v,id`。该样例得到 `NULL、10、10`。

## last_value

取当前帧首、末或从 1 起第 n 行的值。帧内行数不足时返回 NULL。

- `last_value(value anyelement) → anyelement`

目录重载（参数 → 返回）

- `last_value(anyelement) OVER (…) → anyelement`

例如 `SELECT last_value(v) OVER (ORDER BY v) FROM (VALUES (10),(10),(20)) AS t(v)`。该样例得到 `10、10、20`。

## lead

向前或后取偏移行的值，默认 1 行。越界使用第三参数，默认 NULL。

- `lead(value anycompatible [, offset integer [, default anycompatible ]]) → anycompatible`

目录重载（参数 → 返回）

- `lead(anycompatible, integer, anycompatible) OVER (…) → anycompatible`
- `lead(anyelement) OVER (…) → anyelement`
- `lead(anyelement, integer) OVER (…) → anyelement`

例如 `SELECT lead(v) OVER (ORDER BY v,id) FROM (VALUES (1,10),(2,10),(3,20)) AS t(id,v) ORDER BY v,id`。该样例得到 `10、20、NULL`。

## nth_value

取当前帧首、末或从 1 起第 n 行的值。帧内行数不足时返回 NULL。

- `nth_value(value anyelement, n integer) → anyelement`

目录重载（参数 → 返回）

- `nth_value(anyelement, integer) OVER (…) → anyelement`

例如 `SELECT nth_value(v,2) OVER (ORDER BY v) FROM (VALUES (10),(10),(20)) AS t(v)`。该样例得到 `10、10、10`。

## ntile

将有序分区尽可能平均地分为 n 桶，前几桶可多一行。

- `ntile(num_buckets integer) → integer`

目录重载（参数 → 返回）

- `ntile(integer) OVER (…) → integer`

例如 `SELECT ntile(2) OVER (ORDER BY v) FROM (VALUES (10),(10),(20)) AS t(v)`。该样例得到 `1、1、2`。

## percent_rank

percent_rank / cume_dist，分别给出 (rank-1)/(行数-1) 和截至本同伴组的累计行数占比。单行分区分别为 0、1。

- `percent_rank() → double precision`

目录重载（参数 → 返回）

- `percent_rank() OVER (…) → float8`

例如 `SELECT percent_rank() OVER (ORDER BY v) FROM (VALUES (10),(10),(20)) AS t(v)`。该样例得到 `0、0、1`。

## rank

在分区内按排序键排名，同伴同名次。rank 在并列后跳号，dense_rank 连续。

- `rank() → bigint`

目录重载（参数 → 返回）

- `rank() OVER (…) → bigint`

例如 `SELECT rank() OVER (ORDER BY v) FROM (VALUES (10),(10),(20)) AS t(v)`。该样例得到 `1、1、3`。

## row_number

按窗口排序给每行一个连续序号。并列时用唯一排序键确定顺序。

- `row_number() → bigint`

目录重载（参数 → 返回）

- `row_number() OVER (…) → bigint`

例如 `SELECT row_number() OVER (ORDER BY v) FROM (VALUES (10),(10),(20)) AS t(v)`。该样例得到 `1、2、3`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-window.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
