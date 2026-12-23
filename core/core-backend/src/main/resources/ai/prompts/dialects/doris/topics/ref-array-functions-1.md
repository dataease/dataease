# array functions · ARRAY | Array Functions 至 ARRAYS_OVERLAP

> 在 Apache Doris 3.x 查询 array functions 的参数、写法或返回值时读。

### ARRAY | Array Functions

`ARRAY([ <element> [, ...] ])`

根据参数构造并返回 array, 参数可以是多列或者常量

### ARRAY_APPLY

`ARRAY_APPLY(<arr>, <op>, <val>)`

数组以特定的二元条件符过滤元素，并返回过滤后的结果

示例 `select array_apply([1, 2, 3, 4, 5], ">=", 2)`

### ARRAY_AVG

`ARRAY_AVG(<arr>)`

返回数组中所有元素的平均值，数组中的`NULL`值会被跳过。空数组以及元素全为`NULL`值的数组，结果返回`NULL`值。

### ARRAY_COMPACT

`ARRAY_COMPACT(<arr>)`

从数组中删除连续地重复元素，结果值的顺序由源数组中的顺序决定。

示例 `select array_compact([1, 2, 3, 3, null, null, 4, 4])`

### ARRAY_CONCAT

`ARRAY_CONCAT(<arr1> [,<arr2> , ...])`

将输入的所有数组拼接为一个数组

示例 `select array_concat([1, 2], [7, 8], [5, 6])`

### ARRAY_CONTAINS

`1 - if value presents in an array 0 - if value does not present in an array NULL - when array is NULL`

array_contains

### ARRAY_COUNT

`ARRAY_COUNT(<arr>),`

`ARRAY_COUNT(<lambda>, <arr>[, ... ])`

使用 lambda 表达式作为输入参数，对其他输入 ARRAY 参数的内部数据进行相应的表达式计算。返回使得 `lambda(array1[i], ...)` 返回值不为 0 的元素数量。如果找不到到满足此条件的元素，则返回 0。

示例 `select array_count(x -> x, [0, 1, 2, 3])`

### ARRAY_CUM_SUM

`ARRAY_CUM_SUM(<arr>)`

返回数组的累计和。数组中的`NULL`值会被跳过，并在结果数组的相同位置设置`NULL`。

### ARRAY_DIFFERENCE

`ARRAY_DIFFERENCE(<arr>)`

计算相邻数组元素之间的差异。返回一个数组，其中第一个元素将为 0，第二个元素是 a[1]-a[0]之间的差值。 注意若 NULL 值存在，返回结果为 NULL

### ARRAY_DISTINCT

`ARRAY_DISTINCT(<arr> )`

返回去除了重复元素的数组，如果输入数组为 NULL，则返回 NULL。

### ARRAY_ENUMERATE

`ARRAY_ENUMERATE(<arr>)`

返回数组下标，例如 [1, 2, 3, …, length (arr) ]

### ARRAY_ENUMERATE_UNIQ

`ARRAY_ENUMERATE_UNIQ(<arr1> [,<arr2> , ... ])`

返回与源数组大小相同的数组，指示每个元素在具有相同值的元素中的位置，例如 array_enumerate_uniq([1, 2, 1, 4]) = [1, 1, 2, 1] 该函数也可接受多个大小相同的数组作为参数，这种情况下，返回的是数组中相同位置的元素组成的元组在具有相同值的元组中的位置。例如 array_enumerate_uniq([1, 2, 1, 1, 2], [2, 1, 2, 2, 1]) = [1, 1, 2, 3, 2]

示例 `select array_enumerate_uniq([1, 2, 3, 1, 2, 3])`

### ARRAY_EXCEPT

`ARRAY_EXCEPT(<arr1> , <arr2> )`

返回一个数组，包含所有在 array1 内但不在 array2 内的元素，不包含重复项，如果输入参数为 NULL，则返回 NULL

### ARRAY_EXISTS

`ARRAY_EXISTS([ <lambda>, ] <arr1> [, <arr2> , ...] )`

使用一个可选 lambda 表达式作为输入参数，对其他的输入 ARRAY 参数的内部数据做对应表达式计算。当计算返回非 0 时，返回 1；否则返回 0。 在 lambda 表达式中输入的参数为 1 个或多个，必须和后面的输入 array 列数量一致。在 lambda 中可以执行合法的标量函数，不支持聚合函数等。

### ARRAY_FILTER

`ARRAY_FILTER(<lambda>, <arr>)`

`ARRAY_FILTER(<arr>, <filter_column>)`

使用 lambda 表达式作为输入参数，计算筛选另外的输入参数 ARRAY 列的数据。 并过滤掉在结果中 0 和 NULL 的值。

### ARRAY_FIRST

`ARRAY_FIRST(<lambda>, <arr>)`

使用一个 lambda 表达式和一个 ARRAY 作为输入参数，lambda 表达式为布尔型，用于对 ARRAY 中的每个元素进行判断返回值。 返回数组中的第一个 lambda(arr1[i]) 值不为 0 的元素。当数组中所有元素进行 lambda(arr1[i]) 都为 0 时，结果返回`NULL`值。

示例 `select array_first(x->x>2, [1,2,3,0])`

### ARRAY_FIRST_INDEX

`ARRAY_FIRST_INDEX(<lambda>, <arr> [, ...])`

使用 lambda 表达式作为输入参数，对其他输入 ARRAY 参数的内部数据进行相应的表达式计算。返回第一个使得 `lambda(array1[i], ...)` 返回值不为 0 的索引。如果没找到满足此条件的索引，则返回 0。

示例 `select array_first_index(x->x+1>3, [2, 3, 4])`

### ARRAY_INTERSECT

`ARRAY_INTERSECT(<arr1> , <arr2> )`

返回一个数组，包含 array1 和 array2 的交集中的所有元素，不包含重复项，如果输入参数为 NULL，则返回 NULL

### ARRAY_JOIN

`ARRAY_JOIN(<arr> , <sep> [, <null_replace>])`

根据分隔符 (sep) 和替换 NULL 的字符串 (null_replace), 将数组中的所有元素组合成一个新的字符串。

### ARRAY_LAST

`ARRAY_LAST(<lambda>, <arr>)`

使用一个 lambda 表达式和一个 ARRAY 作为输入参数，lambda 表达式为布尔型，用于对 ARRAY 中的每个元素进行判断返回值。 返回数组中的最后一个 lambda(arr1[i]) 值不为 0 的元素。当数组中所有元素进行 lambda(arr1[i]) 都为 0 时，结果返回`NULL`值。

示例 `select array_last(x->x>2, [1,2,3,0])`

### ARRAY_LAST_INDEX

`ARRAY_LAST_INDEX(<lambda>, <arr> [, ...])`

使用 lambda 表达式作为输入参数，对其他输入 ARRAY 参数的内部数据进行相应的表达式计算。返回最后一个使得 `lambda(array1[i], ...)` 返回值不为 0 的索引。如果没找到满足此条件的索引，则返回 0。

示例 `select array_last_index(x -> x is null, [null, null, 1, 2])`

### ARRAY_MAP

`ARRAY_MAP(lambda, <arr> [ , <arr> ... ] )`

使用一个 lambda 表达式作为输入参数，对其他的输入 ARRAY 参数的内部数据做对应表达式计算。 在 lambda 表达式中输入的参数为 1 个或多个，必须和后面的输入 array 列数量一致。 在 lambda 中可以执行合法的标量函数，不支持聚合函数等。

### ARRAY_MATCH_ALL

`array_match_all(lambda, <arr> [, <arr> ...])`

检查数组中的所有元素是否都满足给定条件。如果数组包含 NULL 元素且所有非 NULL 元素都满足条件，则返回 NULL。

示例 `SELECT array_match_all(x -> x > 5, [1, 2, 3, 4, 7])`

### ARRAY_MAX

`ARRAY_MAX(<arr>)`

返回数组中最大的元素，数组中的`NULL`值会被跳过。空数组以及元素全为`NULL`值的数组，结果返回`NULL`值。

### ARRAY_MIN

`ARRAY_MIN(<arr>)`

返回数组中最小的元素，数组中的`NULL`值会被跳过。空数组以及元素全为`NULL`值的数组，结果返回`NULL`值。

### ARRAY_POPBACK

`ARRAY_POPBACK(<arr>)`

返回移除最后一个元素后的数组，如果输入参数为 NULL，则返回 NULL

示例 `select array_popback(['test', NULL, 'value'])`

### ARRAY_POPFRONT

`ARRAY_POPFRONT(<arr>)`

返回移除第一个元素后的数组，如果输入参数为 NULL，则返回 NULL

示例 `select array_popfront(['test', NULL, 'value'])`

### ARRAY_POSITION

`ARRAY_POSITION(<arr>, <value>)`

返回`value`在数组中第一次出现的位置/索引。

### ARRAYS_OVERLAP

`ARRAYS_OVERLAP(<left>, <right>)`

判断 left 和 right 数组中是否包含公共元素

示例 `SELECT ARRAYS_OVERLAP(['a', 'b', 'c'], [1, 2, 'b'])`
