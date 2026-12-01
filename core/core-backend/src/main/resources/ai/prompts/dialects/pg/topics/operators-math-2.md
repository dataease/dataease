# 数学、随机数与三角函数的运算符重载 · <= 至 ~

> 按符号和左右操作数类型选择数学、随机数与三角函数操作符时读。

整数除法向零截断，十进制比率先将一个操作数转 numeric。三角函数普通版本使用弧度，名称以 d 结尾的角度函数使用度。零除和定义域越界可报错。

## <=

- `integer <= bigint → boolean`　小于等于。
- `bigint <= bigint → boolean`　小于等于。
- `bigint <= integer → boolean`　小于等于。
- `smallint <= smallint → boolean`　小于等于。
- `integer <= integer → boolean`　小于等于。
- `smallint <= integer → boolean`　小于等于。
- `integer <= smallint → boolean`　小于等于。
- `real <= real → boolean`　小于等于。
- `float8 <= float8 → boolean`　小于等于。
- `money <= money → boolean`　小于等于。
- `real <= float8 → boolean`　小于等于。
- `float8 <= real → boolean`　小于等于。
- `numeric <= numeric → boolean`　小于等于。
- `smallint <= bigint → boolean`　小于等于。
- `bigint <= smallint → boolean`　小于等于。

例如 `SELECT 8::integer <= 2::bigint` 得到 `f`。

## <>

- `integer <> bigint → boolean`　不相等。
- `bigint <> bigint → boolean`　不相等。
- `bigint <> integer → boolean`　不相等。
- `integer <> integer → boolean`　不相等。
- `smallint <> smallint → boolean`　不相等。
- `smallint <> integer → boolean`　不相等。
- `integer <> smallint → boolean`　不相等。
- `real <> real → boolean`　不相等。
- `float8 <> float8 → boolean`　不相等。
- `money <> money → boolean`　不相等。
- `real <> float8 → boolean`　不相等。
- `float8 <> real → boolean`　不相等。
- `numeric <> numeric → boolean`　不相等。
- `smallint <> bigint → boolean`　不相等。
- `bigint <> smallint → boolean`　不相等。
- `xid <> integer → boolean`　不相等。

例如 `SELECT 8::integer <> 2::bigint` 得到 `t`。

## =

- `integer = bigint → boolean`　相等。
- `smallint = smallint → boolean`　相等。
- `integer = integer → boolean`　相等。
- `xid = integer → boolean`　相等。
- `bigint = bigint → boolean`　相等。
- `bigint = integer → boolean`　相等。
- `smallint = integer → boolean`　相等。
- `integer = smallint → boolean`　相等。
- `real = real → boolean`　相等。
- `float8 = float8 → boolean`　相等。
- `money = money → boolean`　相等。
- `real = float8 → boolean`　相等。
- `float8 = real → boolean`　相等。
- `numeric = numeric → boolean`　相等。
- `smallint = bigint → boolean`　相等。
- `bigint = smallint → boolean`　相等。

例如 `SELECT 8::integer = 2::bigint` 得到 `f`。

## >

- `integer > bigint → boolean`　大于。
- `bigint > bigint → boolean`　大于。
- `bigint > integer → boolean`　大于。
- `smallint > smallint → boolean`　大于。
- `integer > integer → boolean`　大于。
- `smallint > integer → boolean`　大于。
- `integer > smallint → boolean`　大于。
- `real > real → boolean`　大于。
- `float8 > float8 → boolean`　大于。
- `money > money → boolean`　大于。
- `real > float8 → boolean`　大于。
- `float8 > real → boolean`　大于。
- `numeric > numeric → boolean`　大于。
- `smallint > bigint → boolean`　大于。
- `bigint > smallint → boolean`　大于。

例如 `SELECT 8::integer > 2::bigint` 得到 `t`。

## >=

- `integer >= bigint → boolean`　大于等于。
- `bigint >= bigint → boolean`　大于等于。
- `bigint >= integer → boolean`　大于等于。
- `smallint >= smallint → boolean`　大于等于。
- `integer >= integer → boolean`　大于等于。
- `smallint >= integer → boolean`　大于等于。
- `integer >= smallint → boolean`　大于等于。
- `real >= real → boolean`　大于等于。
- `float8 >= float8 → boolean`　大于等于。
- `money >= money → boolean`　大于等于。
- `real >= float8 → boolean`　大于等于。
- `float8 >= real → boolean`　大于等于。
- `numeric >= numeric → boolean`　大于等于。
- `smallint >= bigint → boolean`　大于等于。
- `bigint >= smallint → boolean`　大于等于。

例如 `SELECT 8::integer >= 2::bigint` 得到 `t`。

## >>

- `smallint >> integer → smallint`　右移位。
- `integer >> integer → integer`　右移位。
- `bigint >> integer → bigint`　右移位。

例如 `SELECT 8::smallint >> 2` 得到 `2`。

## @

- `@ bigint → bigint`　绝对值。
- `@ real → real`　绝对值。
- `@ float8 → float8`　绝对值。
- `@ smallint → smallint`　绝对值。
- `@ integer → integer`　绝对值。
- `@ numeric → numeric`　绝对值。

例如 `SELECT @ 2::bigint` 得到 `2`。

## ^

- `float8 ^ float8 → float8`　求幂。
- `numeric ^ numeric → numeric`　求幂。

例如 `SELECT 8::double precision ^ 2.5::float8` 得到 `181.01933598375618`。

## |

- `smallint | smallint → smallint`　逐位或。
- `integer | integer → integer`　逐位或。
- `bigint | bigint → bigint`　逐位或。

例如 `SELECT 8::smallint | 2::smallint` 得到 `10`。

## |/

- `|/ float8 → float8`　平方根。

例如 `SELECT |/ 2.5::float8` 得到 `1.5811388300841898`。

## ||/

- `||/ float8 → float8`　立方根。

例如 `SELECT ||/ 2.5::float8` 得到 `1.3572088082974532`。

## ~

- `~ smallint → smallint`　逐位取反。
- `~ integer → integer`　逐位取反。
- `~ bigint → bigint`　逐位取反。

例如 `SELECT ~ 2::smallint` 得到 `-3`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)
