# 分组聚合、计数与有序拼接

> 需要汇总金额、区分空组与空值、按顺序拼接清单或对一组数据取中位数时读。

以下表达式用于 SELECT 的分组结果。COUNT(*) 包含输入的每行；多数统计聚合先排除 NULL。无 GROUP BY 的空输入仍有一行，COUNT 为 0，SUM 等为 NULL。

### COUNT

`COUNT(*) 或 COUNT([DISTINCT] x)`。行数或非空值数；缺省返回 INTEGER，开启 large_aggregation 时按配置扩展。例如 `COUNT(DISTINCT order_id)`。

### COUNT_BIG

`COUNT_BIG(*) 或 COUNT_BIG([DISTINCT] x)`。大计数，返回 DECIMAL(31,0)。例如 `COUNT_BIG(*)`。

### SUM

`SUM([DISTINCT] x)`。合计非空值，结果精度取决于输入数值类型和数据库配置。例如 `SUM(amount)`。

### AVG

`AVG([DISTINCT] x)`。非空值的平均数；先转 DECIMAL 可控制整数输入精度。例如 `AVG(DECIMAL(amount,15,2))`。

### MIN

`MIN(x)`。非空最小值，返回参数类型。例如 `MIN(order_date)`。

### MAX

`MAX(x)`。非空最大值，返回参数类型。例如 `MAX(order_date)`。

### GROUPING

`GROUPING(key)`。区分汇总生成的 NULL（1）与源数据的 NULL（0）。例如 `GROUPING(region)`。

### LISTAGG

`LISTAGG([DISTINCT] text [, separator]) WITHIN GROUP (ORDER BY sort_key)`。拼接组中非空字符串。顺序由 WITHIN GROUP 决定；DISTINCT 时排序键须与聚合表达式匹配。例如 `LISTAGG(label, ',') WITHIN GROUP (ORDER BY order_id)`。

### ARRAY_AGG

`ARRAY_AGG(value ORDER BY sort_key) 或 ARRAY_AGG(index, value)`。分别构造普通或关联数组。11.5 手册限定在 SQL 过程、编译 SQL 函数或编译复合语句的指定游标、赋值或 SELECT INTO 场景；数据集独立 SELECT 不使用它。例如 `ARRAY_AGG(amount ORDER BY order_id)`。

### MEDIAN

`MEDIAN(x)`。按非空值求连续中位数；偶数个值时在两者之间插值。例如 `MEDIAN(amount)`。

### PERCENTILE_CONT

`PERCENTILE_CONT(p) WITHIN GROUP (ORDER BY x)`。0 至 1 的连续分位点，必要时插值。例如 `PERCENTILE_CONT(0.25) WITHIN GROUP (ORDER BY amount)`。

### PERCENTILE_DISC

`PERCENTILE_DISC(p) WITHIN GROUP (ORDER BY x)`。离散分位点，返回实际存在的一个排序值。例如 `PERCENTILE_DISC(0.25) WITHIN GROUP (ORDER BY amount)`。

### CUME_DIST

`CUME_DIST(hypothetical) WITHIN GROUP (ORDER BY x)`。求假设插入该值后的累计分布，结果为 DECFLOAT(34)。例如 `CUME_DIST(15) WITHIN GROUP (ORDER BY amount)`。

### PERCENT_RANK

`PERCENT_RANK(hypothetical) WITHIN GROUP (ORDER BY x)`。求假设插入该值后的相对名次，返回 DECFLOAT(34)。例如 `PERCENT_RANK(15) WITHIN GROUP (ORDER BY amount)`。
