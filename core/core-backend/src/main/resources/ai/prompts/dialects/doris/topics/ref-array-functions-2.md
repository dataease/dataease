# array functions · array_match_any 至 COUNTEQUAL

> 在 Apache Doris 3.x 查询 array functions 的参数、写法或返回值时读。

### array_match_any

`array_match_any(lambda, <arr> [, <arr> ...])`

检查数组中是否有任何元素满足给定条件。如果数组包含 NULL 元素且所有非 NULL 元素都不满足条件，则返回 NULL。

示例 `SELECT array_match_any(x -> x > 5, [1, 2, 3, 4, 7])`

### ARRAY_PRODUCT

`ARRAY_PRODUCT(<arr>)`

计算数组中所有元素的乘积

示例 `SELECT ARRAY_PRODUCT([1, 2, 3]),ARRAY_PRODUCT([1, NULL, 3]),ARRAY_PRODUCT([NULL])`

### ARRAY_PUSHBACK

`ARRAY_PUSHBACK(<arr>, <value>)`

将 value 添加到数组的尾部。

示例 `SELECT ARRAY_PUSHBACK([1, 2], 3),ARRAY_PUSHBACK([3, 4], 6)`

### ARRAY_PUSHFRONT

`ARRAY_PUSHFRONT(<arr>, <value>)`

将 value 添加到数组的开头

示例 `SELECT ARRAY_PUSHFRONT([1, 2], 3),ARRAY_PUSHFRONT([3, 4], 6)`

### ARRAY_RANGE

`ARRAY_RANGE(<end>)`

`ARRAY_RANGE(<start>, <end>)`

`ARRAY_RANGE(<start>, <end>, <step>)`

`ARRAY_RANGE(<start_datetime>, <end_datetime>)`

`ARRAY_RANGE(<start_datetime>, <end_datetime>, INTERVAL <interval_step> <unit>)`

1. 生成 int 数组 2. 生成日期时间数组

示例 `SELECT ARRAY_RANGE(0,20,2),ARRAY_RANGE(cast('2019-05-15 12:00:00' as datetimev2(0)), cast('2022-05-17 12:00:00' as datetimev2(0)), interval 2 year)`

### ARRAY_REMOVE

`ARRAY_REMOVE(<arr>, <val>)`

移除数组中所有的指定元素

示例 `SELECT ARRAY_REMOVE(['test', NULL, 'value'], 'value')`

### ARRAY_REPEAT

`ARRAY_REPEAT(<element>, <n>)`

生成一个包含 n 个重复元素 T 的数组

示例 `SELECT ARRAY_REPEAT("hello", 2),ARRAY_REPEAT(12345, 3)`

### ARRAY_REVERSE_SORT

`ARRAY_REVERSE_SORT(<arr>)`

将数组中的元素降序排列

示例 `SELECT ARRAY_REVERSE_SORT([1, 2, 3, 6]),ARRAY_REVERSE_SORT([1, 4, 3, 5, NULL]),ARRAY_REVERSE_SORT([NULL])`

### ARRAY_REVERSE_SPLIT

`ARRAY_REVERSE_SPLIT(<arr>, <cond>)`

`ARRAY_REVERSE_SPLIT(<lambda>, <arr> [, ...])`

1. 传入两个长度相等的 `ARRAY` 且第二个为 `Array<Boolean>`，按照 `cond` 中为 `true` 的位置右侧作为分割点，分割 `arr` 数组。 2. 高阶函数，传入一个 lambda 表达式和至少一个 `arr`，则按照 lambda 表达式运算得到的 `Array<Boolean>` 结果，其中为 `true` 的位置右侧作为分割点，分割 `arg0` 。

示例 `select array_reverse_split([1,2,3,4,5], [1,0,1,0,0])`

### ARRAY_SHUFFLE

`ARRAY_SHUFFLE(<array>, <seed>)`

将数组中元素进行随机排列

示例 `SELECT ARRAY_SHUFFLE([1, 2, 3, 6]),ARRAY_SHUFFLE([1, 4, 3, 5, NULL],1)`

### ARRAY_SIZE

`ARRAY_SIZE(<arr>)`

计算数组中元素的数量

示例 `SELECT ARRAY_SIZE(['a', 'b', 'c']),ARRAY_SIZE(NULL),ARRAY_SIZE([])`

### ARRAY_SLICE

`ARRAY_SLICE(<arr>, <off>, <len>)`

指定起始位置和长度，从一个数组中提取一部分元素，形成一个新的子数组

示例 `SELECT ARRAY_SLICE([1, 2, 3, 6],2,3),ARRAY_SLICE([1, 4, 3, 5, NULL],-2,1),ARRAY_SLICE([1, 3, 5],0)`

### ARRAY_SORT

`ARRAY_SORT(<arr>)`

将数组中的元素升序排列

示例 `SELECT ARRAY_SORT([1, 2, 3, 6]),ARRAY_SORT([1, 4, 3, 5, NULL]),ARRAY_SORT([NULL])`

### ARRAY_SORTBY

`ARRAY_SORTBY(<src>, <key>)`

`ARRAY_SORTBY(<lambda>, <arr> [, ...])`

首先将 key 列升序排列，然后将 src 列按此顺序排序后的对应列做为结果返回; 如果输入数组 src 为 NULL，则返回 NULL。 如果输入数组 key 为 NULL，则直接返回 src 数组。 如果输入数组 key 元素包含 NULL, 则输出的排序数组会将 NULL 放在最前面。

示例 `select array_sortby(['a','b','c'],[3,2,1])`

### ARRAY_SPLIT

`ARRAY_SPLIT(<arr>, <cond>)`

`ARRAY_SPLIT(<lambda>, arr [, ...])`

1. 传入两个长度相等的 `ARRAY` 且第二个为 `Array<Boolean>`，则按照 `cond` 中为 `true` 的位置左侧作为分割点，分割 `arr` 。 2. 高阶函数，传入一个 lambda 表达式和至少一个 `ARRAY arr`，则按照 lambda 表达式运算得到的 `Array<Boolean>` 结果，其中为 `true` 的位置左侧作为分割点，分割 `arr` 。

示例 `select array_split([1,2,3,4,5], [1,0,1,0,0])`

### ARRAY_SUM

`ARRAY_SUM(<src>)`

计算数组中所有元素之和

示例 `SELECT ARRAY_SUM([1, 2, 3, 6]),ARRAY_SUM([1, 4, 3, 5, NULL]),ARRAY_SUM([NULL])`

### ARRAY_UNION

`ARRAY_UNION(<array>, <array> [, ... ])`

将多个数组进行合并，不包含重复元素，生成一个新数组

示例 `SELECT ARRAY_UNION([1, 2, 3, 6],[1, 2, 5]),ARRAY_UNION([1, 4, 3, 5, NULL],[1,6,10])`

### ARRAY_WITH_CONSTANT

`ARRAY_WITH_CONSTANT(<n>, <element>)`

生成一个包含 n 个重复元素 element 的数组

示例 `SELECT ARRAY_WITH_CONSTANT(2, "hello"),ARRAY_WITH_CONSTANT(3, 12345)`

### ARRAY_ZIP

`ARRAY_ZIP(<array>[, <array> ])`

将所有数组合并成一个单一的数组。结果数组包含源数组中按参数列表顺序分组的相应元素。

示例 `SELECT ARRAY_ZIP(['a', 'b', 'c'], [1, 2, 3])`

### COUNTEQUAL

`COUNTEQUAL(<arr>, <value>)`

判断数组中包含 value 元素的个数

示例 `SELECT COUNTEQUAL(NULL,1),COUNTEQUAL([1, 2, 3, 'c'],2),COUNTEQUAL([],'b')`
