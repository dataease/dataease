# KingbaseES V8 线性回归与 MySQL 兼容截取

> 求线性预测、回归斜率、截距、配对数或按位置截取字符串时读。

原生 SQL 优先按 PostgreSQL 写法，REGR_COUNT(y,x) 只计两个数值都非 NULL 的对。
用 (x,y) 为 (1,3)、(2,5)、(3,NULL)、(NULL,11) 的样本拟合，得到 2 对、斜率 2、截距 1。
若 x=4，估计值为 `REGR_INTERCEPT(y,x) + 4 * REGR_SLOPE(y,x)`，结果为 9。
所有有效 x 相同时斜率为 NULL。计算字段助手不支持 REGR 系列函数。

### REGR_SLOPE

`REGR_SLOPE(y, x)`

对成对的非空数值求回归斜率。用于每组分析时按业务维度 GROUP BY。

### REGR_INTERCEPT

`REGR_INTERCEPT(y, x)`

对成对的非空数值求截距。用于每组分析时按业务维度 GROUP BY。

### REGR_COUNT

`REGR_COUNT(y, x)`

对成对的非空数值求两个输入均非空的行数。用于每组分析时按业务维度 GROUP BY。

### REGR_R2

`REGR_R2(y, x)`

对成对的非空数值求决定系数。用于每组分析时按业务维度 GROUP BY。

### REGR_AVGX

`REGR_AVGX(y, x)`

对成对的非空数值求自变量平均值。用于每组分析时按业务维度 GROUP BY。

### REGR_AVGY

`REGR_AVGY(y, x)`

对成对的非空数值求因变量平均值。用于每组分析时按业务维度 GROUP BY。

### REGR_SXX

`REGR_SXX(y, x)`

对成对的非空数值求自变量离差平方和。用于每组分析时按业务维度 GROUP BY。

### REGR_SYY

`REGR_SYY(y, x)`

对成对的非空数值求因变量离差平方和。用于每组分析时按业务维度 GROUP BY。

### REGR_SXY

`REGR_SXY(y, x)`

对成对的非空数值求交叉离差乘积和。用于每组分析时按业务维度 GROUP BY。

### MID

`MID(str, pos [, count])`

按字符位置截取优先使用 `SUBSTRING('orders', 2, 3)`，返回 `rde`。
MID 是 V8 手册另列的 MySQL 模式写法，只有 PostgreSQL 写法及其等价式不能满足当前需求时，才核对实际模式后选用。
