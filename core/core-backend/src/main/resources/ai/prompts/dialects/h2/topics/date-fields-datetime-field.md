# 日期时间字段与单位 · Datetime field 至 Minute field

> 需要日期时间字段与单位的签名、输入条件或返回值时读。Datetime field、Year field、Month field、Day of month field、Hour field、Minute field。

## Datetime field

`yearField | monthField | dayOfMonthField | hourField | minuteField | secondField | timezoneHourField | timezoneMinuteField | { timezoneSecondField | millenniumField | centuryField | decadeField | quarterField | millisecondField | microsecondField | nanosecondField | dayOfYearField | isoDayOfWeekField | isoWeekField | isoWeekYearField | dayOfWeekField | weekField | weekYearField | epochField }`

提取日期时间字段。

示例 `EXTRACT(YEAR FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`2024`。

## Year field

`YEAR | { YYYY | YY | SQL_TSI_YEAR }`

提取日历年。

示例 `EXTRACT(YEAR FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`2024`。

## Month field

`MONTH | { MM | M | SQL_TSI_MONTH }`

提取月份。

示例 `EXTRACT(MONTH FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`2`。

## Day of month field

`DAY | { DD | D | SQL_TSI_DAY }`

提取月内日。

示例 `EXTRACT(DAY FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`29`。

## Hour field

`HOUR | { HH | SQL_TSI_HOUR }`

提取小时。

示例 `EXTRACT(HOUR FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`12`。

## Minute field

`MINUTE | { MI | N | SQL_TSI_MINUTE }`

提取分钟。

示例 `EXTRACT(MINUTE FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `INTEGER`，`34`。
