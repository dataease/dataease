# KingbaseES V8 的DATE_TRUNC

> 查询 DATE_TRUNC 的用途、参数或结果差异时读。

`DATE_TRUNC('month', created_at)`

返回截断至月初的日期时间值。对带时区数据先确定报表的业务时区，避免月界附近的记录落入相邻月份。
