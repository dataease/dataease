# GaussDB HLL 哈希

> 按输入类型把去重键转换成 HLL 哈希值时读。

### hll_hash_any

- `hll_hash_any(anytype)` → hll_hashval。
- `hll_hash_any(anytype, int32)` → hll_hashval。

### hll_hash_bigint

- `hll_hash_bigint(bigint)` → hll_hashval。示例 `hll_hash_bigint(31::bigint)`。
- `hll_hash_bigint(bigint, int32)` → hll_hashval。示例 `hll_hash_bigint(31::bigint, 19)`。

### hll_hash_boolean

- `hll_hash_boolean(bool)` → hll_hashval。示例 `hll_hash_boolean(TRUE)`。
- `hll_hash_boolean(bool, int32)` → hll_hashval。示例 `hll_hash_boolean(TRUE, 19)`。

### hll_hash_bytea

- `hll_hash_bytea(bytea)` → hll_hashval。示例 `hll_hash_bytea(decode('ab','hex'))`。
- `hll_hash_bytea(bytea, int32)` → hll_hashval。示例 `hll_hash_bytea(decode('ab','hex'), 19)`。

### hll_hash_integer

- `hll_hash_integer(integer)` → hll_hashval。示例 `hll_hash_integer(31::integer)`。
- `hll_hash_integer(integer, int32)` → hll_hashval。示例 `hll_hash_integer(31::integer, 19)`。

### hll_hash_smallint

- `hll_hash_smallint(smallint)` → hll_hashval。示例 `hll_hash_smallint(31::smallint)`。
- `hll_hash_smallint(smallint, int32)` → hll_hashval。示例 `hll_hash_smallint(31::smallint, 19)`。

### hll_hash_text

- `hll_hash_text(text)` → hll_hashval。输入文本键，生成可送入 HLL 聚合的哈希值。 例如 `hll_hash_text('visitor-8'::text)`。
- `hll_hash_text(text, int32)` → hll_hashval。输入文本键，生成可送入 HLL 聚合的哈希值。 例如 `hll_hash_text('visitor-8'::text)`。

### hll_hashval_eq

- `hll_hashval_eq(hll_hashval, hll_hashval)` → bool。

### hll_hashval_ne

- `hll_hashval_ne(hll_hashval, hll_hashval)` → bool。

[华为云 GaussDB 集中式 V2.0-8.x · 哈希函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2033.html)
