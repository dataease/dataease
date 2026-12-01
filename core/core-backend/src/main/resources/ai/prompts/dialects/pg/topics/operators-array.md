# 数组与下标的运算符重载

> 按符号和左右操作数类型选择数组与下标操作符时读。

空数组用 ARRAY[]::integer[] 明确元素类型。查询从 array_lower 取得真实下界再选择下标。

## &&

- `anyarray && anyarray → boolean`　检查重叠。

例如 `SELECT ARRAY[2,4] && ARRAY[2,4]` 得到 `t`。

## <

- `anyarray < anyarray → boolean`　小于。

例如 `SELECT ARRAY[2,4] < ARRAY[2,4]` 得到 `f`。

## <=

- `anyarray <= anyarray → boolean`　小于等于。

例如 `SELECT ARRAY[2,4] <= ARRAY[2,4]` 得到 `t`。

## <>

- `anyarray <> anyarray → boolean`　不相等。

例如 `SELECT ARRAY[2,4] <> ARRAY[2,4]` 得到 `f`。

## <@

- `anyarray <@ anyarray → boolean`　被右操作数包含。

例如 `SELECT ARRAY[2,4] <@ ARRAY[2,4]` 得到 `t`。

## =

- `anyarray = anyarray → boolean`　相等。

例如 `SELECT ARRAY[2,4] = ARRAY[2,4]` 得到 `t`。

## >

- `anyarray > anyarray → boolean`　大于。

例如 `SELECT ARRAY[2,4] > ARRAY[2,4]` 得到 `f`。

## >=

- `anyarray >= anyarray → boolean`　大于等于。

例如 `SELECT ARRAY[2,4] >= ARRAY[2,4]` 得到 `t`。

## @>

- `anyarray @> anyarray → boolean`　包含右操作数。

例如 `SELECT ARRAY[2,4] @> ARRAY[2,4]` 得到 `t`。

## ||

- `anycompatiblearray || anycompatible → anycompatiblearray`　在数组末尾添加元素。
- `anycompatible || anycompatiblearray → anycompatiblearray`　在数组前部添加元素。
- `anycompatiblearray || anycompatiblearray → anycompatiblearray`　顺序拼接。

例如 `SELECT ARRAY[2,4] || 8::int` 得到 `{2,4,8}`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)
