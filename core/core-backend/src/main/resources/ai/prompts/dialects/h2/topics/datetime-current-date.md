# 日期时间与格式化 · CURRENT_DATE 至 DATEADD

> 读取当前日期时间或给日期增加时长时读。CURRENT_DATE、CURRENT_TIME、CURRENT_TIMESTAMP、LOCALTIME、LOCALTIMESTAMP、DATEADD。

## CURRENT_DATE

`CURRENT_DATE`

当前会话日期，日界线取决于时区。 兼容写法有 CURDATE()。

示例 `CURRENT_DATE`。本例返回 `DATE`，当前日期。

## CURRENT_TIME

`CURRENT_TIME [ (int) ]`

当前带时区时间，可选择小数秒精度。 可用小数秒精度的函数接受 0 至 9。

示例 `CURRENT_TIME(0)`。本例返回 `TIME WITH TIME ZONE`，当前带偏移时间。

## CURRENT_TIMESTAMP

`CURRENT_TIMESTAMP [ (int) ]`

当前带时区时间戳。 可用小数秒精度的函数接受 0 至 9。

示例 `CURRENT_TIMESTAMP(0)`。本例返回 `TIMESTAMP WITH TIME ZONE`，当前带偏移日期时间。

## LOCALTIME

`LOCALTIME [ (int) ]`

当前本地时间，结果没有偏移量。 兼容写法有 CURTIME([precision])。 可用小数秒精度的函数接受 0 至 9。

示例 `LOCALTIME(0)`。本例返回 `TIME`，当前本地时间。

## LOCALTIMESTAMP

`LOCALTIMESTAMP [ (int) ]`

当前本地时间戳，按会话时区计算。 兼容写法有 NOW([precision])。 可用小数秒精度的函数接受 0 至 9。

示例 `LOCALTIMESTAMP(0)`。本例返回 `TIMESTAMP`，当前本地日期时间。

## DATEADD

`{ DATEADD| TIMESTAMPADD } (datetimeField, addIntLong, dateAndTime)`

增加指定单位的数量。月份偏移会调整到目标月份有效的日。

示例 `DATEADD(MONTH,1,DATE '2024-01-31')`。本例返回 `DATE`，`2024-02-29`。
