# 分组汇总、方差、近似百分位与小计

> 计算每组一行的金额、去重人数、分位数、合计行、文本串接或生成 JSON 汇总时读。

无 GROUP BY 将全部输入视为一组。默认 ONLY_FULL_GROUP_BY 要求非聚合引用具有明确组内值。使用 `GROUP BY a,b WITH ROLLUP`（7.4+）依次得到各 (a,b) 小组、a 小计和总计。`GROUPING(a[,b,...])` 用 0/1 区分原始 NULL 与小计占位，多列生成位掩码，最后一项为最低位，最多 64 项。

- `COUNT(*)` 计行，`COUNT(x)` 计非空；`COUNT(DISTINCT x[,y,...])` 计全非空的不同组合。`APPROX_COUNT_DISTINCT(x[,y,...])` 返回近似去重基数。空集的 COUNT 为 0。
- `SUM([DISTINCT] n)`、`AVG([DISTINCT] n)` 对非空数值求和或平均，精确输入一般返回 DECIMAL，浮点输入一般返回 DOUBLE。MIN(x)、MAX(x) 返回最小/最大非空输入值。无可聚合值时这些函数返回 NULL。`ANY_VALUE(x)` 允许在不要求组内值确定时选择代表值。
- `APPROX_PERCENTILE(x,p)` 返回近似百分位，p 须为 1..100 的整数常量，x 为数值或日期时间。其他类型返回 NULL。它与 APPROX_COUNT_DISTINCT、GROUP_CONCAT 都不用于窗口调用。
- `VAR_POP(n)`/VARIANCE(n) 为总体方差，VAR_SAMP(n) 为样本方差。STD(n)、STDDEV(n)、STDDEV_POP(n) 为总体标准差，STDDEV_SAMP(n) 为样本标准差，均返回近似数。样本分母为非空数减一，只有一份时返回 NULL。BIT_AND(n)、BIT_OR(n)、BIT_XOR(n) 聚合整数位掩码。
- `GROUP_CONCAT([DISTINCT] x[,y,...] [ORDER BY key,...] [SEPARATOR 'sep'])` 拼接各行文本；显式排序以保证拼接次序，长度受 group_concat_max_len 限制。`JSON_ARRAYAGG(x)` 返回数组，`JSON_OBJECTAGG(k,v)` 返回对象，键应为非空且唯一。普通分组的输入顺序不保证确定。

~~~sql
WITH t AS (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT NULL)
SELECT COUNT(*), COUNT(n), SUM(n), APPROX_PERCENTILE(n,50),
       GROUP_CONCAT(n ORDER BY n DESC SEPARATOR '/') FROM t
~~~

应得到 4、3、6、2、'3/2/1'。正常分组每组每个聚合只输出一项，窗口聚合可保留各明细行。计算字段中支持的聚合表达式通过绑定与预览后，在图表的分组粒度验证其值。

源码中的 FIRSTROW 供优化器内部使用。按业务次序取首条应在 SQL 中指定 ORDER BY，并采用窗口排名选择明细。
