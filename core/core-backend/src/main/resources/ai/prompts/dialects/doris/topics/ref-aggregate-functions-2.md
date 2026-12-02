# aggregate functions · GROUP_CONCAT 至 TOPN_WEIGHTED

> 在 Apache Doris 3.x 查询 aggregate functions 的参数、写法或返回值时读。

### GROUP_CONCAT

`GROUP_CONCAT([DISTINCT] <str>[, <sep>] [ORDER BY { <col_name> | <expr>} [ASC | DESC]])`

GROUP_CONCAT 函数将结果集中的多行结果连接成一个字符串

### HISTOGRAM

`HISTOGRAM(<expr>[, <num_buckets>])`

HISTOGRAM（直方图）函数用于描述数据分布情况，它使用“等高”的分桶策略，并按照数据的值大小进行分桶，并用一些简单的数据来描述每个桶，比如落在桶里的值的个数。

### HLL_RAW_AGG

`HLL_RAW_AGG(<hll>)`

HLL_RAW_AGG 函数是一种聚合函数，主要用于将多个 HyperLogLog 数据结构合并成一个

### HLL_UNION_AGG

`hll_union_agg(<hll>)`

HLL_UNION_AGG 函数是一种聚合函数，主要用于将多个 HyperLogLog 数据结构合并，估算合并后基数的近似值。

### INTERSECT_COUNT

`INTERSECT_COUNT(<bitmap_column>, <column_to_filter>, <filter_values>)`

INTERSECT_COUNT 函数用于计算 Bitmap 数据结构的交集元素的数量。

### KURT,KURT_POP,KURTOSIS

`KURTOSIS(<expr>)`

KURTOSIS 函数用于计算数据的峰度值。此函数使用的公式为 第四阶中心矩 / (方差的平方) - 3。

### MAP_AGG

`MAP_AGG(<expr1>, <expr2>)`

MAP_AGG 函数用于根据多行数据中的键值对形成一个映射结构。

### MAX

`MAX(<expr>)`

MAX 函数返回表达式的最大值。

### MAX_BY

`MAX_BY(<expr1>, <expr2>)`

MAX_BY 函数用于根据指定列的最大值，返回对应的的关联值。

### MIN

`MIN(expr)`

MIN 函数返回表达式的最小值。

### MIN_BY

`MIN_BY(<expr1>, <expr2>)`

MIN_BY 函数用于根据指定列的最小值，返回对应的的关联值。

### PERCENTILE

`PERCENTILE(<col>, <p>)`

计算精确的百分位数，适用于小数据量。先对指定列降序排列，然后取精确的第 `p` 位百分数。`p` 的值介于 `0` 到 `1` 之间，如果 `p` 不指向精确的位置，则返回所指位置两侧相邻数值在 `p` 处的线性插值，注意这不是两数字的平均数。特殊情况： - 当输入的列为 `NULL` 时，返回 `NULL`

### PERCENTILE_APPROX

`PERCENTILE_APPROX(<col>, <p> [, <compression>])`

Returns a DOUBLE value representing the calculated approximate percentile.

### PERCENTILE_APPROX_WEIGHTED

`PERCENTILE_APPROX_WEIGHTED(<col>, <weight>, <p> [, <compression>])`

`PERCENTILE_APPROX_WEIGHTED` 函数用于计算带权重的近似百分位数，主要用于需要考虑数值重要性的场景。它是 `PERCENTILE_APPROX` 的加权版本，允许为每个值指定一个权重。

### PERCENTILE_ARRAY

`PERCENTILE_ARRAY(<col>, <array_p>)`

`PERCENTILE_ARRAY` 函数用于计算精确的百分位数数组，允许一次性计算多个百分位数值。这个函数主要适用于小数据量。

### QUANTILE_UNION

`QUANTILE_UNION(<query_state>)`

`QUANTILE_UNION` 函数用于合并多个分位数计算的中间结果。这个函数通常与 `QUANTILE_STATE` 配合使用，特别适用于需要分阶段计算分位数的场景。

### RETENTION

`RETENTION(<event_1> [, <event_2>, ... , <event_n>])`

留存函数将一组条件作为参数，类型为 1 到 32 个`UInt8`类型的参数，用来表示事件是否满足特定条件。任何条件都可以指定为参数。

### SEQUENCE_COUNT

`SEQUENCE_COUNT(<pattern>, <timestamp>, <cond_1> [, <cond_2>, ..., <cond_n>])`

计算与模式匹配的事件链的数量。该函数搜索不重叠的事件链。当前链匹配后，它开始搜索下一个链。

### SEQUENCE_MATCH

`SEQUENCE_MATCH(<pattern>, <timestamp>, <cond_1> [, <cond_2>, ..., <cond_n>])`

检查序列是否包含与模式匹配的事件链。

### SKEW,SKEW_POP,SKEWNESS

`SKEWNESS(<col>)`

返回表达式的 斜度。 用来计算斜度的公式是 `3阶中心矩 / ((方差)^{1.5})`, 当方差为零时，`SKEWNESS` 会返回 `NULL`。

### STDDEV,STDDEV_POP

`STDDEV(<expr>)`

返回 expr 表达式的标准差

### STDDEV_SAMP

`STDDEV_SAMP(<expr>)`

返回 expr 表达式的样本标准差

### SUM

`SUM(<expr>)`

用于返回选中字段所有值的和。

### SUM0

`SUM0(<expr>)`

用于返回选中字段所有值的和。与 SUM 函数不同的是，当输入值全为 NULL 时，SUM0 返回 0 而不是 NULL。

### TOPN

`TOPN(<expr>, <top_num> [, <space_expand_rate>])`

TOPN 函数用于返回指定列中出现频率最高的 N 个值。它是一个近似计算函数，返回结果的顺序是按照计数值从大到小排序。

### TOPN_ARRAY

`TOPN_ARRAY(<expr>, <top_num> [, <space_expand_rate>])`

TOPN_ARRAY 函数返回指定列中出现频率最高的 N 个值的数组。与 TOPN 函数不同，TOPN_ARRAY 返回一个数组类型，便于后续处理和分析。

### TOPN_WEIGHTED

`TOPN_WEIGHTED(<expr>, <weight>, <top_num> [, <space_expand_rate>])`

TOPN_WEIGHTED 函数返回指定列中出现频率最高的 N 个值，并且可以为每个值指定权重。与普通的 TOPN 函数不同，TOPN_WEIGHTED 允许通过权重来调整值的重要性。
