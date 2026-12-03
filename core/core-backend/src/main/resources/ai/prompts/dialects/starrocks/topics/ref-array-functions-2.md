# array functions · cardinality 至 unnest

> 在 StarRocks 3.5 按数组下标取值、计算长度或把数组展开为行时读。

### cardinality

`INT cardinality(any_array)`

计算数组中的元素个数，返回值类型是 INT。如果输入参数是 NULL，返回值也是 NULL。数组中的 NULL 元素会计入长度，比如 `[1,2,3,null]` 会计算为 4 个元素。

示例 `select cardinality([1,2,3])`

### element_at

`element_at(any_array, position)`

SQL ARRAY 的首项下标为 1，JSON 路径中首项下标为 0。
`ELEMENT_AT([10,20],1)` 得到 10，位置 0 或 3 得到 SQL NULL。输入数组为 NULL 时也返回 SQL NULL。

示例 `select element_at([2,3,11],3)`

### reverse

`reverse(param)`

将字符串或数组反转，返回的字符串或数组的顺序和源字符串或数组的顺序相反。

示例 `SELECT REVERSE([4,1,5,8])`

### unnest

`unnest(array0[, array1 ...])`

UNNEST 是一种表函数 (table function)，用于将一个数组展开成多行。
