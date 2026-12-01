# 位串操作的运算符重载

> 按符号和左右操作数类型选择位串操作操作符时读。

位运算输入需满足长度约束。位串与 bytea 的 get_bit 位顺序不同。例如 `B'1010' # B'1100'` 得 B'0110'。

## #

- `bit # bit → bit`　逐位异或。

例如 `SELECT B'1010' # B'1010'` 得到 `0000`。

## &

- `bit & bit → bit`　逐位与。

例如 `SELECT B'1010' & B'1010'` 得到 `1010`。

## <

- `bit < bit → boolean`　小于。
- `bit varying < bit varying → boolean`　小于。

例如 `SELECT B'1010' < B'1010'` 得到 `f`。

## <<

- `bit << integer → bit`　左移位。

例如 `SELECT B'1010' << 2` 得到 `1000`。

## <=

- `bit <= bit → boolean`　小于等于。
- `bit varying <= bit varying → boolean`　小于等于。

例如 `SELECT B'1010' <= B'1010'` 得到 `t`。

## <>

- `bit <> bit → boolean`　不相等。
- `bit varying <> bit varying → boolean`　不相等。

例如 `SELECT B'1010' <> B'1010'` 得到 `f`。

## =

- `bit = bit → boolean`　相等。
- `bit varying = bit varying → boolean`　相等。

例如 `SELECT B'1010' = B'1010'` 得到 `t`。

## >

- `bit > bit → boolean`　大于。
- `bit varying > bit varying → boolean`　大于。

例如 `SELECT B'1010' > B'1010'` 得到 `f`。

## >=

- `bit >= bit → boolean`　大于等于。
- `bit varying >= bit varying → boolean`　大于等于。

例如 `SELECT B'1010' >= B'1010'` 得到 `t`。

## >>

- `bit >> integer → bit`　右移位。

例如 `SELECT B'1010' >> 2` 得到 `0010`。

## |

- `bit | bit → bit`　逐位或。

例如 `SELECT B'1010' | B'1010'` 得到 `1010`。

## ||

- `bit varying || bit varying → bit varying`　顺序拼接。

例如 `SELECT B'1010'::varbit || B'1010'::varbit` 得到 `10101010`。

## ~

- `~ bit → bit`　逐位取反。

例如 `SELECT ~ B'1010'` 得到 `0101`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)
