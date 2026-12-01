# GaussDB 范围函数

> 取区间端点、构造开闭区间或判断无界时读。

例如 `upper(numrange(2,5,'[)'))` 得 5，同时 upper_inc 为假。

### elem_contained_by_range

- `elem_contained_by_range(anyelement, anyrange)` → Boolean。

### isempty

- `isempty(anyrange)` → Boolean。

### lower

- `lower(anyrange)` 返回范围的元素类型。空范围或没有下界时为 NULL。

### lower_inc

- `lower_inc(anyrange)` → Boolean。区间的下端点是否包括在内。 例如 `lower_inc(numrange(3,8,'[)'))` 为真。

### lower_inf

- `lower_inf(anyrange)` → Boolean。

### int4range、int8range、numrange、tsrange、tstzrange、daterange

构造器的前两个参数分别是下界和上界。可选第三个参数 text 接受 `[)`、`[]`、`(]`、`()`。省略时采用 `[)`。返回与构造器同名的范围类型。

| 构造器 | 下界、上界类型 |
| --- | --- |
| int4range | integer |
| int8range | bigint |
| numrange | numeric |
| tsrange | timestamp without time zone |
| tstzrange | timestamp with time zone |
| daterange | date |

`int4range(2,5) @> 5` 为假；`int4range(2,5,'[]') @> 5` 为真。离散子类型 integer、bigint、date 可将闭合的上界规范化成下一值的开界。

### upper

- `upper(anyrange)` 返回范围的元素类型。空范围或没有上界时为 NULL。

### upper_inc

- `upper_inc(anyrange)` → Boolean。

### upper_inf

- `upper_inf(anyrange)` → Boolean。

[范围类型与构造器](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0345.html) · [华为云 GaussDB 集中式 V2.0-8.x · 范围函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2043.html)
