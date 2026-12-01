# 数学、随机数与三角函数的运算符重载 · # 至 <<

> 按符号和左右操作数类型选择数学、随机数与三角函数操作符时读。

整数除法向零截断，十进制比率先将一个操作数转 numeric。三角函数普通版本使用弧度，名称以 d 结尾的角度函数使用度。零除和定义域越界可报错。

## #

- `smallint # smallint → smallint`　逐位异或。
- `integer # integer → integer`　逐位异或。
- `bigint # bigint → bigint`　逐位异或。

例如 `SELECT 8::smallint # 2::smallint` 得到 `10`。

## %

- `bigint % bigint → bigint`　余数。
- `smallint % smallint → smallint`　余数。
- `integer % integer → integer`　余数。
- `numeric % numeric → numeric`　余数。

例如 `SELECT 8::bigint % 2::bigint` 得到 `0`。

## &

- `smallint & smallint → smallint`　逐位与。
- `integer & integer → integer`　逐位与。
- `bigint & bigint → bigint`　逐位与。

例如 `SELECT 8::smallint & 2::smallint` 得到 `0`。

## *

- `integer * integer → integer`　相乘。
- `smallint * smallint → smallint`　相乘。
- `smallint * integer → integer`　相乘。
- `integer * smallint → integer`　相乘。
- `real * real → real`　相乘。
- `float8 * float8 → float8`　相乘。
- `bigint * bigint → bigint`　相乘。
- `bigint * integer → bigint`　相乘。
- `integer * bigint → bigint`　相乘。
- `bigint * smallint → bigint`　相乘。
- `smallint * bigint → bigint`　相乘。
- `money * real → money`　相乘。
- `real * money → money`　相乘。
- `money * float8 → money`　相乘。
- `money * integer → money`　相乘。
- `money * smallint → money`　相乘。
- `float8 * money → money`　相乘。
- `integer * money → money`　相乘。
- `smallint * money → money`　相乘。
- `real * float8 → float8`　相乘。
- `float8 * real → float8`　相乘。
- `numeric * numeric → numeric`　相乘。
- `money * bigint → money`　相乘。
- `bigint * money → money`　相乘。

例如 `SELECT 8::integer * 2` 得到 `16`。

## +

- `smallint + smallint → smallint`　加法。
- `integer + integer → integer`　加法。
- `smallint + integer → integer`　加法。
- `integer + smallint → integer`　加法。
- `real + real → real`　加法。
- `float8 + float8 → float8`　加法。
- `bigint + bigint → bigint`　加法。
- `bigint + integer → bigint`　加法。
- `integer + bigint → bigint`　加法。
- `bigint + smallint → bigint`　加法。
- `smallint + bigint → bigint`　加法。
- `money + money → money`　加法。
- `real + float8 → float8`　加法。
- `float8 + real → float8`　加法。
- `numeric + numeric → numeric`　加法。
- `+ bigint → bigint`　一元正号。
- `+ smallint → smallint`　一元正号。
- `+ integer → integer`　一元正号。
- `+ real → real`　一元正号。
- `+ float8 → float8`　一元正号。
- `+ numeric → numeric`　一元正号。
- `pg_lsn + numeric → pg_lsn`　加法。
- `numeric + pg_lsn → pg_lsn`　加法。

例如 `SELECT 8::smallint + 2::smallint` 得到 `10`。

## -

- `- bigint → bigint`　取负值。
- `smallint - smallint → smallint`　求差。
- `integer - integer → integer`　求差。
- `smallint - integer → integer`　求差。
- `integer - smallint → integer`　求差。
- `- integer → integer`　取负值。
- `- smallint → smallint`　取负值。
- `- real → real`　取负值。
- `- float8 → float8`　取负值。
- `real - real → real`　求差。
- `float8 - float8 → float8`　求差。
- `bigint - bigint → bigint`　求差。
- `bigint - integer → bigint`　求差。
- `integer - bigint → bigint`　求差。
- `bigint - smallint → bigint`　求差。
- `smallint - bigint → bigint`　求差。
- `money - money → money`　求差。
- `real - float8 → float8`　求差。
- `float8 - real → float8`　求差。
- `- numeric → numeric`　取负值。
- `numeric - numeric → numeric`　求差。
- `pg_lsn - numeric → pg_lsn`　求差。

例如 `SELECT - 2::bigint` 得到 `-2`。

## /

- `smallint / smallint → smallint`　相除。
- `integer / integer → integer`　相除。
- `smallint / integer → integer`　相除。
- `integer / smallint → integer`　相除。
- `real / real → real`　相除。
- `float8 / float8 → float8`　相除。
- `bigint / bigint → bigint`　相除。
- `bigint / integer → bigint`　相除。
- `integer / bigint → bigint`　相除。
- `bigint / smallint → bigint`　相除。
- `smallint / bigint → bigint`　相除。
- `money / real → money`　相除。
- `money / float8 → money`　相除。
- `money / integer → money`　相除。
- `money / smallint → money`　相除。
- `real / float8 → float8`　相除。
- `float8 / real → float8`　相除。
- `numeric / numeric → numeric`　相除。
- `money / bigint → money`　相除。
- `money / money → float8`　相除。

例如 `SELECT 8::smallint / 2::smallint` 得到 `4`。

## <

- `integer < bigint → boolean`　小于。
- `smallint < smallint → boolean`　小于。
- `integer < integer → boolean`　小于。
- `bigint < bigint → boolean`　小于。
- `bigint < integer → boolean`　小于。
- `smallint < integer → boolean`　小于。
- `integer < smallint → boolean`　小于。
- `real < real → boolean`　小于。
- `float8 < float8 → boolean`　小于。
- `money < money → boolean`　小于。
- `real < float8 → boolean`　小于。
- `float8 < real → boolean`　小于。
- `numeric < numeric → boolean`　小于。
- `smallint < bigint → boolean`　小于。
- `bigint < smallint → boolean`　小于。

例如 `SELECT 8::integer < 2::bigint` 得到 `f`。

## <<

- `smallint << integer → smallint`　左移位。
- `integer << integer → integer`　左移位。
- `bigint << integer → bigint`　左移位。

例如 `SELECT 8::smallint << 2` 得到 `32`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)
