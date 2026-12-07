# 时间间隔、日期加减与当前时刻

> 日期运算涉及两日差、月末偏移、时间段、UTC 当前时间或构造日期时间时读。

{{shared:mysql/datetime-arithmetic}}

除 MICROSECOND 外，单项 TIMESTAMPADD/TIMESTAMPDIFF 单位还有 SQL_TSI_SECOND、SQL_TSI_MINUTE、SQL_TSI_HOUR、SQL_TSI_DAY、SQL_TSI_WEEK、SQL_TSI_MONTH、SQL_TSI_QUARTER、SQL_TSI_YEAR 等 ODBC 名称。
