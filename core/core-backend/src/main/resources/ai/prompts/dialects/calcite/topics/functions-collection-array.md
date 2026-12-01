# 数组、映射与多重集（ARRAY 至 ARRAY_EXCEPT）

> 检索集合元素、按位置访问、转换或合并集合。查 ARRAY、ARRAYS_OVERLAP、ARRAYS_ZIP、ARRAY_APPEND、ARRAY_COMPACT、ARRAY_CONCAT、ARRAY_CONTAINS、ARRAY_DISTINCT、ARRAY_EXCEPT时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## ARRAY

构造数组，注意函数形式与方括号构造器的差异。

形式：`ARRAY(expr [, expr]*)`。

实测 `ARRAY(2, 2)` → `[2, 2]`（INTEGER ARRAY）。

## ARRAYS_OVERLAP

若两数组共享非空元素则为 TRUE。没有交集而存在 NULL 时可能得到 NULL。

形式：`ARRAYS_OVERLAP(array1, array2)`。

实测 `ARRAYS_OVERLAP(ARRAY[2,3],ARRAY[3,4])` → `true`（BOOLEAN）。

## ARRAYS_ZIP

按数组位置对齐元素并组合为行的数组。

形式：`ARRAYS_ZIP(array [, array]*)`。

实测 `ARRAYS_ZIP(ARRAY[2,3],ARRAY[4,5])` → `[{2, 4}, {3, 5}]`（RecordType(INTEGER
0, INTEGER 1) ARRAY）。

## ARRAY_APPEND

向末尾追加一个元素，返回同元素类型的数组。

形式：`ARRAY_APPEND(array, element)`。

实测 `ARRAY_APPEND(ARRAY[2,3],5)` → `[2, 3, 5]`（INTEGER ARRAY）。

## ARRAY_COMPACT

移除数组内的 NULL 元素。

形式：`ARRAY_COMPACT(array)`。

实测 `ARRAY_COMPACT(ARRAY[2,3])` → `[2, 3]`（INTEGER ARRAY）。

## ARRAY_CONCAT

按参数次序连接数组。

形式：`ARRAY_CONCAT(array [, array]*)`。

实测 `ARRAY_CONCAT(ARRAY[2,3],ARRAY[4])` → `[2, 3, 4]`（INTEGER ARRAY）。

## ARRAY_CONTAINS

检查元素是否出现在数组中。

形式：`ARRAY_CONTAINS(array, element)`。

实测 `ARRAY_CONTAINS(ARRAY[2,3],2)` → `true`（BOOLEAN）。

## ARRAY_DISTINCT

去除数组中的重复元素。

形式：`ARRAY_DISTINCT(array)`。

实测 `ARRAY_DISTINCT(ARRAY[2,3])` → `[2, 3]`（INTEGER ARRAY）。

## ARRAY_EXCEPT

求左数组有而右数组没有的元素，返回去重的数组。

形式：`ARRAY_EXCEPT(array1, array2)`。

实测 `ARRAY_EXCEPT(ARRAY[2,3],ARRAY[3])` → `[2]`（INTEGER ARRAY）。
