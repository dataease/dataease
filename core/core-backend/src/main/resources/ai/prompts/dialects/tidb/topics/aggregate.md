# 分组汇总、方差、近似百分位与小计

> 计算每组一行的金额、去重人数、分位数、合计行、文本串接或生成 JSON 汇总时读。

{{shared:mysql/counts}}

下文窗口示例需开启 tidb_enable_window_function。

{{shared:mysql/aggregates}}

默认 ONLY_FULL_GROUP_BY 要求非聚合引用具有明确组内值。使用 `GROUP BY a,b WITH ROLLUP`（7.4+）依次得到各 (a,b) 小组、a 小计和总计。`GROUPING(a[,b,...])` 用 0/1 区分原始 NULL 与小计占位，多列生成位掩码，最后一项为最低位，最多 64 项。

`APPROX_COUNT_DISTINCT(x[,y,...])` 返回近似去重基数。`APPROX_PERCENTILE(x,p)` 返回近似百分位，p 须为 1..100 的整数常量，x 为数值或日期时间。其他类型返回 NULL。它与 APPROX_COUNT_DISTINCT、GROUP_CONCAT 都不用于窗口调用。

~~~sql
WITH t AS (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT NULL)
SELECT COUNT(*), COUNT(n), SUM(n), APPROX_PERCENTILE(n,50),
       GROUP_CONCAT(n ORDER BY n DESC SEPARATOR '/') FROM t
~~~

应得到 4、3、6、2、'3/2/1'。

源码中的 FIRSTROW 供优化器内部使用。按业务次序取首条应在 SQL 中指定 ORDER BY，并采用窗口排名选择明细。
