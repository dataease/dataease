# 数值计算（ABS 至 CBRT）

> 舍入、幂、对数、角度或双曲函数计算，或查询 ABS、ACOS、ACOSH、ASIN、ASINH、ATAN、ATAN2、ATANH、CBRT 时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## ABS

绝对值；零返回零。

形式：`ABS(numeric)`。

实测 `ABS(2)` → `2`（INTEGER）。

实测 `ABS(INTERVAL '1' DAY)` → `+1`（INTERVAL_DAY）。

## ACOS

反余弦，结果为弧度。

形式：`ACOS(numeric)`。

实测 `ACOS(0.5)` → `1.0471975511965979`（DOUBLE）。

## ACOSH

反双曲余弦。

形式：`ACOSH(numeric)`。

实测 `ACOSH(2)` → `1.3169578969248166`（DOUBLE）。

## ASIN

反正弦，结果为弧度。

形式：`ASIN(numeric)`。

实测 `ASIN(0.5)` → `0.5235987755982989`（DOUBLE）。

## ASINH

反双曲正弦。

形式：`ASINH(numeric)`。

实测 `ASINH(2)` → `1.4436354751788103`（DOUBLE）。

## ATAN

反正切，结果为弧度。

形式：`ATAN(numeric)`。

实测 `ATAN(2)` → `1.1071487177940904`（DOUBLE）。

## ATAN2

两坐标的四象限反正切，结果为弧度。

形式：`ATAN2(numeric, numeric)`。

实测 `ATAN2(2, 2)` → `0.7853981633974483`（DOUBLE）。

## ATANH

反双曲正切。

形式：`ATANH(numeric)`。

实测 `ATANH(0.5)` → `0.5493061443340548`（DOUBLE）。

## CBRT

实数立方根。

形式：`CBRT(numeric)`。

实测 `CBRT(2)` → `1.2599210498948732`（DOUBLE）。
