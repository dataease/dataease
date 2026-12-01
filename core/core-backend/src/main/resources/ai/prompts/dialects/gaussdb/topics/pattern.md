# GaussDB 模式匹配

> 按前缀、通配符或正则筛选行时读。

例如 `sku LIKE 'DE%'` 查前缀 DE，`sku LIKE 'DE_'` 要求 DE 后面恰好再有一个字符。

- `[NOT] REGEXP/ [NOT] RLIKE` 含 B 兼容限定条件。

### LIKE

- `LIKE`

### POSIX正则表达式

- `POSIX正则表达式`

### SIMILAR

- `SIMILAR TO`

[华为云 GaussDB 集中式 V2.0-8.x · 模式匹配操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0361.html)
