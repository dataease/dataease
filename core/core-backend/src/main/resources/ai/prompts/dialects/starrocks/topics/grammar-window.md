# StarRocks 3.5 窗口函数、排名和 QUALIFY

> 在 StarRocks 3.5 查询窗口帧、并列排名、RANK、ROW_NUMBER 或用 QUALIFY 过滤窗口结果时读。

### ARRAY_AGG()

3.5.21 实例拒绝 ARRAY_AGG 加 OVER，包括空窗口和默认帧。在该版本中，需要每组一个有序数组时用普通分组聚合。

示例 `SELECT customer_id, ARRAY_AGG(amount ORDER BY order_id) AS amounts FROM orders GROUP BY customer_id`

### AVG()

求窗口内非 NULL 金额的算术平均值。3.5.21 的窗口 AVG 不接受 DISTINCT；需要去重平均时先确认分组粒度。

示例 `SELECT AVG(amount) OVER (PARTITION BY customer_id ORDER BY order_id) AS result FROM orders`

### CORR

求两列的皮尔逊相关系数。

示例 `SELECT CORR(amount, quantity) OVER (PARTITION BY customer_id) AS result FROM orders`

### COUNT()

计数非 NULL 金额，COUNT(*) 计算行数。

示例 `SELECT COUNT(amount) OVER (PARTITION BY customer_id ORDER BY order_id) AS result FROM orders`

### COVAR_POP

按成对非空观测求总体协方差。

示例 `SELECT COVAR_POP(amount, quantity) OVER (PARTITION BY customer_id) AS result FROM orders`

### COVAR_SAMP

按成对非空观测求样本协方差。

示例 `SELECT COVAR_SAMP(amount, quantity) OVER (PARTITION BY customer_id) AS result FROM orders`

### CUME_DIST()

按排序计算当前行及其并列行的累计行数占分区总行数的比例。

示例 `SELECT CUME_DIST() OVER (PARTITION BY customer_id ORDER BY amount DESC) AS result FROM orders`

### DENSE_RANK()

并列金额名次相同，后续名次连续。

示例 `SELECT DENSE_RANK() OVER (PARTITION BY customer_id ORDER BY amount DESC) AS result FROM orders`

### FIRST_VALUE()

取窗口帧首行的值。

示例 `SELECT FIRST_VALUE(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS result FROM orders`

### LAG()

取排序后前一行的金额，越过分区边界时使用第三个参数。

示例 `SELECT LAG(amount, 1, 0) OVER (PARTITION BY customer_id ORDER BY order_id) AS result FROM orders`

### LAST_VALUE()

取窗口帧末行的值，要取分区末值需要把帧终点设为 UNBOUNDED FOLLOWING。

示例 `SELECT LAST_VALUE(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS result FROM orders`

### LEAD()

取排序后下一行的金额，越过分区边界时使用第三个参数。

示例 `SELECT LEAD(amount, 1, 0) OVER (PARTITION BY customer_id ORDER BY order_id) AS result FROM orders`

### MAX()

返回窗口内最大非 NULL 金额。

示例 `SELECT MAX(amount) OVER (PARTITION BY customer_id ORDER BY order_id) AS result FROM orders`

### MIN()

返回窗口内最小非 NULL 金额。

示例 `SELECT MIN(amount) OVER (PARTITION BY customer_id ORDER BY order_id) AS result FROM orders`

### NTILE()

尽可能均匀地分为四桶，返回从 1 开始的桶号。

示例 `SELECT NTILE(4) OVER (PARTITION BY customer_id ORDER BY order_id) AS result FROM orders`

### PERCENT_RANK()

分区多于一行时返回 (排名 − 1) / (行数 − 1)，单行分区返回 0。

示例 `SELECT PERCENT_RANK() OVER (PARTITION BY customer_id ORDER BY amount DESC) AS result FROM orders`

### QUALIFY

在窗口计算后筛选。3.5 的 QUALIFY 支持 ROW_NUMBER、RANK 和 DENSE_RANK。

示例 `SELECT order_id FROM orders QUALIFY ROW_NUMBER() OVER (PARTITION BY customer_id ORDER BY order_id DESC) = 1`

### RANK()

并列项排名相同，后续名次会跳号。

示例 `SELECT RANK() OVER (PARTITION BY customer_id ORDER BY amount DESC) AS result FROM orders`

### ROW_NUMBER()

在每个分区内从 1 连续编号，同值排序可加唯一键。

示例 `SELECT ROW_NUMBER() OVER (PARTITION BY customer_id ORDER BY order_id) AS result FROM orders`

### STD / STDDEV / STDDEV_POP

求总体标准差。

示例 `SELECT STDDEV_POP(amount) OVER (PARTITION BY customer_id) AS result FROM orders`

### STDDEV_SAMP

求样本标准差。

示例 `SELECT STDDEV_SAMP(amount) OVER (PARTITION BY customer_id) AS result FROM orders`

### SUM()

计算窗口内非 NULL 金额之和。

示例 `SELECT SUM(amount) OVER (PARTITION BY customer_id ORDER BY order_id) AS result FROM orders`

### VAR_SAMP / VARIANCE_SAMP

求样本方差。

示例 `SELECT VAR_SAMP(amount) OVER (PARTITION BY customer_id) AS result FROM orders`

### VARIANCE / VAR_POP / VARIANCE_POP

求总体方差，三个名称等价。

示例 `SELECT VAR_POP(amount) OVER (PARTITION BY customer_id) AS result FROM orders`
