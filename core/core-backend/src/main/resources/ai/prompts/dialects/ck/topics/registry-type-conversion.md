# 注册表 Type Conversion · TO_UNIXTIME 至 str_to_date

> 在 ClickHouse 26.11 查 注册表 Type Conversion 的参数、写法或返回结果时读。

### TO_UNIXTIME

`TO_UNIXTIME(time_string, format[, timezone])`

等价名称 parseDateTime。起始版本 23.3.0。参数类型 time_string String；format String；timezone String。返回 DateTime。

示例 `SELECT parseDateTime('2025-01-04+23:00:00', '%Y-%m-%d+%H:%i:%s')`

### kqlParameterCast

`kqlParameterCast(value, type, parameter)`

起始版本 26.9.0。

示例 `SELECT kqlParameterCast(5, 'long', 'the parameter') AS x, toTypeName(x)`

### kqlToTimespan

`kqlToTimespan(x)`

起始版本 26.8.0。

示例 `SELECT kqlToTimespan('0.00:01:00')`

### reinterpretAsBFloat16

`reinterpretAsBFloat16(x)`

起始版本 26.8.0。参数类型 x (U)Int* / Float* / Date / DateTime / UUID / String / FixedString。返回 BFloat16。

示例 `SELECT reinterpretAsBFloat16(reverse(unhex('3F80'))) AS x`

### str_to_date

`str_to_date(time_string, format[, timezone])`

等价名称 parseDateTimeOrNull。起始版本 23.3.0。参数类型 time_string String；format String；timezone String。返回 Nullable(DateTime)。

示例 `SELECT parseDateTimeOrNull('2025-01-04+23:00:00', '%Y-%m-%d+%H:%i:%s')`
