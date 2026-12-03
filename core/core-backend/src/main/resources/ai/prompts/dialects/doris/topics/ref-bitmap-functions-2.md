# bitmap functions · BITMAP_SUBSET_IN_RANGE 至 TO_BITMAP

> 在 Apache Doris 3.x 查询 bitmap functions 的参数、写法或返回值时读。

### BITMAP_SUBSET_IN_RANGE

`BITMAP_SUBSET_IN_RANGE(<bitmap>, <range_start_include>, <range_end_exclude>)`

返回 Bitmap 指定范围内的子集 (不包括范围结束)。

示例 `select bitmap_to_string(bitmap_subset_in_range(bitmap_from_string('1,2,3,4,5'), 0, 9)) value`

### BITMAP_SUBSET_LIMIT

`BITMAP_SUBSET_LIMIT(<bitmap>, <position>, <cardinality_limit>)`

从不小于指定位置 position 开始，按照指定基数 cardinality_limit 为上限截取 Bitmap 元素，返回一个 Bitmap 子集。

示例 `select bitmap_to_string(bitmap_subset_limit(bitmap_from_string('1,2,3,4,5'), 0, 3)) value`

### BITMAP_TO_ARRAY

`BITMAP_TO_ARRAY(<bitmap>)`

将一个 Bitmap 转化成一个 Array 数组。

示例 `select bitmap_to_array(null)`

### BITMAP_TO_BASE64

`BITMAP_TO_BASE64(<bitmap>)`

将一个 Bitmap 转化成一个 Base64 编码后的字符串。

示例 `select bitmap_to_base64(null)`

### BITMAP_TO_STRING

`BITMAP_TO_STRING(<bitmap>)`

将一个 Bitmap 转化成一个逗号分隔的字符串，字符串中包含所有设置的 Bit 位。

示例 `select bitmap_to_string(null)`

### BITMAP_XOR

`BITMAP_XOR(<bitmap1>, <bitmap2>, ..., <bitmapN>)`

计算两个及以上输入 Bitmap 的差集，返回新的 Bitmap。

示例 `select bitmap_count(bitmap_xor(bitmap_from_string('2,3'), bitmap_from_string('1,2,3,4'))) cnt`

### BITMAP_XOR_COUNT

`BITMAP_XOR_COUNT(<bitmap1>, <bitmap2>, ..., <bitmapN>)`

将两个及以上 Bitmap 集合进行异或操作并返回结果集的大小。

示例 `select bitmap_xor_count(bitmap_from_string('1,2,3'), bitmap_from_string('3,4,5'))`

### SUB_BITMAP

`SUB_BITMAP(<bitmap>, <position>, <cardinality_limit>)`

从指定位置 position 开始，截取指定个数 cardinality_limit 的 Bitmap 元素，返回一个 Bitmap 子集。

示例 `select bitmap_to_string(sub_bitmap(bitmap_from_string('1,0,1,2,3,1,5'), 0, 3)) value`

### TO_BITMAP

`TO_BITMAP(<expr>)`

将一个无符号的长整型数转换为 Bitmap。

示例 `select bitmap_count(to_bitmap(10))`
