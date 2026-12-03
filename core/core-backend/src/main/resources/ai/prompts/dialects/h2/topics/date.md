# 自然年月、月份数字与 Unix 时间

> 按自然年月汇总、比较跨年同月、取月份数字或转换 Unix 时间戳时读。

按自然年月分组使用 `{{month_bucket}}`。日期输入得到月初日期，时间戳仍为时间戳。2024-01-17 和 2025-01-04 会分别落在 2024-01-01 和 2025-01-01。需要年月文本展示时用 `FORMATDATETIME(date_column,'yyyy-MM')`。

只需月份数字时使用 `MONTH(date_column)` 或 `EXTRACT(MONTH FROM date_column)`，两年的一月都得到整数 1。

桌面 MySQL 兼容模式的 `FROM_UNIXTIME(epoch_seconds)` 接收 32 位秒数并返回本地时区的文本。毫秒输入需先除以 1000。要保留毫秒或表示更大时间范围，可用 `DATEADD(MILLISECOND, epoch_millis, TIMESTAMP WITH TIME ZONE '1970-01-01 00:00:00Z')`，返回带时区时间戳。
