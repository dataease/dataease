# GaussDB HLL 参数

> 查看 HLL 桶数、精度、误差、表示或重复值检查时读。

log2m 表示桶数的以 2 为底的对数。log2m 为 12 时有 4096 个桶。
厂商给出的标准误差近似为 1.04 / √(2^log2m)，它描述估值波动，不能作为单次查询的误差上限。
小集合采用 Explicit 表示时可得精确的不同哈希值数，较大集合切换表示后应按估值解释。

例如 `hll_log2m(hll_empty(12))` 查看空概要的桶参数。

### hll_duplicatecheck

- `hll_duplicatecheck(hll)`

### hll_log2explicit

- `hll_log2explicit(hll)`

### hll_log2m

- `hll_log2m(hll)`

### hll_log2sparse

- `hll_log2sparse(hll)`

### hll_print

- `hll_print(hll)`

### hll_type

- `hll_type(hll)`
