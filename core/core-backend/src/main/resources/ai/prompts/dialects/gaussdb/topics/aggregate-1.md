# GaussDB 聚集函数（array_agg 至 stddev）

> 查按组聚合、精确去重计数、中位数、相关系数或线性预测的斜率和截距时读。

数值线性预测可用 PostgreSQL 聚合 `REGR_INTERCEPT(y,x) + 4 * REGR_SLOPE(y,x)` 估计 x=4 时的 y。
REGR_COUNT 只计 x、y 均非 NULL 的对。
样本 (1,3)、(2,5)、(3,NULL)、(NULL,11) 的有效对数为 2，斜率 2、截距 1，估计值为 9。有效 x 无变化时斜率为 NULL。
若需求是调用库中已有的训练模型，按 `predict` 专题核对模型和特征列。回归和模型预测放在数据集原生 SQL，计算字段助手不支持这些函数和子句。

### array_agg

- `array_agg(expression)` 每组返回一个数组；对元素顺序有要求时显式指定排序。示例 `ARRAY_AGG(amount)`。

### avg

- `avg(expression)` 整数输入返回 NUMBER，浮点输入返回 DOUBLE PRECISION；计算分母时忽略 NULL。示例 `AVG(amount)`。

### bit_and

- `bit_and(expression)` → 同输入类型。对分组中的位模式逐位聚合。

### bit_or

- `bit_or(expression)` → 同输入类型。对分组中的位模式逐位聚合。

### bool_and

- `bool_and(expression)` → bool。所有非空输入均为真时得到真。

### bool_or

- `bool_or(expression)` → bool。存在为真的非空输入时得到真。

### checksum

- `checksum(expression)` → numeric。

### corr

- `corr(Y, X)` → double precision。计算两列非空数值对的相关系数。示例 `CORR(revenue, units)`。

### count

- `count(expression)` → BIGINT。星号统计所有行；列实参只统计非空值。 例如 `COUNT(DISTINCT customer_id)` 统计有编号的不同客户数。
- `count(*)` → BIGINT。星号统计所有行；列实参只统计非空值。 例如 `COUNT(DISTINCT customer_id)` 统计有编号的不同客户数。

### covar_pop

- `covar_pop(Y, X)` → double precision。按数值对计算总体或样本协方差。示例 `COVAR_POP(revenue, units)`。

### covar_samp

- `covar_samp(Y, X)` → double precision。按数值对计算总体或样本协方差。示例 `COVAR_SAMP(revenue, units)`。

### default

- `default(column_name)` → text。含 B 兼容限定条件。

### DELTA

- `DELTA(numeric)` → numeric。

### every

- `every(expression)` → bool。所有非空输入均为真时得到真。

### group_concat

- `group_concat([DISTINCT | ALL] expression [,expression ...] [ORDER BY { expression [ [ ASC | DESC | USING operator ] | nlssort_expression_clause ] [ NULLS { FIRST | LAST } ] } [,...]] [SEPARATOR str_val])` → text。按组内排序和分隔符拼接文本；此函数不支持 OVER 窗口用法。

### json_agg

- `json_agg(any)` → array-json。

### json_object_agg

- `json_object_agg(any, any)` → object-json。

### KEEP

- `KEEP(DENSE_RANK { FIRST | LAST } ORDER BY expr)`

### listagg

- `listagg(expression [, delimiter]) WITHIN GROUP(ORDER BY order-list)` → text。把组内多行合并为文本，分隔符、排序和模式须匹配所选函数。

### max

- `max(expression)` → 同输入类型。在可比较的非空输入中取边界值，输出与输入类型一致。示例 `MAX(amount)`。

### median

- `median(expression) [over (query partition clause)]` 对排序后的输入取中位数。示例 `MEDIAN(amount)`。

### min

- `min(expression)` → 同输入类型。在可比较的非空输入中取边界值，输出与输入类型一致。示例 `MIN(amount)`。

### mode

- `mode() WITHIN GROUP (ORDER BY value anyelement)` → 同输入类型。在排序数据中取出现频率最高的值。

### percentile_cont

- `percentile_cont(percentile float) WITHIN GROUP (ORDER BY expression)` → float。在指定排序上做连续分位数插值。 例如 `PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY amount)`。

### pivot_func

- `pivot_func(anyelement)` → 同输入类型。

### regr_avgx

- `regr_avgx(Y, X)` → double precision。计算回归样本中 X 或 Y 的均值，只保留双方均非空的行。示例 `REGR_AVGX(revenue, units)`。

### regr_avgy

- `regr_avgy(Y, X)` → double precision。计算回归样本中 X 或 Y 的均值，只保留双方均非空的行。示例 `REGR_AVGY(revenue, units)`。

### regr_count

- `regr_count(Y, X)` → bigint。统计同一行中两个回归参数均非空的行数。示例 `REGR_COUNT(revenue, units)`。

### regr_intercept

- `regr_intercept(Y, X)` → double precision。按成对数值求回归截距、斜率或决定系数。示例 `REGR_INTERCEPT(revenue, units)`。

### regr_r2

- `regr_r2(Y, X)` → double precision。按成对数值求回归截距、斜率或决定系数。示例 `REGR_R2(revenue, units)`。

### regr_slope

- `regr_slope(Y, X)` → double precision。按成对数值求回归截距、斜率或决定系数。示例 `REGR_SLOPE(revenue, units)`。

### regr_sxx

- `regr_sxx(Y, X)` → double precision。示例 `REGR_SXX(revenue, units)`。

### regr_sxy

- `regr_sxy(Y, X)` → double precision。示例 `REGR_SXY(revenue, units)`。

### regr_syy

- `regr_syy(Y, X)` → double precision。示例 `REGR_SYY(revenue, units)`。

### stddev

- `stddev(expression)` → double precision / numeric（依输入或兼容配置）。是 STDDEV_SAMP 的别名。 例如 `STDDEV(amount)` 计算非空金额的样本标准差。
