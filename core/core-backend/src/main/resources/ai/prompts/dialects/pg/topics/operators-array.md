# 数组与下标的运算符重载

> 判断数组包含、数组交集是否为空，或用 || 拼接数组时读。

空数组用 ARRAY[]::integer[] 明确元素类型。查询从 array_lower 取得真实下界再选择下标。

{{shared:pg/array-operators}}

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
