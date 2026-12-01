# 数值计算（FLOOR 至 RADIANS）

> 舍入、幂、对数、角度或双曲函数计算，或查询 FLOOR、LN、LOG、LOG10、MOD、PI、POW、POWER、RADIANS 时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## FLOOR

数值向下取整；日期时间按给定单位向下截断。

形式：`FLOOR(numeric)`；`FLOOR(datetime TO timeUnit)`；`FLOOR(value)`。

实测 `FLOOR(2)` → `2`（INTEGER）。

实测 `FLOOR(DATE '2025-01-09' TO MONTH)` → `2025-01-01`（DATE）。

实测 `FLOOR(TIME '12:30:00' TO MONTH)` → `12:29:59`（TIME）。

实测 `FLOOR(TIMESTAMP '2025-01-09 12:30:00' TO MONTH)` → `2025-01-01 00:00:00`（
TIMESTAMP）。

## LN

自然对数。

形式：`LN(numeric)`。

实测 `LN(2)` → `0.6931471805599453`（DOUBLE）。

## LOG

本宿主实测 LOG(100,10)=2.0，LOG(10,100)=0.5；这个命中重载的第一个参数是真数，第二个参数是底数。

形式：`LOG(numeric1 [, numeric2])`。

实测 `LOG(100,10)` → `2.0`（DOUBLE）。

## LOG10

常用对数，以 10 为底。

形式：`LOG10(numeric)`。

实测 `LOG10(2)` → `0.30102999566398114`（DOUBLE）。

## MOD

第一个数除以第二个数的余数。

形式：`MOD(numeric1, numeric2)`。

实测 `MOD(2, 2)` → `0`（INTEGER）。

## PI

圆周率近似值。

形式：`PI()`。

实测 `PI` → `3.141592653589793`（DOUBLE）。

## POW

底数的指定次幂。

形式：`POW(numeric1, numeric2)`。

实测 `POW(2, 2)` → `4.0`（DOUBLE）。

## POWER

底数的指定次幂。

形式：`POWER(numeric1, numeric2)`。

实测 `POWER(2, 2)` → `4.0`（DOUBLE）。

## RADIANS

角度换算为弧度。

形式：`RADIANS(numeric)`。

实测 `RADIANS(2)` → `0.03490658503988659`（DOUBLE）。
