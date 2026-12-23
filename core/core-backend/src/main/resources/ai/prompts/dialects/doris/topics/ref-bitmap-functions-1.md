# bitmap functions · BITMAP_AND 至 BITMAP_REMOVE

> 在 Apache Doris 3.x 查询 bitmap functions 的参数、写法或返回值时读。

### BITMAP_AND

`BITMAP_AND(<bitmap>, <bitmap>,[, <bitmap>...])`

计算两个及以上输入的 BITMAP 的交集，返回新的 BITMAP.

示例 `select bitmap_to_string(bitmap_and(bitmap_from_string('1,2,3'), bitmap_from_string('1,2'), bitmap_from_string('1,2,3,4,5')))`

### BITMAP_AND_COUNT

`BITMAP_AND_COUNT(<bitmap>, <bitmap>,[, <bitmap>...])`

计算两个及以上输入 BITMAP 的交集，返回交集的个数。

示例 `select bitmap_and_count(bitmap_from_string('1,2,3'),bitmap_from_string('3,4,5'))`

### BITMAP_AND_NOT,BITMAP_ANDNOT

`BITMAP_AND_NOT(<bitmap1>, <bitmap2>)`

将两个 BITMAP 进行与非操作并返回计算结果，其中入参第一个叫 `基准 BITMAP`，第二个叫 `排除 BITMAP`。

### BITMAP_AND_NOT_COUNT,BITMAP_ANDNOT_COUNT

`BITMAP_AND_NOT_COUNT(<bitmap1>, <bitmap2>)`

将两个 BITMAP 进行与非操作并返回计算结果集的元素个数，其中入参第一个叫 `基准 BITMAP`，第二个叫 `排除 BITMAP`。

### BITMAP_CONTAINS

`BITMAP_CONTAINS(<bitmap>, <bigint>)`

计算输入值是否在 BITMAP 中，返回值是 boolean 值。

示例 `select bitmap_contains(to_bitmap(1),2) cnt1, bitmap_contains(to_bitmap(1),1) cnt2`

### BITMAP_COUNT

`BITMAP_COUNT(<bitmap>)`

计算输入 BITMAP 的元素个数

示例 `select bitmap_count(to_bitmap(1)) cnt`

### BITMAP_EMPTY

`BITMAP_EMPTY()`

Construct an empty BITMAP. Mainly used to fill default values during insert or stream load. For example: Returns an empty array with no elements

示例 `select bitmap_to_string(bitmap_empty())`

### BITMAP_FROM_ARRAY

`BITMAP_FROM_ARRAY(<arr>)`

将一个 TINYINT/SMALLINT/INT/BIGINT 类型的数组转化为一个 BITMAP，当输入字段不合法时，结果返回 NULL

示例 `SELECT bitmap_to_string(bitmap_from_array(array(1, 0, 1, 1, 0, 1, 0))) AS bs`

### BITMAP_FROM_BASE64

`BITMAP_FROM_BASE64(<base64_str>)`

将一个 base64 字符串（可以由 `bitmap_to_base64` 函数转换来）转化为一个 BITMAP。当输入字符串不合法时，返回 NULL。

示例 `select bitmap_to_string(bitmap_from_base64("AA==")) bts`

### BITMAP_FROM_STRING

`BITMAP_FROM_STRING(<str>)`

将一个字符串转化为一个 BITMAP，字符串是由逗号分隔的一组 unsigned bigint 数字组成。(数字取值在:0 ~ 18446744073709551615) 比如"0, 1, 2"字符串会转化为一个 Bitmap，其中的第 0, 1, 2 位被设置。当输入字段不合法时，返回 NULL

示例 `select bitmap_to_string(bitmap_from_string("0, 1, 2")) bts`

### BITMAP_HAS_ALL

`BITMAP_HAS_ALL(<bitmap1>, <bitmap2>)`

判断一个 Bitmap 是否包含另一个 Bitmap 的全部元素。

示例 `select bitmap_has_all(bitmap_from_string('0, 1, 2'), bitmap_from_string('1, 2'))`

### BITMAP_HAS_ANY

`BITMAP_HAS_ANY(<bitmap1>, <bitmap2>)`

计算两个 Bitmap 是否存在相交元素。

示例 `select bitmap_has_any(to_bitmap(1), to_bitmap(2))`

### BITMAP_HASH

`BITMAP_HASH(<expr>)`

对任意类型的输入，计算其 32 位的哈希值，并返回包含该哈希值的 Bitmap。

示例 `select bitmap_to_array(bitmap_hash('hello'))[1]`

### BITMAP_HASH64

`BITMAP_HASH64(<expr>)`

对任意类型的输入计算 64 位的哈希值，返回包含该哈希值的 Bitmap。

示例 `select bitmap_to_string(bitmap_hash64('hello'))`

### BITMAP_MAX

`BITMAP_MAX(<bitmap>)`

计算并返回 Bitmap 中的最大值。

示例 `select bitmap_max(bitmap_from_string('')) value`

### BITMAP_MIN

`BITMAP_MIN(<bitmap>)`

计算并返回 Bitmap 中的最小值。

示例 `select bitmap_min(bitmap_from_string('')) value`

### BITMAP_NOT

`BITMAP_NOT(<bitmap1>, <bitmap2>)`

计算第一个 Bitmap 减去第二个 Bitmap 之后的集合，并返回为新的 Bitmap。

示例 `select bitmap_to_string(bitmap_not(bitmap_from_string('2,3'), bitmap_from_string('1,2,3,4')))`

### BITMAP_OR

`BITMAP_OR(<bitmap1>, <bitmap2>, ..., <bitmapN>)`

计算两个及以上的 Bitmap 的并集，返回新的 Bitmap。

示例 `select bitmap_count(bitmap_or(to_bitmap(1), to_bitmap(1))) cnt`

### BITMAP_OR_COUNT

`BITMAP_OR_COUNT(<bitmap1>, <bitmap2>, ..., <bitmapN>)`

计算两个及以上输入 Bitmap 的并集，返回并集的元素个数。

示例 `select bitmap_or_count(bitmap_from_string('1,2,3'), bitmap_empty())`

### BITMAP_REMOVE

`BITMAP_REMOVE(<bitmap>, <value>)`

从 Bitmap 列中删除指定的值。

示例 `select bitmap_to_string(bitmap_remove(bitmap_from_string('1, 2, 3'), 3)) res`
