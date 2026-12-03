# KingbaseES V8 线性回归与 MySQL 兼容截取

> 求线性预测、回归斜率、截距、配对数或按位置截取字符串时读。

{{shared:pg/regression}}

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

{{shared:pg/substring}}

MID 是 V8 手册另列的 MySQL 模式写法。只有 PostgreSQL 写法及其等价式不能满足当前需求时，才核对实际模式和版本后选用。
