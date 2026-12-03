# aggregate functions · any_value 至 stddev,stddev_pop,std

> 在 StarRocks 3.5 需要每组一行、精确或近似去重、HLL_UNION_AGG、方差或百分位时读。

### any_value

`ANY_VALUE(expr)`

在包含 `GROUP BY` 的聚合查询中，该函数用于从每个聚合分组中随机选择一行返回。

### approx_count_distinct

`APPROX_COUNT_DISTINCT(expr)`

估算非空值的不同个数；精确的业务人数用 COUNT(DISTINCT col)。

### approx_top_k

`APPROX_TOP_K(<expr> [ , <k> [ , <counter_num> ] ] )`

返回表达式 `expr` 中最常出现的 `k` 个项目以及每个项目出现的近似次数。

### avg

`AVG([DISTINCT] expr)`

返回组内非 NULL 数值的算术平均值，DISTINCT 先对输入值去重。

示例 `SELECT AVG(amount) FROM orders`

### bitmap

`BITMAP_UNION(expr)`

按组对输入的 BITMAP 值取并集，返回 BITMAP。只需并集中的不同元素数时可用 `BITMAP_UNION_COUNT(expr)`。

### corr

`CORR(expr1, expr2)`

返回两个随机变量的皮尔逊相关系数（correlation coefficient）。该函数从 2.5.10 版本开始支持，也可用作窗口函数。

### count

COUNT(*) 计所有行，COUNT(expr) 计非空值，COUNT(DISTINCT expr) 精确计不同的非空值。
COUNT(DISTINCT x,y) 跳过任一项为 NULL 的组合。

金额 10、10、25、NULL 的总行数、非空金额数、不同金额数依次为 4、3、2。

### count_if

`COUNT_IF(condition)`

计算满足指定条件（即条件表达试的结果为 `true`）的记录数。

### covar_pop

`COVAR_POP(expr1, expr2)`

返回两个随机变量的总体协方差。该函数从 2.5.10 版本开始支持，也可用作窗口函数。

### covar_samp

`COVAR_SAMP(expr1, expr2)`

返回两个随机变量的样本协方差。该函数从 2.5.10 版本开始支持，也可用作窗口函数。

### group_concat

`VARCHAR GROUP_CONCAT([DISTINCT] expr [,expr ...] [ORDER BY {unsigned_integer | col_name | expr} [ASC | DESC] [,col_name ...]] [SEPARATOR sep])`

将分组中的多个非 NULL 值连接成一个字符串，参数 `sep` 为字符串之间的连接符，该参数可选，默认为 `,`。该函数在连接时会忽略 NULL 值。

### grouping

`GROUPING(col_expr)`

维度列参与当前分组层级时返回 0，小计或总计把该列折叠时返回 1。可区分实际数据中的 NULL 和汇总占位。

### grouping_id

`GROUPING_ID(expr)`

用于区分相同分组标准的分组统计结果。

### hll_raw_agg

`hll_raw_agg(hll)`

此函数为聚合函数，用于聚合 HLL 类型的字段，返回的还是 HLL 类型。

### hll_union

`hll_union(hll)`

返回一组 HLL 值的并集。

### hll_union_agg

`HLL_UNION_AGG(hll)`

对 HLL 状态求并集后返回估算基数。需要继续合并的 HLL 状态时使用 HLL_UNION 或 HLL_RAW_AGG。

### mann_whitney_u_test

`MANN_WHITNEY_U_TEST (sample_data, sample_treatment[, alternative[, continuity_correction]])`

Mann–Whitney U 检验比较两组数值。组别由布尔字段划分，返回包含 U 统计量和 p 值的 JSON 数组。

### max

`MAX(expr)`

返回 expr 表达式的最大值。

### max_by

`max_by(x,y)`

返回与 `y` 的最大值相关联的 `x` 值。比如 `SELECT max_by(subject, exam_result) FROM exam;` 表示返回 `exam` 表中考试得分最高的科目。该函数从 2.5 版本开始支持。

### min

`MIN(expr)`

返回 expr 表达式的最小值。

### min_by

`min_by(x,y)`

返回与 `y` 的最小值关联的 `x` 值。比如 `SELECT min_by(subject, exam_result) FROM exam;` 表示返回 `exam` 表中考试得分最低的科目。

### multi_distinct_count

`multi_distinct_count(expr)`

返回 `expr` 中去除重复值后的行数，功能等同于 COUNT(DISTINCT expr)。

### multi_distinct_sum

`multi_distinct_sum(expr)`

返回 `expr` 中去除重复值后的总和，功能等同于 sum(distinct expr)。

### percentile_approx

`DOUBLE PERCENTILE_APPROX(expr, DOUBLE p[, DOUBLE compression])`

返回第 p 个百分位点的近似值。

### percentile_cont

`PERCENTILE_CONT (expr, percentile)`

计算精确百分位数。该函数使用连续分布模型，如果未找到与百分位完全匹配的值，则返回临近两个值的线性插值。

### percentile_disc

`PERCENTILE_DISC (expr, percentile)`

计算百分位数。和 percentile_cont 不同的是，该函数如果未找到与百分位完全匹配的值，则默认返回临近两个值中较大的值。

### percentile_disc_lc

`PERCENTILE_DISC_LC (expr, percentile)`

计算百分位数。和 percentile_disc 行为一致. 但是实现算法不同 percentile_disc 需要获取所有的输入数据，通过归并排序获取百分位的值需要消耗的内存为所有输入数据的内存。而 percentile_disc_lc 是构建一个 key->count的一个hash表，因此当输入的基数比较低的时候即使输入的数据量很大也没有明显的内存增长。

### retention

`ARRAY retention(ARRAY input)`

retention (留存函数）用于计算一段时间内的用户留存情况。该函数接收 1 到 31 个条件，从第一个条件开始判断事件是否满足条件，如果条件满足则输出 1，不满足则输出 0，最终返回 0 和 1 的数组。通过统计结果为 1 的数据，计算用户留存率。

### std

`STD(expr)`

返回 `expr` 表达式的标准差。从 2.5.10 版本开始，该函数也可以用作窗口函数。

### stddev,stddev_pop,std

`STDDEV(expr)`

返回 `expr` 表达式的总体标准差。从 2.5.10 版本开始，该函数也可以用作窗口函数。
