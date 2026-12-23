# 统计聚合、协方差与线性回归

> 需要样本方差、总体标准差、相关系数、回归直线或成对非空数时读。

相关、协方差和回归只使用两个参数都非空的行。回归参数顺序为因变量 y、自变量 x。

### CORRELATION / CORR

`CORRELATION(y, x)`。皮尔逊相关系数。例如 `CORRELATION(sales, cost)`。

### COVARIANCE / COVAR / COVAR_POP

`COVARIANCE(y, x)`。总体协方差，分母为成对样本数。例如 `COVARIANCE(sales, cost)`。

### COVARIANCE_SAMP / COVAR_SAMP

`COVARIANCE_SAMP(y, x)`。样本协方差，至少需要两对。例如 `COVARIANCE_SAMP(sales, cost)`。

### VARIANCE / VAR / VAR_POP

`VARIANCE(x)`。总体方差；单变量聚合忽略 NULL。例如 `VARIANCE(sales)`。

### VARIANCE_SAMP / VAR_SAMP

`VARIANCE_SAMP(x)`。样本方差，使用 n−1 作分母；单变量聚合忽略 NULL。例如 `VARIANCE_SAMP(sales)`。

### STDDEV / STDDEV_POP

`STDDEV(x)`。总体标准差；单变量聚合忽略 NULL。例如 `STDDEV(sales)`。

### STDDEV_SAMP

`STDDEV_SAMP(x)`。样本标准差；单变量聚合忽略 NULL。例如 `STDDEV_SAMP(sales)`。

### REGR_AVGX

`REGR_AVGX(y, x)`。完整样本对中 x 的平均值。例如 `REGR_AVGX(sales, cost)`。

### REGR_AVGY

`REGR_AVGY(y, x)`。完整样本对中 y 的平均值。例如 `REGR_AVGY(sales, cost)`。

### REGR_COUNT

`REGR_COUNT(y, x)`。完整样本对的数量。例如 `REGR_COUNT(sales, cost)`。

### REGR_SLOPE

`REGR_SLOPE(y, x)`。回归斜率。例如 `REGR_SLOPE(sales, cost)`。

### REGR_INTERCEPT / REGR_ICPT

`REGR_INTERCEPT(y, x)`。回归截距。例如 `REGR_INTERCEPT(sales, cost)`。

### REGR_R2

`REGR_R2(y, x)`。决定系数。例如 `REGR_R2(sales, cost)`。

### REGR_SXX

`REGR_SXX(y, x)`。x 的离均差平方和。例如 `REGR_SXX(sales, cost)`。

### REGR_SYY

`REGR_SYY(y, x)`。y 的离均差平方和。例如 `REGR_SYY(sales, cost)`。

### REGR_SXY

`REGR_SXY(y, x)`。x、y 离均差乘积之和。例如 `REGR_SXY(sales, cost)`。

### 统计结果的类型与空样本

CORRELATION、COVARIANCE 与 COVARIANCE_SAMP 对 DECFLOAT 输入产生 DECFLOAT(34)，否则返回 DOUBLE。排除含 NULL 的样本对后，若标准差为零，相关系数为 NULL。三个点 (x,y)=(1,2),(2,4),(3,6) 的 REGR_SLOPE(y,x) 为 2，REGR_INTERCEPT(y,x) 为 0，REGR_COUNT(y,x) 为 3。
