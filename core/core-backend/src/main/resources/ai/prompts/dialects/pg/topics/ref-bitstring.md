# 位串操作

> 计算位数或替换二进制位时读。

位运算输入需满足长度约束。位串与 bytea 的 get_bit 位顺序不同。例如 `B'1010' # B'1100'` 得 B'0110'。

## bit_count

统计值为 1 的位。

- `bit_count(bit) → bigint`

目录重载（参数 → 返回）

- `bit_count(bit) → bigint`

例如 `bit_count(B'10110')`。该样例得到 `3`。

## bit_length

bit_length / length / octet_length，前两者返回位数，octet_length 向上取整统计存放这些位的字节数。

- `bit_length(bit) → integer`

目录重载（参数 → 返回）

- `bit_length(bit) → integer`

例如 `bit_length(B'10110')`。该样例得到 `5`。

## get_bit

从最左位开始按 0 基索引读取。

- `get_bit(bits bit, n integer) → integer`

目录重载（参数 → 返回）

- `get_bit(bit, integer) → integer`

例如 `get_bit(B'10110',1)`。该样例得到 `0`。

## length

bit_length / length / octet_length，前两者返回位数，octet_length 向上取整统计存放这些位的字节数。

- `length(bit) → integer`

目录重载（参数 → 返回）

- `length(bit) → integer`

例如 `length(B'10110')`。该样例得到 `5`。

## octet_length

bit_length / length / octet_length，前两者返回位数，octet_length 向上取整统计存放这些位的字节数。

- `octet_length(bit) → integer`

目录重载（参数 → 返回）

- `octet_length(bit) → integer`

例如 `octet_length(B'10110')`。该样例得到 `1`。

## overlay

以位为单位替换、查找或截取，位置从 1 计。

- `overlay(bits bit PLACING newsubstring bit FROM start integer [ FOR count integer ]) → bit`

目录重载（参数 → 返回）

- `overlay(bit, bit, integer) → bit`
- `overlay(bit, bit, integer, integer) → bit`

例如 `substring(B'10110' from 2 for 3)`。该样例得到 `011`。

## position

以位为单位替换、查找或截取，位置从 1 计。

- `position(substring bit IN bits bit) → integer`

目录重载（参数 → 返回）

- `position(bit, bit) → integer`

例如 `substring(B'10110' from 2 for 3)`。该样例得到 `011`。

## set_bit

从最左位开始按 0 基索引替换一位。

- `set_bit(bits bit, n integer, newvalue integer) → bit`

目录重载（参数 → 返回）

- `set_bit(bit, integer, integer) → bit`

例如 `set_bit(B'10110',1,1)`。该样例得到 `11110`。

## substring

以位为单位替换、查找或截取，位置从 1 计。

- `substring(bits bit [ FROM start integer ] [ FOR count integer ]) → bit`

目录重载（参数 → 返回）

- `substring(bit, integer) → bit`
- `substring(bit, integer, integer) → bit`

例如 `substring(B'10110' from 2 for 3)`。该样例得到 `011`。

## 运算符与谓词

- `bit || bit → bit`
- `bit & bit → bit`
- `bit | bit → bit`
- `bit # bit → bit`
- `~ bit → bit`
- `bit << integer → bit`
- `bit >> integer → bit`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-bitstring.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
