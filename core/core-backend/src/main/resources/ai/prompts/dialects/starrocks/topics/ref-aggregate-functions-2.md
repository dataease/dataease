# aggregate functions · ds_hll_count_distinct 至 window_funnel

> 在 StarRocks 3.5 估算去重人数、求加权分位数 PERCENTILE_APPROX_WEIGHTED、求和、方差或分析漏斗时读。

### ds_hll_count_distinct

`DS_HLL_COUNT_DISTINCT(expr [, log_k [, tgt_type]])`

用 Apache DataSketches HLL 估算唯一值数量。log_k 范围 4 至 21，默认 17。tgt_type 可取 HLL_4、HLL_6 或 HLL_8。

示例 `SELECT DS_HLL_COUNT_DISTINCT(customer_id) FROM orders`

### ds_theta_count_distinct

`DS_THETA_COUNT_DISTINCT(expr)`

用 Theta Sketch 估算唯一值数量，返回 BIGINT。

示例 `SELECT DS_THETA_COUNT_DISTINCT(customer_id) FROM orders`

### percentile_approx_weight

`PERCENTILE_APPROX_WEIGHTED(expr, weight, p [, compression])`

3.5.21 实例接受 WEIGHTED 拼写。使用正的 BIGINT 权重估算 p 分位数，p 为 0 至 1，返回 DOUBLE。
需要精确分位数时按业务口径选择 PERCENTILE_CONT 或 PERCENTILE_DISC。

示例 `SELECT PERCENTILE_APPROX_WEIGHTED(amount, quantity, 0.95) FROM orders`

### stddev_samp

`STDDEV_SAMP(expr)`

返回 `expr` 表达式的样本标准差。从 2.5.10 版本开始，该函数也可以用作窗口函数。

### sum

`SUM([DISTINCT] expr)`

返回指定列所有值的总和。该函数会忽略 NULL 值，可以与 DISTINCT 运算符搭配使用。

### var_samp,variance_samp

`VAR_SAMP(expr)`

返回 `expr` 表达式的样本方差。从 2.5.10 版本开始，该函数也可以用作窗口函数。

### variance,var_pop,variance_pop

`VARIANCE(expr)`

返回表达式的总体方差。从 2.5.10 版本开始，该函数也可以用作窗口函数。

### window_funnel

`BIGINT window_funnel(BIGINT window, DATE|DATETIME time, INT mode, array[cond1, cond2, ..., condN])`

搜索滑动时间窗口内的事件列表，计算条件匹配的事件链里的最大连续事件数。该函数是一种漏斗函数，是比较常见的转化分析方法，用于分析用户在各阶段行为的转化率。
