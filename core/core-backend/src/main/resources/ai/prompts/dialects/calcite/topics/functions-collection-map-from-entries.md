# 数组、映射与多重集（MAP_FROM_ENTRIES 至 STR_TO_MAP）

> 检索集合元素、按位置访问、转换或合并集合；MAP_FROM_ENTRIES、MAP_KEYS、MAP_VALUES、SORT_ARRAY、STR_TO_MAP时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## MAP_FROM_ENTRIES

将键值对的行数组转成映射。

形式：`MAP_FROM_ENTRIES(arrayOfRows)`。

实测 `MAP_FROM_ENTRIES(ARRAY[ROW('a',2)])` → `{a=2}`（(CHAR(1), INTEGER) MAP）。

## MAP_KEYS

返回映射中所有键的数组。

形式：`MAP_KEYS(map)`。

实测 `MAP_KEYS(MAP['a',2])` → `[a]`（CHAR(1) ARRAY）。

## MAP_VALUES

返回映射中所有值的数组。

形式：`MAP_VALUES(map)`。

实测 `MAP_VALUES(MAP['a',2])` → `[2]`（INTEGER ARRAY）。

## SORT_ARRAY

按元素值排序数组。

形式：`SORT_ARRAY(array [, ascendingOrder])`。

实测 `SORT_ARRAY(ARRAY[2,3])` → `[2, 3]`（INTEGER ARRAY）。

## STR_TO_MAP

按键值对分隔符和键值分隔符把文本拆成映射。

形式：`STR_TO_MAP(string [, stringDelimiter [, keyValueDelimiter]])`。

实测 `STR_TO_MAP('abc', 'abc', 'abc')` → `{=null}`（(CHAR(3), CHAR(3)) MAP）。
