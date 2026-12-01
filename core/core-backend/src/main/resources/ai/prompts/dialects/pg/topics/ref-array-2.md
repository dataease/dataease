# 数组与下标 · unnest 至 运算符与谓词

> 构造、展开、计数或修改数组值时读。

空数组用 ARRAY[]::integer[] 明确元素类型。查询从 array_lower 取得真实下界再选择下标。

## unnest

按存储顺序展开数组为行。FROM 中多个数组并列展开，较短数组后补 NULL。

- `unnest(anyarray) → setof anyelement`
- `unnest(anyarray, anyarray [, ... ]) → setof anyelement, anyelement [, ... ]`

目录重载（参数 → 返回）

- `unnest(anyarray) → SETOF anyelement`

例如 `unnest(ARRAY[2,4,6])`。该样例得到 `2、4、6`。

## 运算符与谓词

- `anyarray @> anyarray → boolean`
- `anyarray <@ anyarray → boolean`
- `anyarray && anyarray → boolean`
- `anycompatiblearray || anycompatiblearray → anycompatiblearray`
- `anycompatible || anycompatiblearray → anycompatiblearray`
- `anycompatiblearray || anycompatible → anycompatiblearray`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-array.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
