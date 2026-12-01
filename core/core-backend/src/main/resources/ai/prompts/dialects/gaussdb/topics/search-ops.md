# GaussDB 全文检索操作符

> 匹配、组合全文词条和查询条件时读。

例如 `to_tsvector('simple','green blue') @@ to_tsquery('simple','blue')` 为真。

- `!!` 对 tsquery 条件取反。

- `&&` 组合 tsquery 条件，要求同时命中。

- `<@` 右侧查询词包含左侧。

- `@>` 左侧查询词包含右侧。

- `@@` 向量是否满足词条查询。

- `@@@` @@ 的同义形式。

- `||` 连接向量或对查询条件求或。

[华为云 GaussDB 集中式 V2.0-8.x · 文本检索操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2028.html)
