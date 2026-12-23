# 数值计算（TAN 至 TRUNCATE）

> 舍入、幂、对数、角度或双曲函数计算，或查询 TAN、TANH、TRUNCATE 时读。

## TAN

角度以弧度计，求正切。

形式：`TAN(numeric)`。

实测 `TAN(2)` → `-2.185039863261519`（DOUBLE）。

## TANH

双曲正切。

形式：`TANH(numeric)`。

实测 `TANH(2)` → `0.9640275800758169`（DOUBLE）。

## TRUNCATE

数值按位数截断；日期重载按指定日历单位截断。

形式：`TRUNCATE(numeric1 [, numeric2])`。

实测 `TRUNCATE(2, 2)` → `2`（INTEGER）。
