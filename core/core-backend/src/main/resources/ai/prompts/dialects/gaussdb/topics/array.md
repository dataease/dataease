# GaussDB 数组函数

> 数组追加、拼接、元素定位、拆行和数组维度时读。

### _pg_keysequal

- `information_schema._pg_keysequal(smallint[], smallint[])` → boolean。
  比较两个 smallint 数组。

### array_append

- `array_append(anyarray, anyelement)` → anyarray。在数组末端追加一个元素。

### array_cat

- `array_cat(anyarray, anyarray)` → anyarray。按顺序连接两个数组。

### array_delete

- `array_delete(anyarray)` → anyarray。

### array_deleteidx

- `array_deleteidx(anyarray, int)` → anyarray。关联设置 a_format_dev_version, a_format_version。

### array_dims

- `array_dims(anyarray)` → text。将各维下标区间表示为文本。示例 `array_dims(ARRAY[3,5])`。

### array_except

- `array_except(anyarray, anyarray)` → anyarray。一维数组的并、交或差；重复元素的处理与 distinct 变体分开。

### array_except_distinct

- `array_except_distinct(anyarray, anyarray)` → anyarray。计算一维数组集合运算并去重。

### array_exists

- `array_exists(anyarray, int)` → boolean。

### array_extendnull

- `array_extendnull(anyarray, int)` → anyarray。
- `array_extendnull(anyarray, int, int)` → anyarray。关联设置 a_format_dev_version, a_format_version。

### array_intersect

- `array_intersect(anyarray, anyarray)` → anyarray。一维数组的并、交或差；重复元素的处理与 distinct 变体分开。

### array_intersect_distinct

- `array_intersect_distinct(anyarray, anyarray)` → anyarray。计算一维数组集合运算并去重。

### array_length

- `array_length(anyarray, int)` → int。按维度计算长度。 例如 `array_length(ARRAY[4,5,6],1)` 得 3。

### array_lower

{{shared:pg/array-bounds}}

- `array_lower(anyarray, int)` → int。返回指定维度的下界。示例 `array_lower(ARRAY[3,5],1)`。

### array_ndims

- `array_ndims(anyarray)` → int。查询数组维数。示例 `array_ndims(ARRAY[3,5])`。

### array_next

- `array_next(anyarray, int)` → int。

### array_positions

- `array_positions(anyarray, anyelement)` → int[]。查找匹配元素的全部下标。

### array_prepend

- `array_prepend(anyelement, anyarray)` → anyarray。把一个元素放到数组头部。

### array_prior

- `array_prior(anyarray, int)` → int。

### array_sort

- `array_sort(anyarray)` → anyarray。

### array_to_string

- `array_to_string(anyarray, text [, text])` → text。把元素按指定分隔符连接成文本。

### array_trim

- `array_trim(anyarray, int)` → anyarray。

### array_union

- `array_union(anyarray, anyarray)` → anyarray。一维数组的并、交或差；重复元素的处理与 distinct 变体分开。

### array_union_distinct

- `array_union_distinct(anyarray, anyarray)` → anyarray。计算一维数组集合运算并去重。

### array_upper

- `array_upper(anyarray, int)` → int。返回指定维度的上界。示例 `array_upper(ARRAY[3,5],1)`。

### cardinality

- `cardinality(anyarray)` → integer。统计数组所有维度的元素总数。
  集中式 V2.0-8.x 手册给出空数组结果 0。openGauss 5.0.0 A 模式缺少该重载，可用以下表达式。

  ```sql
  CASE WHEN a IS NULL THEN NULL
       ELSE CAST((SELECT COUNT(*) FROM unnest(a)) AS integer)
  END
  ```

  该实例上，NULL 数组得到 SQL NULL，空数组得到 0，含元素 7 和 NULL 的数组得到 2，返回类型均为 integer。
  空整型数组的 array_length(a,1) 在该实例为 0；产品版本未知时请核对空维度的结果。

### string_to_array

- `string_to_array(text, text [, text])` → text[]。把分隔文本拆成单个数组值。

### unnest

- `unnest(anyarray)` → setof anyelement。把集合的元素展开为多行，按具体重载区分 SQL 数组与集合类型。示例 `unnest(ARRAY[3,5])`。
- `unnest(anynesttable)` → setof anyelement。把集合的元素展开为多行，按具体重载区分 SQL 数组与集合类型。
- `unnest(anyindexbytable)` → setof anyelement。把集合的元素展开为多行，按具体重载区分 SQL 数组与集合类型。
