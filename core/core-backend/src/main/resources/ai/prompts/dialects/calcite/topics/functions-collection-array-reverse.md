# 数组、映射与多重集（ARRAY_REVERSE 至 MAP_FROM_ARRAYS）

> 检索集合元素、按位置访问、转换或合并集合；ARRAY_REVERSE、ARRAY_SIZE、ARRAY_TO_STRING、ARRAY_UNION、CARDINALITY、ELEMENT、MAP_CONCAT、MAP_ENTRIES、MAP_FROM_ARRAYS时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## ARRAY_REVERSE

按反向顺序返回数组。

形式：`ARRAY_REVERSE(array)`。

实测 `ARRAY_REVERSE(ARRAY[2,3])` → `[3, 2]`（INTEGER ARRAY）。

## ARRAY_SIZE

得到数组元素个数。

形式：`ARRAY_SIZE(array)`。

实测 `ARRAY_SIZE(ARRAY[2,3])` → `2`（INTEGER）。

## ARRAY_TO_STRING

按分隔符连接数组内元素，核对 NULL 处理参数。

形式：`ARRAY_TO_STRING(array, delimiter [, nullText])`。

实测 `ARRAY_TO_STRING(ARRAY['a','b'],',')` → `a,b`（VARCHAR）。

## ARRAY_UNION

合并两个数组中的元素，返回去重的数组。

形式：`ARRAY_UNION(array1, array2)`。

实测 `ARRAY_UNION(ARRAY[2,3],ARRAY[3,4])` → `[2, 3, 4]`（INTEGER ARRAY）。

## CARDINALITY

返回集合的元素数。

形式：`CARDINALITY(value)`。

实测 `CARDINALITY(MULTISET[2,3])` → `2`（INTEGER）。

## ELEMENT

从单元素集合取值，空集合可返回 NULL，多元素不满足单值条件。

形式：`ELEMENT(value)`。

实测 `ELEMENT(ARRAY[2])` → `2`（INTEGER）。

## MAP_CONCAT

合并映射，遇重复键时按当前库约定处理。

形式：`MAP_CONCAT(map [, map]*)`。

实测 `MAP_CONCAT(MAP['a',2],MAP['b',3])` → `{a=2, b=3}`（(CHAR(1), INTEGER) MAP）。

## MAP_ENTRIES

将映射转成键值对的行数组，每行含键和值。

形式：`MAP_ENTRIES(map)`。

实测 `MAP_ENTRIES(MAP['a',2])` → `[{a, 2}]`（RecordType(CHAR(1) f0, INTEGER f1)
ARRAY）。

## MAP_FROM_ARRAYS

以键和值两个数组构造映射，需对应相同位置。

形式：`MAP_FROM_ARRAYS(array1, array2)`。

实测 `MAP_FROM_ARRAYS(ARRAY[2,3], ARRAY[2,3])` → `{2=2, 3=3}`（(INTEGER, INTEGER)
MAP）。
