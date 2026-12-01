# uuid-functions · UUIDNumToString 至 toUUIDOrNull

> 在 ClickHouse 查 uuid-functions 的参数、写法或返回结果时读。

### UUIDNumToString

`UUIDNumToString(binary[, variant])`

以字符串形式返回 UUID。String

示例 `SELECT UUIDNumToString(toFixedString('abcdefghijklmnop', 16))`

### UUIDStringToNum

`UUIDStringToNum(string[, variant = 1])`

返回 string 的二进制形式。FixedString(16)

### UUIDToNum

`UUIDToNum(uuid[, variant = 1])`

适用于 24.5.0 起。返回 UUID 的二进制形式。FixedString(16)

### UUIDv7ToDateTime

`UUIDv7ToDateTime(uuid[, timezone])`

返回一个具有毫秒级精度的时间戳。如果该 UUID 不是有效的版本 7 UUID，则返回 1970-01-01 00:00:00.000。DateTime64(3)

示例 `SELECT UUIDv7ToDateTime(toUUID('018f05c9-4ab8-7b86-b64e-c9f03fbd45d1'))`

### dateTime64ToSnowflake

`dateTime64ToSnowflake(value)`

适用于 21.10.0 起。返回将输入值转换为该时间点对应的第一个 Snowflake ID 的结果。Int64

### dateTime64ToSnowflakeID

`dateTime64ToSnowflakeID(value[, epoch])`

适用于 24.6.0 起。将输入值转换为 UInt64

示例 `SELECT dateTime64ToSnowflakeID(toDateTime64('2021-08-15 18:57:56', 3, 'Asia/Shanghai'))`

### dateTimeToSnowflake

`dateTimeToSnowflake(value)`

返回该时间点对应的第一个 Snowflake ID。Int64

### dateTimeToSnowflakeID

`dateTimeToSnowflakeID(value[, epoch])`

输入值转换后的结果为 UInt64

示例 `SELECT dateTimeToSnowflakeID(toDateTime('2021-08-15 18:57:56', 'Asia/Shanghai'))`

### dateTimeToUUIDv7

`dateTimeToUUIDv7(value)`

适用于 25.8.0 起。返回一个 UUIDv7 值。UUID

示例 `SELECT dateTimeToUUIDv7(toDateTime('2021-08-15 18:57:56', 'Asia/Shanghai'))`

### generateSnowflakeID

`generateSnowflakeID([expr, [machine_id]])`

适用于 24.6.0 起。返回 Snowflake ID。UInt64

示例 `SELECT * FROM tab`

### generateUUIDv4

`generateUUIDv4([expr])`

返回一个 UUIDv4。UUID

示例 `SELECT generateUUIDv4(number) FROM numbers(3)`

### generateUUIDv7

`generateUUIDv7([expr])`

适用于 24.5.0 起。返回一个 UUIDv7。UUID

示例 `SELECT generateUUIDv7(number) FROM numbers(3)`

### snowflakeIDToDateTime

`snowflakeIDToDateTime(value[, epoch[, time_zone]])`

返回 value 的时间戳部分。DateTime

示例 `SELECT snowflakeIDToDateTime(7204436857747984384) AS res`

### snowflakeIDToDateTime64

`snowflakeIDToDateTime64(value[, epoch[, time_zone]])`

适用于 24.6.0 起。返回 value 的时间戳部分，类型为 DateTime64，scale = 3，即毫秒精度。DateTime64

示例 `SELECT snowflakeIDToDateTime64(7204436857747984384) AS res`

### snowflakeToDateTime

`snowflakeToDateTime(value[, time_zone])`

适用于 21.10.0 起。返回 value 中的时间戳部分。DateTime

示例 `SELECT snowflakeToDateTime(CAST('1426860702823350272', 'Int64'), 'UTC')`

### snowflakeToDateTime64

`snowflakeToDateTime64(value[, time_zone])`

适用于 21.10.0 起。返回 value 的时间戳部分。DateTime64(3)

示例 `SELECT snowflakeToDateTime64(CAST('1426860802823350272', 'Int64'), 'UTC')`

### toUUIDOrDefault

`toUUIDOrDefault(string, default)`

适用于 21.1.0 起。如果转换成功，则返回转换后的 UUID；如果转换失败，则返回默认的 UUID。UUID

示例 `SELECT toUUIDOrDefault('61f0c404-5cb3-11e7-907b-a6006ad3dba0', toUUID('59f0c404-5cb3-11e7-907b-a6006ad3dba0'))`

### toUUIDOrNull

`toUUIDOrNull(x)`

适用于 20.12.0 起。成功时返回 UUID 值，否则返回 NULL。UUID 或 NULL
