# JDBC 转义函数：数值

> 查询 JDBC 花括号写法、核对 数值 转义名、参数或返回类型时读。

在 DataEase Calcite 1.35.40-de 直接执行以下表达式。JDBC 转义以花括号包住 fn 和调用。示例按单行常量求值，数据库身份、
当前时间以及随机值依运行环境而变。

- `{fn ABS(numeric)}`。例 `{fn ABS(2)}` → `2`（INTEGER）。
- `{fn ACOS(numeric)}`。例 `{fn ACOS(0.5)}` → `1.0471975511965979`（DOUBLE）。
- `{fn ASIN(numeric)}`。例 `{fn ASIN(0.5)}` → `0.5235987755982989`（DOUBLE）。
- `{fn ATAN(numeric)}`。例 `{fn ATAN(2)}` → `1.1071487177940904`（DOUBLE）。
- `{fn ATAN2(numeric, numeric)}`。例 `{fn ATAN2(2, 2)}` → `0.7853981633974483`（
  DOUBLE）。
- `{fn CBRT(numeric)}`。例 `{fn CBRT(2)}` → `1.2599210498948732`（DOUBLE）。
- `{fn CEILING(numeric)}`。例 `{fn CEILING(2)}` → `2`（INTEGER）。
- `{fn COS(numeric)}`。例 `{fn COS(2)}` → `-0.4161468365471424`（DOUBLE）。
- `{fn COT(numeric)}`。例 `{fn COT(2)}` → `-0.45765755436028577`（DOUBLE）。
- `{fn DEGREES(numeric)}`。例 `{fn DEGREES(2)}` → `114.59155902616465`（DOUBLE）。
- `{fn EXP(numeric)}`。例 `{fn EXP(2)}` → `7.38905609893065`（DOUBLE）。
- `{fn FLOOR(numeric)}`。例 `{fn FLOOR(2)}` → `2`（INTEGER）。
- `{fn LOG(numeric)}`。例 `{fn LOG(2)}` → `0.6931471805599453`（DOUBLE）。
- `{fn LOG10(numeric)}`。例 `{fn LOG10(2)}` → `0.30102999566398114`（DOUBLE）。
- `{fn MOD(numeric1, numeric2)}`。例 `{fn MOD(4, 2)}` → `0`（INTEGER）。
- `{fn PI()}`。例 `{fn PI()}` → `3.141592653589793`（DOUBLE）。
- `{fn POWER(numeric1, numeric2)}`。例 `{fn POWER(4, 2)}` → `16.0`（DOUBLE）。
- `{fn RADIANS(numeric)}`。例 `{fn RADIANS(2)}` → `0.03490658503988659`（DOUBLE）。
- `{fn RAND(numeric)}`。例 `{fn RAND(2)}` → `随环境或求值时刻而变`（DOUBLE）。
- `{fn ROUND(numeric1, numeric2)}`。例 `{fn ROUND(4, 2)}` → `4`（INTEGER）。
- `{fn SIGN(numeric)}`。例 `{fn SIGN(2)}` → `1`（INTEGER）。
- `{fn SIN(numeric)}`。例 `{fn SIN(2)}` → `0.9092974268256817`（DOUBLE）。
- `{fn SQRT(numeric)}`。例 `{fn SQRT(2)}` → `1.4142135623730951`（DOUBLE）。
- `{fn TAN(numeric)}`。例 `{fn TAN(2)}` → `-2.185039863261519`（DOUBLE）。
- `{fn TRUNCATE(numeric1, numeric2)}`。例 `{fn TRUNCATE(4, 2)}` → `4`（INTEGER）。

[Apache Calcite 1.35.0 JDBC 转义参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#jdbc-function-escape)
。核对日期 2026-12-01。
