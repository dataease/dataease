# Amazon Redshift 的CONVERT_TIMEZONE

> 查询 CONVERT_TIMEZONE 的用途、参数或结果差异时读。

`CONVERT_TIMEZONE('UTC', 'Asia/Shanghai', created_at)`

返回目标时区的本地时间戳。按业务月份汇总时先转换，再 DATE_TRUNC；采用 IANA 名称时按时区规则处理夏令时。
