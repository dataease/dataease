# array functions · all_match 至 arrays_overlap

> 在 StarRocks 3.5 查询 array functions 的参数、写法或返回值时读。

### all_match

`all_match(lambda_function, arr1, arr2...)`

判断数组中的所有元素是否都匹配谓词中 (predicate) 指定的条件。

### any_match

`any_match(lambda_function, arr1, arr2...)`

判断数组中是否有元素匹配谓词中 (predicate) 指定的条件。

### array_agg

`ARRAY_AGG([distinct] col [order by col0 [desc | asc] [nulls first | nulls last] ...])`

将一列中的值（包括空值 null）串联成一个数组（多行转一行）。在 3.0 版本之前，该函数不保证数组里元素的顺序。从 3.0 版本开始，array_agg() 支持使用 ORDER BY 对数组里的元素进行排序。

### array_append

`array_append(any_array, any_element)`

在数组末尾添加一个新的元素。返回 ARRAY 类型的值。

示例 `select array_append([1, 2], 3)`

### array_avg

`array_avg(array(type))`

求取一个ARRAY中的所有数据的平均数，返回这个结果。

示例 `select array_avg([11, 11, 12])`

### array_concat

`array_concat(input0, input1, ...)`

将多个数组拼接成一个数组。拼接后的数组包含多个数组里的所有元素。待拼接的数组元素类型可以相同，也可以不同，但是建议对相同元素类型的数组进行拼接。

示例 `select array_concat([57.73,97.32,128.55,null,324.2], [3], [5]) as res`

### array_contains

`array_contains(any_array, any_element)`

检查数组中是否包含某个元素，是的话返回 1，否则返回 0。

示例 `select array_contains(["apple","orange","pear"], "orange")`

### array_contains_all

`BOOLEAN array_contains_all(arr1, arr2)`

检查数组`arr1`是否包含数组`arr2`中的所有元素，即`arr2`是否为`arr1`的子集。是的话返回`1`，否则返回`0`。

### array_contains_seq

`BOOLEAN array_contains_seq(arr1, arr2)`

检查数组 `array2` 的所有元素是否以完全相同的顺序出现在数组 `array1` 中。当且仅当 `array1 = prefix + array2 + suffix` 时，函数返回 `1`。

### array_cum_sum

`array_cum_sum(array(bigint))`

`array_cum_sum(array(double))`

对数组中的元素进行向前累加。

示例 `select array_cum_sum([11, 11, 12])`

### array_difference

`array_difference(input)`

对于数值型数组，返回相邻两个元素的差(从后者中减去前者)构成的数组。

示例 `SELECT array_difference([342, 32423, 213, 23432])`

### array_distinct

`array_distinct(array)`

数组元素去重。

### array_filter

`array_filter(array, array<bool>)`

`array_filter(lambda_function, arr1,arr2...)`

Returns values from an array that matches the given filter.

### array_flatten

`array_flatten(param)`

array_flatten flattens one layer of nested arrays. The data type of the return value is an array type after flattening one layer.

示例 `SELECT array_flatten([[1, 2], [1, 4]]) as res`

### array_generate

`ARRAY array_generate([start,] end [, step])`

生成一个包含数值元素的数组，数值范围在 `start` 和 `end` 之间，步长为 `step`。

### array_intersect

`array_intersect(input0, input1, ...)`

对于多个同类型数组，返回交集。

### array_join

`array_join(array, sep[, null_replace_str])`

将数组中的所有元素连接生成一个字符串。

### array_length

`INT array_length(any_array)`

计算数组中的元素个数，返回值类型是 INT。如果输入参数是 NULL，返回值也是 NULL。数组中的 NULL 元素会计入长度。

示例 `select array_length([1,2,3])`

### array_map

`array_map(lambda_function, arr1, arr2...)`

`array_map(arr1, arr2..., lambda_function)`

### array_max

`array_max(array(type))`

求取一个ARRAY中的所有数据中的最大值，返回这个结果。

示例 `select array_max([113, 11, 12])`

### array_min

`array_min(array(type))`

求取一个ARRAY中的所有数据中的最小值，返回这个结果。

示例 `select array_min([113, 11, 12])`

### array_position

`array_position(any_array, any_element)`

获取数组中某个元素位置，是的话返回位置，否则返回0.

示例 `select array_position(["apple","orange","pear"], "orange")`

### array_remove

`array_remove(any_array, any_element)`

从数组中移除指定元素。

示例 `select array_remove([1,2,3,null,3], 3)`

### array_repeat

`array_repeat(element, count)`

array_repeat returns an array containing a given element repeated a specified number of times. The data type of the return value is the ARRAY type of element.

### array_slice

`array_slice(input, offset, length)`

返回数组的一个数组片段。根据 `offset` 指定的位置，从 `input` 中截取长度为 `length` 的数组片段。

### array_sort

`array_sort(array)`

对数组中的元素进行升序排列。

### array_sortby

`array_sortby(array0, array1)`

`array_sortby(<lambda function>, array0 [, array1...])`

`array_sortby(array0, array1, [array2, array3...])`

Returns an array.

### array_sum

`array_sum(array(type))`

`array_sum(lambda_function, arr1,arr2...) = array_sum(array_map(lambda_function, arr1,arr2...))`

对数组中的所有元素求和。

示例 `select array_sum([11, 11, 12])`

### array_to_bitmap

`BITMAP array_to_bitmap(array)`

将 array 类型转化为 bitmap 类型。该函数从 2.3 版本开始支持。

### array_unique_agg

`ARRAY_UNIQUE_AGG(col)`

将一列中的 distinct 值（包括空值 null）串联成一个数组（多行转一行）。

### arrays_overlap

`arrays_overlap(input0, input1)`

判断两个相同类型的数组中是否包含相同的元素。返回`1`代表存在相同元素，返回`0`代表不存在相同元素。

示例 `select arrays_overlap([11, 9, 3, 2], [null, 11])`
