# 类型转换与列类型 · GEOMETRY Type 至 ROW Type

> 需要类型转换与列类型的签名、输入条件或返回值时读。GEOMETRY Type、JSON Type、UUID Type、ARRAY Type、ROW Type。

## GEOMETRY Type

`GEOMETRY [({ GEOMETRY | { POINT | LINESTRING | POLYGON | MULTIPOINT | MULTILINESTRING | MULTIPOLYGON | GEOMETRYCOLLECTION } [Z|M|ZM]} [, sridInt] )]`

限定几何类别和可选空间参考编号，复杂运算另需核对组件。

示例 `CAST('POINT (2 4)' AS GEOMETRY(POINT))`。本例返回 `GEOMETRY(POINT)`，`POINT (2 4)`。

## JSON Type

`JSON [(lengthInt)]`

存放 JSON 结构，普通字符串转 JSON 是 JSON 字符串，解析对象使用 JSON 字面量或 FORMAT JSON。

示例 `CAST(JSON '[2,4]' AS JSON)`。本例返回 `JSON`，`[2,4]`。

## UUID Type

`UUID`

保存 128 位唯一标识。

示例 `CAST('00000000-0000-0000-0000-000000000042' AS UUID)`。本例返回 `UUID`，`X'00000000000000000000000000000042'`。

## ARRAY Type

`baseDataType ARRAY [ '[' maximumCardinalityInt ']' ]`

同类型数组，可指定允许的最大元素数。

示例 `CAST(ARRAY[3,5] AS INTEGER ARRAY[4])`。本例返回 `INTEGER ARRAY`，`[3, 5]`。

## ROW Type

`ROW (fieldName dataType [,...])`

多个具名成员组成的复合值，每个成员有自己的类型。

示例 `CAST(ROW(3,'ok') AS ROW(n INT,s VARCHAR))`。本例返回 `ROW("n" INTEGER, "s" CHARACTER VARYING)`，`ROW (3, ok)`。
