# 数学、随机数与三角函数 · tan 至 运算符与谓词

> 计算绝对值、舍入、对数、分箱或三角函数时读。

整数除法向零截断，十进制比率先将一个操作数转 numeric。三角函数普通版本使用弧度，名称以 d 结尾的角度函数使用度。零除和定义域越界可报错。

## tan

正切，角度单位为弧度。

- `tan(double precision) → double precision`

目录重载（参数 → 返回）

- `tan(float8) → float8`

例如 `tan(0.5)`。该样例得到 `0.5463024898437905`。

## tand

正切，角度单位为度。

- `tand(double precision) → double precision`

目录重载（参数 → 返回）

- `tand(float8) → float8`

例如 `tand(0.5)`。该样例得到 `0.008726867790758791`。

## tanh

双曲正切。

- `tanh(double precision) → double precision`

目录重载（参数 → 返回）

- `tanh(float8) → float8`

例如 `tanh(0.5)`。该样例得到 `0.46211715726000974`。

## trim_scale

剔除无意义的末尾小数零。

- `trim_scale(numeric) → numeric`

目录重载（参数 → 返回）

- `trim_scale(numeric) → numeric`

例如 `trim_scale(2.5000)`。该样例得到 `2.5`。

## trunc

向零截断，小数位参数可为负数。

- `trunc(numeric) → numeric`
- `trunc(double precision) → double precision`
- `trunc(v numeric, s integer) → numeric`

目录重载（参数 → 返回）

- `trunc(float8) → float8`
- `trunc(numeric) → numeric`
- `trunc(numeric, integer) → numeric`

例如 `trunc(-1.98,1)`。该样例得到 `-1.9`。

## width_bucket

等宽直方图或按递增阈值分箱。低于首界时返回 0。

- `width_bucket(operand numeric, low numeric, high numeric, count integer) → integer`
- `width_bucket(operand double precision, low double precision, high double precision, count integer) → integer`
- `width_bucket(operand anycompatible, thresholds anycompatiblearray) → integer`

目录重载（参数 → 返回）

- `width_bucket(anycompatible, anycompatiblearray) → integer`
- `width_bucket(float8, float8, float8, integer) → integer`
- `width_bucket(numeric, numeric, numeric, integer) → integer`

例如 `width_bucket(17,0,40,4)`。该样例得到 `2`。

## 运算符与谓词

- `numeric_type + numeric_type → numeric_type`
- `+ numeric_type → numeric_type`
- `numeric_type - numeric_type → numeric_type`
- `- numeric_type → numeric_type`
- `numeric_type * numeric_type → numeric_type`
- `numeric_type / numeric_type → numeric_type`
- `numeric_type % numeric_type → numeric_type`
- `numeric ^ numeric → numeric`
- `double precision ^ double precision → double precision`
- `|/ double precision → double precision`
- `||/ double precision → double precision`
- `@ numeric_type → numeric_type`
- `integral_type & integral_type → integral_type`
- `integral_type | integral_type → integral_type`
- `integral_type # integral_type → integral_type`
- `~ integral_type → integral_type`
- `integral_type << integer → integral_type`
- `integral_type >> integer → integral_type`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-math.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
