# GaussDB 范围函数

> 取区间端点、构造开闭区间或判断无界时读。

例如 `upper(numrange(2,5,'[)'))` 得 5，同时 upper_inc 为假。

### elem_contained_by_range

- `elem_contained_by_range(anyelement, anyrange)` → Boolean。

### isempty

- `isempty(anyrange)` → Boolean。

### lower

- `lower(anyrange)`

### lower_inc

- `lower_inc(anyrange)` → Boolean。区间的下端点是否包括在内。 例如 `lower_inc(numrange(3,8,'[)'))` 为真。

### lower_inf

- `lower_inf(anyrange)` → Boolean。

### numrange

- `numrange(numeric, numeric, [text])`

### upper

- `upper(anyrange)`

### upper_inc

- `upper_inc(anyrange)` → Boolean。

### upper_inf

- `upper_inf(anyrange)` → Boolean。

[华为云 GaussDB 集中式 V2.0-8.x · 范围函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2043.html)
