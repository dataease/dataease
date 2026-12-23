# aggregate functions · VAR_SAMP,VARIANCE_SAMP 至 WINDOW_FUNNEL

> 在 Apache Doris 3.x 查询 aggregate functions 的参数、写法或返回值时读。

### VAR_SAMP,VARIANCE_SAMP

`VAR_SAMP(<expr>)`

VAR_SAMP 函数计算指定表达式的样本方差。与 VARIANCE（总体方差）不同，VAR_SAMP 使用 n-1 作为除数，这在统计学上被认为是对总体方差的无偏估计。

### VARIANCE,VAR_POP,VARIANCE_POP

`VARIANCE(<expr>)`

VARIANCE 函数计算指定表达式的统计方差。它衡量了数据值与其算术平均值之间的差异程度。

### WINDOW_FUNNEL

`WINDOW_FUNNEL(<window>, <mode>, <timestamp>, <event_1>[, event_2, ... , event_n])`

WINDOW_FUNNEL 函数用于分析用户行为序列，它在指定的时间窗口内搜索事件链，并计算事件链中完成的最大步骤数。这个函数特别适用于转化漏斗分析，比如分析用户从访问网站到最终购买的转化过程。
