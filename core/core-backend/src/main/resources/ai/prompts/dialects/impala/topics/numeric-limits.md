# Impala 数值范围、精度与等宽分桶

> 在 Apache Impala 4.5.0 判断浮点特殊值、整数上下限或检查十进制精度和桶号时读。

## WIDTH_BUCKET

将值分到给定范围的等宽桶。下界以下返回 0，上界及以上返回桶数加 1。

`(DECIMAL, DECIMAL, DECIMAL, INT)` → `BIGINT`

示例 `WIDTH_BUCKET(CAST(4 AS DECIMAL(6,1)), 0, 10, 5)`

## PRECISION

返回十进制类型声明的总位数。

`(DECIMAL)` → `INT`

示例 `PRECISION(CAST(4 AS DECIMAL(6,1)))`

## SCALE

返回十进制类型声明的小数位数。

`(DECIMAL)` → `INT`

示例 `SCALE(CAST(4 AS DECIMAL(6,1)))`

## IS_NAN

判断是否为浮点 NaN。

`(DOUBLE)` → `BOOLEAN`

示例 `IS_NAN(1.0)`

## IS_INF

判断是否为浮点无穷大。

`(DOUBLE)` → `BOOLEAN`

示例 `IS_INF(1.0)`

## MIN_TINYINT

返回 TINYINT 的有符号整数下界。

`()` → `TINYINT`

示例 `MIN_TINYINT()`

## MAX_TINYINT

返回 TINYINT 的有符号整数上界。

`()` → `TINYINT`

示例 `MAX_TINYINT()`

## MIN_SMALLINT

返回 SMALLINT 的有符号整数下界。

`()` → `SMALLINT`

示例 `MIN_SMALLINT()`

## MAX_SMALLINT

返回 SMALLINT 的有符号整数上界。

`()` → `SMALLINT`

示例 `MAX_SMALLINT()`

## MIN_INT

返回 INT 的有符号整数下界。

`()` → `INT`

示例 `MIN_INT()`

## MAX_INT

返回 INT 的有符号整数上界。

`()` → `INT`

示例 `MAX_INT()`

## MIN_BIGINT

返回 BIGINT 的有符号整数下界。

`()` → `BIGINT`

示例 `MIN_BIGINT()`

## MAX_BIGINT

返回 BIGINT 的有符号整数上界。

`()` → `BIGINT`

示例 `MAX_BIGINT()`
