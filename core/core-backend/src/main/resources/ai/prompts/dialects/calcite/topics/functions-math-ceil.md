# 数值计算（CEIL 至 EXP）

> 舍入、幂、对数、角度或双曲函数计算，或查询 CEIL、COS、COSH、COT、COTH、CSC、CSCH、DEGREES、EXP 时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## CEIL

数值向上取整；日期时间按给定单位向上对齐。

形式：`CEIL(numeric)`；`CEIL(datetime TO timeUnit)`；`CEIL(value)`。

实测 `CEIL(2)` → `2`（INTEGER）。

实测 `CEIL(DATE '2025-01-09' TO MONTH)` → `2025-02-01`（DATE）。

实测 `CEIL(TIME '12:30:00' TO MONTH)` → `12:30:00`（TIME）。

实测 `CEIL(TIMESTAMP '2025-01-09 12:30:00' TO MONTH)` → `2025-02-01 00:00:00`（
TIMESTAMP）。

## COS

角度以弧度计，求余弦。

形式：`COS(numeric)`。

实测 `COS(2)` → `-0.4161468365471424`（DOUBLE）。

## COSH

双曲余弦。

形式：`COSH(numeric)`。

实测 `COSH(2)` → `3.7621956910836314`（DOUBLE）。

## COT

余切。

形式：`COT(numeric)`。

实测 `COT(2)` → `-0.45765755436028577`（DOUBLE）。

## COTH

双曲余切。

形式：`COTH(numeric)`。

实测 `COTH(2)` → `1.0373147207275482`（DOUBLE）。

## CSC

余割。

形式：`CSC(numeric)`。

实测 `CSC(2)` → `1.0997501702946164`（DOUBLE）。

## CSCH

双曲余割。

形式：`CSCH(numeric)`。

实测 `CSCH(2)` → `0.2757205647717832`（DOUBLE）。

## DEGREES

弧度换算为角度。

形式：`DEGREES(numeric)`。

实测 `DEGREES(2)` → `114.59155902616465`（DOUBLE）。

## EXP

以自然常数 e 为底的幂。

形式：`EXP(numeric)`。

实测 `EXP(2)` → `7.38905609893065`（DOUBLE）。
