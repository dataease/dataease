# Impala 按位运算与位移

> 在 Apache Impala 4.5.0 操作位掩码、统计置位、旋转或移位时读。

## BITAND

两个整数逐位与。

`(TINYINT, TINYINT)` → `TINYINT`。`(SMALLINT, SMALLINT)` → `SMALLINT`。`(INT, INT)` → `INT`。`(BIGINT, BIGINT)` → `BIGINT`

示例 `BITAND(6, 3)`

## BITOR

两个整数逐位或。

`(TINYINT, TINYINT)` → `TINYINT`。`(SMALLINT, SMALLINT)` → `SMALLINT`。`(INT, INT)` → `INT`。`(BIGINT, BIGINT)` → `BIGINT`

示例 `BITOR(6, 3)`

## BITXOR

两个整数逐位异或。

`(TINYINT, TINYINT)` → `TINYINT`。`(SMALLINT, SMALLINT)` → `SMALLINT`。`(INT, INT)` → `INT`。`(BIGINT, BIGINT)` → `BIGINT`

示例 `BITXOR(6, 3)`

## BITNOT

对指定宽度的整数按位取反。

`(TINYINT)` → `TINYINT`。`(SMALLINT)` → `SMALLINT`。`(INT)` → `INT`。`(BIGINT)` → `BIGINT`

示例 `BITNOT(CAST(3 AS TINYINT))`

## COUNTSET

统计 1 位数，可传 0 统计该整数类型宽度内的 0 位。

`(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(TINYINT, INT)` / `(SMALLINT, INT)` / `(INT, INT)` / `(BIGINT, INT)` → `INT`

示例 `COUNTSET(7)`

## GETBIT

从最低位的下标 0 起读取某一位。

`(TINYINT, INT)` / `(SMALLINT, INT)` / `(INT, INT)` / `(BIGINT, INT)` → `TINYINT`

示例 `GETBIT(5, 2)`

## SETBIT

设置某一位，第三个参数可指定 0 或 1。

`(TINYINT, INT)` / `(TINYINT, INT, INT)` → `TINYINT`。`(SMALLINT, INT)` / `(SMALLINT, INT, INT)` → `SMALLINT`。`(INT, INT)` / `(INT, INT, INT)` → `INT`。`(BIGINT, INT)` / `(BIGINT, INT, INT)` → `BIGINT`

示例 `SETBIT(4, 0)`

## ROTATELEFT

按该整数类型位宽向左循环移位。

`(TINYINT, INT)` → `TINYINT`。`(SMALLINT, INT)` → `SMALLINT`。`(INT, INT)` → `INT`。`(BIGINT, INT)` → `BIGINT`

示例 `ROTATELEFT(CAST(1 AS TINYINT), 1)`

## ROTATERIGHT

按该整数类型位宽向右循环移位。

`(TINYINT, INT)` → `TINYINT`。`(SMALLINT, INT)` → `SMALLINT`。`(INT, INT)` → `INT`。`(BIGINT, INT)` → `BIGINT`

示例 `ROTATERIGHT(CAST(1 AS TINYINT), 1)`

## SHIFTLEFT

左移给定位数。

`(TINYINT, INT)` → `TINYINT`。`(SMALLINT, INT)` → `SMALLINT`。`(INT, INT)` → `INT`。`(BIGINT, INT)` → `BIGINT`

示例 `SHIFTLEFT(3, 1)`

## SHIFTRIGHT

右移给定位数。

`(TINYINT, INT)` → `TINYINT`。`(SMALLINT, INT)` → `SMALLINT`。`(INT, INT)` → `INT`。`(BIGINT, INT)` → `BIGINT`

示例 `SHIFTRIGHT(8, 1)`
