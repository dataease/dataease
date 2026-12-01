# 数学、随机数与三角函数 · factorial 至 sqrt

> 计算绝对值、舍入、对数、分箱或三角函数时读。

整数除法向零截断，十进制比率先将一个操作数转 numeric。三角函数普通版本使用弧度，名称以 d 结尾的角度函数使用度。零除和定义域越界可报错。

## factorial

非负整数的阶乘，结果为 numeric。

- `factorial(bigint) → numeric`

目录重载（参数 → 返回）

- `factorial(bigint) → numeric`

例如 `factorial(6)`。该样例得到 `720`。

## floor

向负无穷取整。

- `floor(numeric) → numeric`
- `floor(double precision) → double precision`

目录重载（参数 → 返回）

- `floor(float8) → float8`
- `floor(numeric) → numeric`

例如 `floor(-1.7)`。该样例得到 `-2`。

## gcd

gcd / lcm，分别求最大公因数、最小公倍数。

- `gcd(numeric_type, numeric_type) → numeric_type`

目录重载（参数 → 返回）

- `gcd(bigint, bigint) → bigint`
- `gcd(integer, integer) → integer`
- `gcd(numeric, numeric) → numeric`

例如 `gcd(18,30)`。该样例得到 `6`。

## lcm

gcd / lcm，分别求最大公因数、最小公倍数。

- `lcm(numeric_type, numeric_type) → numeric_type`

目录重载（参数 → 返回）

- `lcm(bigint, bigint) → bigint`
- `lcm(integer, integer) → integer`
- `lcm(numeric, numeric) → numeric`

例如 `lcm(18,30)`。该样例得到 `90`。

## ln

自然对数，输入须为正。

- `ln(numeric) → numeric`
- `ln(double precision) → double precision`

目录重载（参数 → 返回）

- `ln(float8) → float8`
- `ln(numeric) → numeric`

例如 `ln(2)`。该样例得到 `0.6931471805599453`。

## log

一参计算常用对数，log 的二参形式依次给底和真数。

- `log(numeric) → numeric`
- `log(double precision) → double precision`
- `log(b numeric, x numeric) → numeric`

目录重载（参数 → 返回）

- `log(float8) → float8`
- `log(numeric) → numeric`
- `log(numeric, numeric) → numeric`

例如 `log(1000::numeric)`。该样例得到 `3.0000000000000000`。

## log10

一参计算常用对数，log 的二参形式依次给底和真数。

- `log10(numeric) → numeric`
- `log10(double precision) → double precision`

目录重载（参数 → 返回）

- `log10(float8) → float8`
- `log10(numeric) → numeric`

例如 `log10(1000::numeric)`。该样例得到 `3.0000000000000000`。

## min_scale

足以无损表示该值的小数位数。

- `min_scale(numeric) → integer`

目录重载（参数 → 返回）

- `min_scale(numeric) → integer`

例如 `min_scale(2.5000)`。该样例得到 `1`。

## mod

取余数。

- `mod(y numeric_type, x numeric_type) → numeric_type`

目录重载（参数 → 返回）

- `mod(bigint, bigint) → bigint`
- `mod(integer, integer) → integer`
- `mod(numeric, numeric) → numeric`
- `mod(smallint, smallint) → smallint`

例如 `mod(22,5)`。该样例得到 `2`。

## pi

圆周率。

- `pi() → double precision`

目录重载（参数 → 返回）

- `pi() → float8`

例如 `pi()`。该样例得到 `3.141592653589793`。

## power

底数的给定次方。pow 是 power 的别名。

- `power(a numeric, b numeric) → numeric`
- `power(a double precision, b double precision) → double precision`

目录重载（参数 → 返回）

- `power(float8, float8) → float8`
- `power(numeric, numeric) → numeric`

例如 `power(3::numeric,4)`。该样例得到 `81.000000000000000`。

## radians

角度换算成弧度。

- `radians(double precision) → double precision`

目录重载（参数 → 返回）

- `radians(float8) → float8`

例如 `radians(30)`。该样例得到 `0.5235987755982988`。

## random

无参数取 [0,1) 均匀随机数。指定整型或 numeric 两端点时在闭区间内抽样。

- `random() → double precision`
- `random(min integer, max integer) → integer`
- `random(min bigint, max bigint) → bigint`
- `random(min numeric, max numeric) → numeric`

目录重载（参数 → 返回）

- `random() → float8`
- `random(min bigint, max bigint) → bigint`
- `random(min integer, max integer) → integer`
- `random(min numeric, max numeric) → numeric`

例如 `random(2,6)`。

## random_normal

从给定均值与标准差的正态分布抽样。

- `random_normal([ mean double precision [, stddev double precision ]]) → double precision`

目录重载（参数 → 返回）

- `random_normal(mean float8 DEFAULT 0, stddev float8 DEFAULT 1) → float8`

例如 `random_normal(30,2)`。

## round

取最近值。numeric 支持指定小数位，负位数取整到十、百位。

- `round(numeric) → numeric`
- `round(double precision) → double precision`
- `round(v numeric, s integer) → numeric`

目录重载（参数 → 返回）

- `round(float8) → float8`
- `round(numeric) → numeric`
- `round(numeric, integer) → numeric`

例如 `round(156.72,-1)`。该样例得到 `160`。

## scale

输入值保留的小数位数。

- `scale(numeric) → integer`

目录重载（参数 → 返回）

- `scale(numeric) → integer`

例如 `scale(2.5000)`。该样例得到 `4`。

## sign

按负、零、正返回 -1、0、1。

- `sign(numeric) → numeric`
- `sign(double precision) → double precision`

目录重载（参数 → 返回）

- `sign(float8) → float8`
- `sign(numeric) → numeric`

例如 `sign(-0.5)`。该样例得到 `-1`。

## sin

正弦，角度单位为弧度。

- `sin(double precision) → double precision`

目录重载（参数 → 返回）

- `sin(float8) → float8`

例如 `sin(0.5)`。该样例得到 `0.479425538604203`。

## sind

正弦，角度单位为度。

- `sind(double precision) → double precision`

目录重载（参数 → 返回）

- `sind(float8) → float8`

例如 `sind(0.5)`。该样例得到 `0.008726535498373936`。

## sinh

双曲正弦。

- `sinh(double precision) → double precision`

目录重载（参数 → 返回）

- `sinh(float8) → float8`

例如 `sinh(0.5)`。该样例得到 `0.5210953054937474`。

## sqrt

求非负数的平方根。

- `sqrt(numeric) → numeric`
- `sqrt(double precision) → double precision`

目录重载（参数 → 返回）

- `sqrt(float8) → float8`
- `sqrt(numeric) → numeric`

例如 `sqrt(81::numeric)`。该样例得到 `9.000000000000000`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-math.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
