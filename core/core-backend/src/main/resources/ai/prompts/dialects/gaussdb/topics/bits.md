# GaussDB 位串

> 对齐位宽、按位与或、移位、拼接位串时读。

例如 `B'1100' & B'1010'` 得 1000。位运算的两个位串应等长。

- `#` 两位不同置 1。

- `&` 两位都为 1 才保留。

- `<<` 向左移位。

- `>>` 向右移位。

- `|` 任一位为 1 即保留。

- `||` 拼接两个位串。

- `~` 逐位取反。

[华为云 GaussDB 集中式 V2.0-8.x · 位串操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2012.html)
