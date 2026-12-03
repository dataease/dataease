# 类型转换与列类型 · NUMERIC Type 至 TIME Type

> 需要类型转换与列类型的签名、输入条件或返回值时读。NUMERIC Type、REAL Type、DOUBLE PRECISION Type、DECFLOAT Type、DATE Type、TIME Type。

## NUMERIC Type

`{ NUMERIC | DECIMAL | DEC } [ ( precisionInt [ , scaleInt ] ) ]`

定点十进制，声明总精度与小数位。

示例 `CAST(42.518 AS DECIMAL(6,2))`。本例返回 `DECIMAL`，`42.52`。

## REAL Type

`REAL | FLOAT ( precisionInt )`

单精度近似浮点，FLOAT(p) 在 p 不超过 24 时选用。兼容名 FLOAT4。

示例 `CAST(0.5 AS REAL)`。本例返回 `REAL`，`0.5`。

## DOUBLE PRECISION Type

`DOUBLE PRECISION | FLOAT [ ( precisionInt ) ]`

双精度近似浮点，FLOAT(p) 在 p 大于 24 时选用。兼容名 DOUBLE FLOAT8。

示例 `CAST(0.5 AS DOUBLE PRECISION)`。本例返回 `DOUBLE PRECISION`，`0.5`。

## DECFLOAT Type

`DECFLOAT [ ( precisionInt ) ]`

十进制浮点，可声明有效数字位数。

示例 `CAST(1.23 AS DECFLOAT(10))`。本例返回 `DECFLOAT`，`1.23`。

## DATE Type

`DATE`

不带时间或偏移的日历日。

示例 `CAST('2024-02-29' AS DATE)`。本例返回 `DATE`，`2024-02-29`。

## TIME Type

`TIME [ ( precisionInt ) ] [ WITHOUT TIME ZONE ]`

不带偏移的钟表时间。

示例 `CAST('23:59:02.123' AS TIME(3))`。本例返回 `TIME`，`23:59:02.123`。
