# 数组、映射与多重集（ARRAY_INTERSECT 至 ARRAY_REPEAT）

> 检索集合元素、按位置访问、转换或合并集合。查 ARRAY_INTERSECT、ARRAY_JOIN、ARRAY_LENGTH、ARRAY_MAX、ARRAY_MIN、ARRAY_POSITION、ARRAY_PREPEND、ARRAY_REMOVE、ARRAY_REPEAT时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## ARRAY_INTERSECT

求两个数组共有的元素，返回去重的数组。

形式：`ARRAY_INTERSECT(array1, array2)`。

实测 `ARRAY_INTERSECT(ARRAY[2,3],ARRAY[3])` → `[3]`（INTEGER ARRAY）。

## ARRAY_JOIN

按分隔符连接数组内元素，核对 NULL 处理参数。

形式：`ARRAY_JOIN(array, delimiter [, nullText])`。

实测 `ARRAY_JOIN(ARRAY['a','b'],',')` → `a,b`（VARCHAR）。

## ARRAY_LENGTH

得到数组元素个数。

形式：`ARRAY_LENGTH(array)`。

实测 `ARRAY_LENGTH(ARRAY[2,3])` → `2`（INTEGER）。

## ARRAY_MAX

返回数组内最大的非空元素。

形式：`ARRAY_MAX(array)`。

实测 `ARRAY_MAX(ARRAY[2,3])` → `3`（INTEGER）。

## ARRAY_MIN

返回数组内最小的非空元素。

形式：`ARRAY_MIN(array)`。

实测 `ARRAY_MIN(ARRAY[2,3])` → `2`（INTEGER）。

## ARRAY_POSITION

返回首个匹配元素从 1 开始的位置。

形式：`ARRAY_POSITION(array, element)`。

实测 `ARRAY_POSITION(ARRAY[2,3],3)` → `2`（BIGINT）。

## ARRAY_PREPEND

将新元素放在数组首位，返回新数组。

形式：`ARRAY_PREPEND(array, element)`。

实测 `ARRAY_PREPEND(ARRAY[2,3],5)` → `[5, 2, 3]`（INTEGER ARRAY）。

## ARRAY_REMOVE

移除数组中匹配的元素。

形式：`ARRAY_REMOVE(array, element)`。

实测 `ARRAY_REMOVE(ARRAY[2,3],3)` → `[2]`（INTEGER ARRAY）。

## ARRAY_REPEAT

元素在前、次数在后。数值样本可执行；当前包的字符串样本在代码生成阶段失败。

形式：`ARRAY_REPEAT(element, count)`。

实测 `ARRAY_REPEAT(2,3)` → `[2, 2, 2]`（INTEGER ARRAY）。
