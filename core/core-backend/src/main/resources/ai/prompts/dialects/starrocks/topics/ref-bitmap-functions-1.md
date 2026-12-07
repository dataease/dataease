# bitmap functions · base64_to_bitmap 至 sub_bitmap

> 在 StarRocks 3.5 做位图集合交并差、判断是否包含成员或求去重基数时读。

### base64_to_bitmap

`BITMAP base64_to_bitmap(VARCHAR bitmap)`

导入外部 bitmap 数据到 StarRocks 时，需要先对 bitmap 数据进行序列化和 Base64 编码，生成 Base64 字符串。导入字符串到 StarRocks 时再进行 Base64 到 bitmap 的转化。 该函数用于将 Base64 编码的字符串转化为 bitmap。

### bitmap_agg

`BITMAP_AGG(col)`

将一列中的多行非 NULL 数值合并成一行 BITMAP 值，即多行转一行。

### bitmap_and

`BITMAP BITMAP_AND(BITMAP lhs, BITMAP rhs)`

计算两个 bitmap 的交集，返回新的 bitmap。

### bitmap_andnot

`bitmap_andnot(BITMAP lhs, BITMAP rhs)`

计算两个输入的 bitmap 的差集。差集是指包含所有存在于第一个集合且不存在于第二个集合的元素的集合。

示例 `select bitmap_to_string(bitmap_andnot(bitmap_from_string('1, 3'), bitmap_from_string('2'))) cnt`

### bitmap_contains

`BOOLEAN BITMAP_CONTAINS(BITMAP bitmap, BIGINT input)`

检查一个整数是否属于位图集合。例如 `BITMAP_FROM_STRING('2,2,7')` 只有两个成员，查询 9 返回 0。

### bitmap_count

`INT BITMAP_COUNT(any_bitmap)`

统计 bitmap 中不重复值的个数。

### bitmap_empty

`BITMAP_EMPTY()`

构造无成员的 BITMAP，使用 BITMAP_COUNT 得到整数基数。

示例 `SELECT BITMAP_COUNT(BITMAP_EMPTY())`

### bitmap_from_binary

`BITMAP bitmap_from_binary(VARBINARY str)`

将特定格式的 Varbinary 类型的字符串转换为 Bitmap。可用于导入 Bitmap 数据到 StarRocks。

示例 `select bitmap_to_string(bitmap_from_binary(bitmap_to_binary(bitmap_from_string("0,1,2,3"))))`

### bitmap_from_string

`BITMAP BITMAP_FROM_STRING(VARCHAR input)`

将一个字符串转化为一个 bitmap，字符串由逗号分隔的一组 UInt64 数字组成。比如将 "0, 1, 2" 字符串转化为一个 bitmap，会对其中的第 0，1，2 位会进行设置，当输入字段不合法时返回 NULL。

### bitmap_has_any

`BOOLEAN BITMAP_HAS_ANY(BITMAP lhs, BITMAP rhs)`

计算两个 Bitmap 列是否存在相交元素，返回值是 Boolean 值。

### bitmap_hash

`BITMAP BITMAP_HASH(expr)`

对任意类型的输入计算 32 位的哈希值，返回包含该哈希值的 bitmap。

示例 `select bitmap_to_string(bitmap_hash('hello'))`

### bitmap_intersect

`BITMAP BITMAP_INTERSECT(BITMAP value)`

输入一组 bitmap 值，求这一组 bitmap 值的交集，并返回。

### bitmap_max

`bitmap_max(bitmap)`

获取Bitmap中的最大值。如果Bitmap为NULL，则返回NULL。如果Bitmap为空，默认返回NULL。

示例 `select bitmap_max(bitmap_from_string("1, 16501189037412846863"))`

### bitmap_min

`bitmap_min(bitmap)`

获取Bitmap中的最小值。如果Bitmap为NULL，则返回NULL。如果Bitmap为空，默认返回NULL。

示例 `select bitmap_min(bitmap_from_string("16501189037412846863"))`

### bitmap_or

`BITMAP BITMAP_OR(BITMAP lhs, BITMAP rhs)`

计算两个输入的 bitmap 的并集，并返回新的 bitmap。并集指将两个集合中的所有元素合并在一起后组成的集合。重复元素只计入一次。

### bitmap_remove

`bitmap_remove(BITMAP lhs, BIGINT input)`

从 Bitmap 中删除指定的数值。

### bitmap_subset_in_range

`BITMAP bitmap_subset_in_range(BITMAP src, BIGINT start_range, BIGINT end_range)`

从 Bitmap 中返回取值在指定范围内的元素。返回的元素是 Bitmap 的子集。

### bitmap_subset_limit

`BITMAP bitmap_subset_limit(BITMAP src, BIGINT start_range, BIGINT limit)`

根据指定的起始值，从 BITMAP 中截取指定个数的元素。返回的元素是 Bitmap 的子集。

### bitmap_to_array

`ARRAY<BIGINT> BITMAP_TO_ARRAY (bitmap)`

将 BITMAP 中的所有值组合成 BIGINT 类型的数组。

示例 `select bitmap_to_array(bitmap_from_string("1, 7"))`

### bitmap_to_base64

`VARCHAR bitmap_to_base64(BITMAP bitmap)`

将 bitmap 转换为 Base64 字符串。该函数从 2.5 版本开始支持。

示例 `select bitmap_to_base64(bitmap_from_string("0, 1, 2, 3"))`

### bitmap_to_binary

`VARBINARY bitmap_to_binary(BITMAP bitmap)`

将 Bitmap 根据 StarRocks 定义的规则，转换为二进制字符串。

示例 `select hex(bitmap_to_binary(bitmap_from_string("0, 1, 2, 3")))`

### bitmap_to_string

`VARCHAR BITMAP_TO_STRING(BITMAP input)`

将一个 bitmap 转化成一个逗号分隔的字符串。字符串中包含 bitmap 中所有 bit 位。输入是 null 的话会返回 null。

### bitmap_union

`BITMAP BITMAP_UNION(BITMAP value)`

输入一组 bitmap 值，求这一组 bitmap 值的并集。

### bitmap_union_count

`BIGINT bitmap_union_count(BITMAP value)`

计算输入的一组 bitmap 值的并集，并返回并集的基数。该函数从 2.3 版本开始支持。

### bitmap_union_int

`BIGINT bitmap_union_int(expr)`

聚合函数，计算 TINYINT，SMALLINT 和 INT 类型的列中不同值的个数，返回值和 COUNT(DISTINCT expr) 相同。

### bitmap_xor

`bitmap_xor(BITMAP lhs, BITMAP rhs)`

计算两个 Bitmap 中不重复元素所构成的集合，逻辑上等价于 `bitmap_andnot(bitmap_or(lhs, rhs), bitmap_and(lhs, rhs))`(补集)。

示例 `select bitmap_to_string(bitmap_xor(bitmap_from_string('1, 3'), bitmap_from_string('2'))) cnt`

### intersect_count

`BIGINT INTERSECT_COUNT(bitmap_column, column_to_filter, filter_values)`

计算两个 bitmap 之间相同元素的个数，不要求数据分布正交。第一个参数是 Bitmap 列，第二个参数是用来过滤的维度列，第三个参数是变长参数，含义是过滤维度列的不同取值。如果没有相同元素，则返回 0。

### sub_bitmap

`BITMAP sub_bitmap(BITMAP src, BIGINT offset, BIGINT len)`

根据 `offset` 指定的起始位置，从 BITMAP 类型的 `src` 中截取 `len` 个元素，返回的元素为 `src` 的子集。该函数主要用于分页查询相关场景。该函数从 2.5 版本开始支持。

示例 `select bitmap_to_string(sub_bitmap(bitmap_from_string('1,1,3,1,5,3,5,7,7,9'), 0, 2)) value`
