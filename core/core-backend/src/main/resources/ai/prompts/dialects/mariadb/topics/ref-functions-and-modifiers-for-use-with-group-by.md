# Functions and Modifiers for Use with GROUP BY · AVG 至 VAR_SAMP

> 在 MariaDB 13.0.2 需要每组一行、去重人数、合计、方差或 GROUP_CONCAT 时读。

按金额分组时，10、10、25 产生两行。金额 10 的 COUNT(*) 为 2、SUM 为 20，
金额 25 的 COUNT(*) 为 1、SUM 为 25。需要为每笔明细保留行时查窗口函数专题。
原生 GROUP BY 写在 SQL 编辑器；计算字段里的聚合公式按图表粒度验证。

### AVG

`AVG([DISTINCT] expr)`

对组内非空数值求平均。

示例 `SELECT AVG(sales_value) FROM sales`

### BIT_AND

`BIT_AND(expr) [over_clause]`

示例 `SELECT BIT_AND(x), BIT_OR(x), BIT_XOR(x) FROM vals`

### BIT_OR

`BIT_OR(expr) [over_clause]`

示例 `SELECT BIT_AND(x), BIT_OR(x), BIT_XOR(x) FROM vals`

### BIT_XOR

`BIT_XOR(expr) [over_clause]`

示例 `SELECT BIT_AND(x), BIT_OR(x), BIT_XOR(x) FROM vals`

### COUNT

`COUNT(expr)`

COUNT(*) 统计所有行，COUNT(expr) 只统计非空值。

### COUNT DISTINCT

`COUNT(DISTINCT expr,[expr...])`

精确统计不同的非空值。传多个表达式时，省略含 NULL 的组合。

示例 `SELECT COUNT(DISTINCT customer_id) FROM orders`

### GROUP_CONCAT

`GROUP_CONCAT([DISTINCT] expr [ORDER BY key] [SEPARATOR sep] [LIMIT n])`

组内按 key 排序后最多拼接 n 项，NULL 值不参与拼接。

### MAX

`MAX([DISTINCT] expr)`

示例 `SELECT name, MAX(score) FROM student GROUP BY name`

### MIN

`MIN([DISTINCT] expr)`

示例 `SELECT name, MIN(score) FROM student GROUP BY name`

### STD

`STD(expr)`

示例 `SELECT category, STDDEV_POP(x), STDDEV_SAMP(x), VAR_POP(x) FROM stats GROUP BY category`

### STDDEV

`STDDEV(expr)`

示例 `SELECT category, STDDEV_POP(x), STDDEV_SAMP(x), VAR_POP(x) FROM stats GROUP BY category`

### STDDEV_POP

`STDDEV_POP(expr)`

示例 `SELECT category, STDDEV_POP(x), STDDEV_SAMP(x), VAR_POP(x) FROM stats GROUP BY category`

### STDDEV_SAMP

`STDDEV_SAMP(expr)`

### SUM

`SUM([DISTINCT] expr)`

求非空值的总和，整个分组没有非空输入时返回 NULL。

示例 `SELECT SUM(sales_value) FROM sales`

### Stored Aggregate Functions

自定义聚合函数依赖数据库实际安装的定义。生成业务查询时，先核实已有函数的名称、参数与结果类型。

### VARIANCE

`VARIANCE(expr)`

求总体方差。

示例 `SELECT VARIANCE(i) FROM v`

### VAR_POP

`VAR_POP(expr)`

求总体方差。

示例 `SELECT VAR_POP(i) FROM v`

### VAR_SAMP

`VAR_SAMP(expr)`

示例 `SELECT category, STDDEV_POP(x), STDDEV_SAMP(x), VAR_POP(x) FROM stats GROUP BY category`
