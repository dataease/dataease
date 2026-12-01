# 数组与下标 · array_append 至 trim_array

> 构造、展开、计数或修改数组值时读。

空数组用 ARRAY[]::integer[] 明确元素类型。查询从 array_lower 取得真实下界再选择下标。

## array_append

array_append / array_prepend / array_cat，分别把元素添在尾部、放到头部，或拼接两个数组。

- `array_append(anycompatiblearray, anycompatible) → anycompatiblearray`

目录重载（参数 → 返回）

- `array_append(anycompatiblearray, anycompatible) → anycompatiblearray`

例如 `array_append(ARRAY[2,4],6)`。该样例得到 `{2,4,6}`。

## array_cat

array_append / array_prepend / array_cat，分别把元素添在尾部、放到头部，或拼接两个数组。

- `array_cat(anycompatiblearray, anycompatiblearray) → anycompatiblearray`

目录重载（参数 → 返回）

- `array_cat(anycompatiblearray, anycompatiblearray) → anycompatiblearray`

例如 `array_cat(ARRAY[2],ARRAY[4,6])`。该样例得到 `{2,4,6}`。

## array_dims

以文本返回各维的下界和上界。

- `array_dims(anyarray) → text`

目录重载（参数 → 返回）

- `array_dims(anyarray) → text`

例如 `array_dims(ARRAY[[2,4],[6,8]])`。该样例得到 `[1:2][1:2]`。

## array_fill

按维度长度填充同一值，可另设下界。

- `array_fill(anyelement, integer[] [, integer[] ]) → anyarray`

目录重载（参数 → 返回）

- `array_fill(anyelement, integer[]) → anyarray`
- `array_fill(anyelement, integer[], integer[]) → anyarray`

例如 `array_fill(7,ARRAY[3])`。该样例得到 `{7,7,7}`。

## array_length

返回指定维的长度、下界或上界。不存在的维度返回 NULL。

- `array_length(anyarray, integer) → integer`

目录重载（参数 → 返回）

- `array_length(anyarray, integer) → integer`

例如 `array_length(ARRAY[2,4,6],1)`。该样例得到 `3`。

## array_lower

返回指定维的长度、下界或上界。不存在的维度返回 NULL。

- `array_lower(anyarray, integer) → integer`

目录重载（参数 → 返回）

- `array_lower(anyarray, integer) → integer`

例如 `array_lower(ARRAY[2,4,6],1)`。该样例得到 `1`。

## array_ndims

array_ndims / cardinality，分别返回维数、各维元素总数。cardinality 对空数组返回 0。

- `array_ndims(anyarray) → integer`

目录重载（参数 → 返回）

- `array_ndims(anyarray) → integer`

例如 `array_ndims(ARRAY[[2,4],[6,8]])`。该样例得到 `2`。

## array_position

array_position / array_positions，按 IS NOT DISTINCT FROM 语义查找一维数组。分别返回首个下标（可给起点）或全部下标。

- `array_position(anycompatiblearray, anycompatible [, integer ]) → integer`

目录重载（参数 → 返回）

- `array_position(anycompatiblearray, anycompatible) → integer`
- `array_position(anycompatiblearray, anycompatible, integer) → integer`

例如 `array_position(ARRAY[2,4,2],2)`。该样例得到 `1`。

## array_positions

array_position / array_positions，按 IS NOT DISTINCT FROM 语义查找一维数组。分别返回首个下标（可给起点）或全部下标。

- `array_positions(anycompatiblearray, anycompatible) → integer[]`

目录重载（参数 → 返回）

- `array_positions(anycompatiblearray, anycompatible) → integer[]`

例如 `array_positions(ARRAY[2,4,2],2)`。该样例得到 `{1,3}`。

## array_prepend

array_append / array_prepend / array_cat，分别把元素添在尾部、放到头部，或拼接两个数组。

- `array_prepend(anycompatible, anycompatiblearray) → anycompatiblearray`

目录重载（参数 → 返回）

- `array_prepend(anycompatible, anycompatiblearray) → anycompatiblearray`

例如 `array_prepend(2,ARRAY[4,6])`。该样例得到 `{2,4,6}`。

## array_remove

移除或替换匹配的数组元素，可匹配 NULL。

- `array_remove(anycompatiblearray, anycompatible) → anycompatiblearray`

目录重载（参数 → 返回）

- `array_remove(anycompatiblearray, anycompatible) → anycompatiblearray`

例如 `array_remove(ARRAY[2,4,2],2)`。该样例得到 `{4}`。

## array_replace

移除或替换匹配的数组元素，可匹配 NULL。

- `array_replace(anycompatiblearray, anycompatible, anycompatible) → anycompatiblearray`

目录重载（参数 → 返回）

- `array_replace(anycompatiblearray, anycompatible, anycompatible) → anycompatiblearray`

例如 `array_replace(ARRAY[2,4,2],2,6)`。该样例得到 `{6,4,6}`。

## array_sample

从第一维无放回随机抽样，或沿第一维随机打乱。每次结果可不同。

- `array_sample(array anyarray, n integer) → anyarray`

目录重载（参数 → 返回）

- `array_sample(anyarray, integer) → anyarray`

例如 `array_sample(ARRAY[2,4,6],2)`。

## array_shuffle

从第一维无放回随机抽样，或沿第一维随机打乱。每次结果可不同。

- `array_shuffle(anyarray) → anyarray`

目录重载（参数 → 返回）

- `array_shuffle(anyarray) → anyarray`

例如 `array_shuffle(ARRAY[2,4,6])`。

## array_to_string

以分隔符连接元素，可指定 NULL 的替代文本。

- `array_to_string(array anyarray, delimiter text [, null_string text ]) → text`

目录重载（参数 → 返回）

- `array_to_string(anyarray, text) → text`
- `array_to_string(anyarray, text, text) → text`

例如 `array_to_string(ARRAY[2,NULL,4],';','NA')`。该样例得到 `2;NA;4`。

## array_upper

返回指定维的长度、下界或上界。不存在的维度返回 NULL。

- `array_upper(anyarray, integer) → integer`

目录重载（参数 → 返回）

- `array_upper(anyarray, integer) → integer`

例如 `array_upper(ARRAY[2,4,6],1)`。该样例得到 `3`。

## cardinality

array_ndims / cardinality，分别返回维数、各维元素总数。cardinality 对空数组返回 0。

- `cardinality(anyarray) → integer`

目录重载（参数 → 返回）

- `cardinality(anyarray) → integer`

例如 `cardinality(ARRAY[[2,4],[6,8]])`。该样例得到 `4`。

## trim_array

从数组第一维末尾去掉指定个数。

- `trim_array(array anyarray, n integer) → anyarray`

目录重载（参数 → 返回）

- `trim_array(anyarray, integer) → anyarray`

例如 `trim_array(ARRAY[2,4,6],1)`。该样例得到 `{2,4}`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-array.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)
