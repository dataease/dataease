# GROUP BY (Aggregate) Functions · AVG() 至 SUM()

> 在 MongoDB Connector for BI 2.x 查 GROUP BY (Aggregate) Functions 的参数、写法或返回结果时读。

### AVG()

`AVG([DISTINCT] expr) [over_clause]`

按组求非空数值平均值。

示例 `AVG(amount)`

### COUNT()

`COUNT(DISTINCT expr,[expr...])`

COUNT(*) 计算行数；COUNT(expr) 跳过 NULL。

示例 `COUNT(amount)`

### COUNT(DISTINCT)

`COUNT(DISTINCT expr,[expr...])`

示例 `COUNT(DISTINCT customer_id)`

### GROUP_CONCAT()

`GROUP_CONCAT(amount)`

拼接组内非空值，返回字符串。

### MAX()

`MAX([DISTINCT] expr) [over_clause]`

返回每组非空值中的最小值或最大值。

示例 `MAX(amount)`

### MIN()

`MIN([DISTINCT] expr) [over_clause]`

返回每组非空值中的最小值或最大值。

示例 `MIN(amount)`

### STD()

`STD(amount)`

返回各组非空数值的总体标准差。

### STDDEV()

`STDDEV(expr) [over_clause]`

返回各组非空数值的总体标准差。

示例 `STDDEV(amount)`

### STDDEV_POP()

`STDDEV_POP(expr) [over_clause]`

返回各组非空数值的总体标准差。

示例 `STDDEV_POP(amount)`

### STDDEV_SAMP()

`STDDEV_SAMP(expr) [over_clause]`

返回各组非空数值的样本标准差。

示例 `STDDEV_SAMP(amount)`

### SUM()

`SUM([DISTINCT] expr) [over_clause]`

按组求非空数值总和。

示例 `SUM(amount)`
