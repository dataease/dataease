# GaussDB 数组下标生成

> 按指定维度返回有效下标时读。

{{shared:pg/subscripts}}

### generate_subscripts

- `generate_subscripts(array anyarray, dim int)` → setof int。
- `generate_subscripts(array anyarray, dim int, reverse boolean)` → setof int。
