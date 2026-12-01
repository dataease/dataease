# 数学、随机数与三角函数 · abs 至 exp

> 计算绝对值、舍入、对数、分箱或三角函数时读。

整数除法向零截断，十进制比率先将一个操作数转 numeric。三角函数普通版本使用弧度，名称以 d 结尾的角度函数使用度。零除和定义域越界可报错。

## abs

取与零的距离，符号不影响结果。

- `abs(numeric_type) → numeric_type`

目录重载（参数 → 返回）

- `abs(bigint) → bigint`
- `abs(float8) → float8`
- `abs(integer) → integer`
- `abs(numeric) → numeric`
- `abs(real) → real`
- `abs(smallint) → smallint`

例如 `abs(-15)`。该样例得到 `15`。

## acos

反余弦，角度单位为弧度。

- `acos(double precision) → double precision`

目录重载（参数 → 返回）

- `acos(float8) → float8`

例如 `acos(0.5)`。该样例得到 `1.0471975511965979`。

## acosd

反余弦，角度单位为度。

- `acosd(double precision) → double precision`

目录重载（参数 → 返回）

- `acosd(float8) → float8`

例如 `acosd(0.5)`。该样例得到 `60`。

## acosh

反双曲余弦。

- `acosh(double precision) → double precision`

目录重载（参数 → 返回）

- `acosh(float8) → float8`

例如 `acosh(2)`。该样例得到 `1.3169578969248166`。

## asin

反正弦，角度单位为弧度。

- `asin(double precision) → double precision`

目录重载（参数 → 返回）

- `asin(float8) → float8`

例如 `asin(0.5)`。该样例得到 `0.5235987755982989`。

## asind

反正弦，角度单位为度。

- `asind(double precision) → double precision`

目录重载（参数 → 返回）

- `asind(float8) → float8`

例如 `asind(0.5)`。该样例得到 `30`。

## asinh

反双曲正弦。

- `asinh(double precision) → double precision`

目录重载（参数 → 返回）

- `asinh(float8) → float8`

例如 `asinh(0.5)`。该样例得到 `0.48121182505960347`。

## atan

反正切，角度单位为弧度。

- `atan(double precision) → double precision`

目录重载（参数 → 返回）

- `atan(float8) → float8`

例如 `atan(0.5)`。该样例得到 `0.4636476090008061`。

## atan2

按纵、横坐标确定象限的反正切，角度单位为弧度。

- `atan2(y double precision, x double precision) → double precision`

目录重载（参数 → 返回）

- `atan2(float8, float8) → float8`

例如 `atan2(3,4)`。该样例得到 `0.6435011087932844`。

## atan2d

按纵、横坐标确定象限的反正切，角度单位为度。

- `atan2d(y double precision, x double precision) → double precision`

目录重载（参数 → 返回）

- `atan2d(float8, float8) → float8`

例如 `atan2d(3,4)`。该样例得到 `36.86989764584402`。

## atand

反正切，角度单位为度。

- `atand(double precision) → double precision`

目录重载（参数 → 返回）

- `atand(float8) → float8`

例如 `atand(0.5)`。该样例得到 `26.565051177077986`。

## atanh

反双曲正切。

- `atanh(double precision) → double precision`

目录重载（参数 → 返回）

- `atanh(float8) → float8`

例如 `atanh(0.5)`。该样例得到 `0.5493061443340548`。

## cbrt

求实数立方根，也接受负数。

- `cbrt(double precision) → double precision`

目录重载（参数 → 返回）

- `cbrt(float8) → float8`

例如 `cbrt(-125)`。该样例得到 `-5`。

## ceil

ceil / ceiling，向正无穷取整。两个名字等价。

- `ceil(numeric) → numeric`
- `ceil(double precision) → double precision`

目录重载（参数 → 返回）

- `ceil(float8) → float8`
- `ceil(numeric) → numeric`

例如 `ceil(-1.7)`。该样例得到 `-1`。

## ceiling

ceil / ceiling，向正无穷取整。两个名字等价。

- `ceiling(numeric) → numeric`
- `ceiling(double precision) → double precision`

目录重载（参数 → 返回）

- `ceiling(float8) → float8`
- `ceiling(numeric) → numeric`

例如 `ceiling(-1.7)`。该样例得到 `-1`。

## cos

余弦，角度单位为弧度。

- `cos(double precision) → double precision`

目录重载（参数 → 返回）

- `cos(float8) → float8`

例如 `cos(0.5)`。该样例得到 `0.8775825618903728`。

## cosd

余弦，角度单位为度。

- `cosd(double precision) → double precision`

目录重载（参数 → 返回）

- `cosd(float8) → float8`

例如 `cosd(0.5)`。该样例得到 `0.9999619230641713`。

## cosh

双曲余弦。

- `cosh(double precision) → double precision`

目录重载（参数 → 返回）

- `cosh(float8) → float8`

例如 `cosh(0.5)`。该样例得到 `1.1276259652063807`。

## cot

余切，角度单位为弧度。

- `cot(double precision) → double precision`

目录重载（参数 → 返回）

- `cot(float8) → float8`

例如 `cot(0.5)`。该样例得到 `1.830487721712452`。

## cotd

余切，角度单位为度。

- `cotd(double precision) → double precision`

目录重载（参数 → 返回）

- `cotd(float8) → float8`

例如 `cotd(0.5)`。该样例得到 `114.58865012930958`。

## degrees

弧度换算成角度。

- `degrees(double precision) → double precision`

目录重载（参数 → 返回）

- `degrees(float8) → float8`

例如 `degrees(pi()/6)`。该样例得到 `29.999999999999996`。

## div

求整数商，向零截断。

- `div(y numeric, x numeric) → numeric`

目录重载（参数 → 返回）

- `div(numeric, numeric) → numeric`

例如 `div(-22,5)`。该样例得到 `-4`。

## erf

erf / erfc，分别计算高斯误差函数及其补函数。

- `erf(double precision) → double precision`

目录重载（参数 → 返回）

- `erf(float8) → float8`

例如 `erf(0.25)`。该样例得到 `0.2763263901682369`。

## erfc

erf / erfc，分别计算高斯误差函数及其补函数。

- `erfc(double precision) → double precision`

目录重载（参数 → 返回）

- `erfc(float8) → float8`

例如 `erfc(0.25)`。该样例得到 `0.7236736098317631`。

## exp

求以 e 为底的指数。

- `exp(numeric) → numeric`
- `exp(double precision) → double precision`

目录重载（参数 → 返回）

- `exp(float8) → float8`
- `exp(numeric) → numeric`

例如 `exp(2)`。该样例得到 `7.38905609893065`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-math.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
