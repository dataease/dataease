# 数值、位运算与二进制变换 · EXP 至 ORA_HASH

> 求指数、对数、分桶或向下取整时读。EXP、FLOOR、LN、LOG、LOG10、ORA_HASH。

## EXP

`EXP(numeric)`

求自然常数的指定次幂。

示例 `EXP(0)`。本例返回 `DOUBLE PRECISION`，`1.0`。

## FLOOR

`FLOOR(numeric)`

向负无穷方向取整。

示例 `FLOOR(-4.2)`。本例返回 `NUMERIC`，`-5`。

## LN

`LN(numeric)`

求正数的自然对数。

示例 `LN(1)`。本例返回 `DOUBLE PRECISION`，`0.0`。

## LOG

`LOG({baseNumeric, numeric | {numeric}})`

双参数按底数、真数计算。单参形式的底数取决于模式。 桌面 MySQL 模式的单参底数是 e，推荐写 LN(x)。

示例 `LOG(2,8)`。本例返回 `DOUBLE PRECISION`，`3.0`。

## LOG10

`LOG10(numeric)`

求正数的常用对数。

示例 `LOG10(100)`。本例返回 `DOUBLE PRECISION`，`2.0`。

## ORA_HASH

`ORA_HASH(expression [, bucketLong [, seedLong]])`

把值映射至零至给定桶上限，可用 seed 控制分桶。

示例 `ORA_HASH('DE',31,0)`。本例返回 `BIGINT`，`31`。
