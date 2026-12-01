# GaussDB HLL 操作符

> 比较或合并 HyperLogLog 概要时读。

例如 `#(hll_empty() || hll_hash_integer(17))` 估计只有一个访客键的概要大小。对精确人数使用 COUNT(DISTINCT visitor_id)。

- `#` 一元前缀操作符，计算 HLL 的估计基数。该运算符页标注 int，而 HLL 类型页的聚合样例出现小数估值；绑定计算字段时在目标实例用 pg_typeof 核对。

- `<> or !=` → bool。不等于。

- `=` → bool。相等。

- `||` → hll。将哈希值加入概要或合并概要。

[华为云 GaussDB 集中式 V2.0-8.x · 操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2039.html)
