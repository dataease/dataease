# GaussDB 数组下标生成

> 按指定维度返回有效下标时读。

例如 `SELECT * FROM generate_subscripts(ARRAY[3,6],1)` 返回 1、2。

### generate_subscripts

- `generate_subscripts(array anyarray, dim int)` → setof int。列出指定维度的真实下标，适用于下界不为 1 的数组。
- `generate_subscripts(array anyarray, dim int, reverse boolean)` → setof int。列出指定维度的真实下标，适用于下界不为 1 的数组。

[华为云 GaussDB 集中式 V2.0-8.x · 下标生成函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2049.html)
