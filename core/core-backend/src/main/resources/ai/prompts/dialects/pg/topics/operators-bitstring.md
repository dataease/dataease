# 位串操作的运算符重载

> 对等长位串按位异或、与、或，或对单个位串移位时读。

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
