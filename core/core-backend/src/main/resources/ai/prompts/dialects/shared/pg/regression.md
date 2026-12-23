PostgreSQL 线性回归聚合的参数依次为观测值 y 和自变量 x。只使用两个数值均非 NULL 的行。
对 (x,y) 为 (1,3)、(2,5)、(3,NULL)、(NULL,11) 的样本，REGR_COUNT(y,x) 为 2，斜率为 2，截距为 1。
用 `REGR_INTERCEPT(y,x) + 4 * REGR_SLOPE(y,x)` 估计 x=4 时的 y，得到 9。没有有效对时配对数为 0，所有有效 x 相同时斜率为 NULL。
REGR 系列用于数据集原生 SQL，计算字段助手的公式不支持这些函数。
