# 数值计算（RAND 至 SQRT）

> 舍入、幂、对数、角度或双曲函数计算，或查询 RAND、RAND_INTEGER、ROUND、SEC、SECH、SIGN、SIN、SINH、SQRT 时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## RAND

产生伪随机小数，可传种子；结果随执行变化。

形式：`RAND([seed])`。

实测 `RAND()` → `伪随机结果`（DOUBLE）。

## RAND_INTEGER

给定上界内产生伪随机整数，上界本身不包括在内。

形式：`RAND_INTEGER([seed,] numeric)`。

实测 `RAND_INTEGER(7,10)` → `伪随机结果`（INTEGER）。

## ROUND

按指定小数位四舍五入，省略位数取整数。

形式：`ROUND(numeric1 [, numeric2])`。

实测 `ROUND(2, 2)` → `2`（INTEGER）。

## SEC

正割。

形式：`SEC(numeric)`。

实测 `SEC(2)` → `-2.402997961722381`（DOUBLE）。

## SECH

双曲正割。

形式：`SECH(numeric)`。

实测 `SECH(2)` → `0.2658022288340797`（DOUBLE）。

## SIGN

取数值符号，结果为 -1、0 或 1。

形式：`SIGN(numeric)`。

实测 `SIGN(2)` → `1`（INTEGER）。

## SIN

角度以弧度计，求正弦。

形式：`SIN(numeric)`。

实测 `SIN(2)` → `0.9092974268256817`（DOUBLE）。

## SINH

双曲正弦。

形式：`SINH(numeric)`。

实测 `SINH(2)` → `3.626860407847019`（DOUBLE）。

## SQRT

非负实数的平方根。

形式：`SQRT(numeric)`。

实测 `SQRT(2)` → `1.4142135623730951`（DOUBLE）。
