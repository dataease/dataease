# 范围与多范围的运算符重载

> 按符号和左右操作数类型选择范围与多范围操作符时读。

无界、空范围和 SQL NULL 各有独立含义。range 并/差要求结果连续。需保留多个区段时先转为 multirange。

## &&

- `anyrange && anymultirange → boolean`　检查重叠。
- `anymultirange && anyrange → boolean`　检查重叠。
- `anymultirange && anymultirange → boolean`　检查重叠。
- `anyrange && anyrange → boolean`　检查重叠。

例如 `SELECT int4range(2,4) && int4multirange(int4range(2,4))` 得到 `t`。

## &<

- `anyrange &< anymultirange → boolean`　重叠或位于左侧。
- `anymultirange &< anyrange → boolean`　重叠或位于左侧。
- `anymultirange &< anymultirange → boolean`　重叠或位于左侧。
- `anyrange &< anyrange → boolean`　重叠或位于左侧。

例如 `SELECT int4range(2,4) &< int4multirange(int4range(2,4))` 得到 `t`。

## &>

- `anyrange &> anymultirange → boolean`　重叠或位于右侧。
- `anyrange &> anyrange → boolean`　重叠或位于右侧。
- `anymultirange &> anyrange → boolean`　重叠或位于右侧。
- `anymultirange &> anymultirange → boolean`　重叠或位于右侧。

例如 `SELECT int4range(2,4) &> int4multirange(int4range(2,4))` 得到 `t`。

## *

- `anyrange * anyrange → anyrange`　交集。
- `anymultirange * anymultirange → anymultirange`　交集。

例如 `SELECT int4range(2,4) * int4range(2,4)` 得到 `[2,4)`。

## +

- `anyrange + anyrange → anyrange`　并集。
- `anymultirange + anymultirange → anymultirange`　并集。

例如 `SELECT int4range(2,4) + int4range(2,4)` 得到 `[2,4)`。

例如 `SELECT int4multirange(int4range(1,3)) + int4multirange(int4range(5,7))`。多范围能表示不连续的并集，结果为 `{[1,3),[5,7)}`。单范围的并集必须连续。

## -

- `anyrange - anyrange → anyrange`　差集。
- `anymultirange - anymultirange → anymultirange`　差集。

例如 `SELECT int4range(2,4) - int4range(2,4)` 得到 `empty`。

例如 `SELECT int4multirange(int4range(1,8)) - int4multirange(int4range(3,5))`。多范围允许中间出现缺口，结果为 `{[1,3),[5,8)}`。

## -|-

- `anyrange -|- anyrange → boolean`　检查是否相邻。
- `anyrange -|- anymultirange → boolean`　检查是否相邻。
- `anymultirange -|- anyrange → boolean`　检查是否相邻。
- `anymultirange -|- anymultirange → boolean`　检查是否相邻。

例如 `SELECT int4range(2,4) -|- int4range(2,4)` 得到 `f`。

## <

- `anymultirange < anymultirange → boolean`　小于。
- `anyrange < anyrange → boolean`　小于。

例如 `SELECT int4multirange(int4range(2,4)) < int4multirange(int4range(2,4))` 得到 `f`。

## <<

- `anyrange << anyrange → boolean`　严格在左侧。
- `anyrange << anymultirange → boolean`　严格在左侧。
- `anymultirange << anyrange → boolean`　严格在左侧。
- `anymultirange << anymultirange → boolean`　严格在左侧。

例如 `SELECT int4range(2,4) << int4range(2,4)` 得到 `f`。

## <=

- `anymultirange <= anymultirange → boolean`　小于等于。
- `anyrange <= anyrange → boolean`　小于等于。

例如 `SELECT int4multirange(int4range(2,4)) <= int4multirange(int4range(2,4))` 得到 `t`。

## <>

- `anymultirange <> anymultirange → boolean`　不相等。
- `anyrange <> anyrange → boolean`　不相等。

例如 `SELECT int4multirange(int4range(2,4)) <> int4multirange(int4range(2,4))` 得到 `f`。

## <@

- `anyelement <@ anymultirange → boolean`　被右操作数包含。
- `anyrange <@ anymultirange → boolean`　被右操作数包含。
- `anymultirange <@ anymultirange → boolean`　被右操作数包含。
- `anyelement <@ anyrange → boolean`　被右操作数包含。
- `anyrange <@ anyrange → boolean`　被右操作数包含。
- `anymultirange <@ anyrange → boolean`　被右操作数包含。

例如 `SELECT 8::int <@ int4multirange(int4range(2,4))` 得到 `f`。

## =

- `anymultirange = anymultirange → boolean`　相等。
- `anyrange = anyrange → boolean`　相等。

例如 `SELECT int4multirange(int4range(2,4)) = int4multirange(int4range(2,4))` 得到 `t`。

## >

- `anymultirange > anymultirange → boolean`　大于。
- `anyrange > anyrange → boolean`　大于。

例如 `SELECT int4multirange(int4range(2,4)) > int4multirange(int4range(2,4))` 得到 `f`。

## >=

- `anymultirange >= anymultirange → boolean`　大于等于。
- `anyrange >= anyrange → boolean`　大于等于。

例如 `SELECT int4multirange(int4range(2,4)) >= int4multirange(int4range(2,4))` 得到 `t`。

## >>

- `anyrange >> anyrange → boolean`　严格在右侧。
- `anyrange >> anymultirange → boolean`　严格在右侧。
- `anymultirange >> anyrange → boolean`　严格在右侧。
- `anymultirange >> anymultirange → boolean`　严格在右侧。

例如 `SELECT int4range(2,4) >> int4range(2,4)` 得到 `f`。

## @>

- `anymultirange @> anyelement → boolean`　包含右操作数。
- `anymultirange @> anyrange → boolean`　包含右操作数。
- `anymultirange @> anymultirange → boolean`　包含右操作数。
- `anyrange @> anyelement → boolean`　包含右操作数。
- `anyrange @> anyrange → boolean`　包含右操作数。
- `anyrange @> anymultirange → boolean`　包含右操作数。

例如 `SELECT int4multirange(int4range(2,4)) @> 3` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)
