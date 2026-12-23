# ClickHouse 的argMax

> 查询 argMax 的用途、参数或结果差异时读。

`argMax(amount, order_id)`

取排序键达到最大值时对应的金额。并列时结果不确定；可使用 argMax(amount, tuple(order_time, order_id)) 引入唯一的次级排序键。
