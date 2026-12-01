# 注册表 Other · DATABASE 至 pgGetUserById

> 在 ClickHouse 26.11 查 注册表 Other 的参数、写法或返回结果时读。

### DATABASE

`DATABASE()`

等价名称 currentDatabase。起始版本 1.1.0。返回 String。

示例 `SELECT currentDatabase()`

### FORMAT_BYTES

`FORMAT_BYTES(value[, precision])`

等价名称 formatReadableSize。起始版本 1.1.0。参数类型 value Int8 / Int16 / Int32 / Int64 / UInt8 / UInt16 / UInt32 / UInt64 / Float32 / Float64 / Decimal；precision const UInt8。返回 String。

示例 `SELECT FORMAT_BYTES(1024)`

### SCHEMA

`SCHEMA()`

等价名称 currentDatabase。起始版本 1.1.0。返回 String。

示例 `SELECT currentDatabase()`

### authUser

`authUser()`

等价名称 authenticatedUser。起始版本 25.11.0。返回 String。

### currentHandler

`currentHandler()`

起始版本 26.8.0。返回 String。

示例 `SELECT currentHandler()`

### currentRequestURL

`currentRequestURL()`

起始版本 26.8.0。返回 String。

示例 `SELECT currentRequestURL()`

### current_database

`current_database()`

等价名称 currentDatabase。起始版本 1.1.0。返回 String。

示例 `SELECT currentDatabase()`

### current_query_id

`current_query_id()`

等价名称 currentQueryID。起始版本 25.2.0。

示例 `SELECT currentQueryID()`

### current_schema

`current_schema()`

等价名称 currentDatabase。起始版本 1.1.0。返回 String。

示例 `SELECT currentDatabase()`

### current_schemas

`current_schemas(bool)`

等价名称 currentSchemas。起始版本 23.7.0。参数类型 bool Bool。返回 Array(String)。

示例 `SELECT currentSchemas(true)`

### current_setting

`current_setting(name [, missing_ok])`

起始版本 26.8.0。参数类型 name String；missing_ok UInt8。返回 Nullable(String)。

示例 `SELECT current_setting('server_version_num')`

### current_user

`current_user()`

等价名称 currentUser。起始版本 20.1.0。返回 String。

示例 `SELECT currentUser()`

### digits

`digits(n, offset[, length])`

起始版本 26.7.0。参数类型 n (U)Int8 / (U)Int16 / (U)Int32 / (U)Int64；offset (U)Int8 / (U)Int16 / (U)Int32 / (U)Int64；length (U)Int8 / (U)Int16 / (U)Int32 / (U)Int64。返回 UInt64。

示例 `SELECT digits(1234567890, 7)`

### filesystemAvailable

`filesystemAvailable([disk_name])`

起始版本 20.1.0。参数类型 disk_name String / FixedString。返回 UInt64。

示例 `SELECT formatReadableSize(filesystemAvailable()) AS "Available space"`

### filesystemCapacity

`filesystemCapacity([disk_name])`

起始版本 20.1.0。参数类型 disk_name String / FixedString。返回 UInt64。

示例 `SELECT formatReadableSize(filesystemCapacity()) AS "Capacity"`

### filesystemUnreserved

`filesystemUnreserved([disk_name])`

起始版本 22.12.0。参数类型 disk_name String / FixedString。返回 UInt64。

示例 `SELECT formatReadableSize(filesystemUnreserved()) AS "Free space"`

### formatQueryFromJSON

`formatQueryFromJSON(json[, original_query])`

起始版本 26.8.0。参数类型 json String；original_query String。返回 String。

示例 `SELECT formatQueryFromJSON(parseQueryToJSON('SELECT a, b FROM t WHERE x > 1'))`

### format_type

`format_type(type_oid, typemod)`

起始版本 26.8.0。参数类型 type_oid (U)Int*；typemod (U)Int* / NULL。返回 String。

示例 `SELECT format_type(23, -1)`

### icebergDay

`icebergDay(value)`

起始版本 26.9.0。参数类型 value Date / Date32 / DateTime / DateTime64。返回 Int32。

示例 `SELECT icebergDay(toDate32('1969-12-31'))`

### icebergHour

`icebergHour(value)`

起始版本 26.9.0。参数类型 value DateTime / DateTime64。返回 Int32。

示例 `SELECT icebergHour(toDateTime64('1970-01-01 01:30:00', 6, 'UTC'))`

### icebergMonth

`icebergMonth(value)`

起始版本 26.9.0。参数类型 value Date / Date32 / DateTime / DateTime64。返回 Int32。

示例 `SELECT icebergMonth(toDate32('1969-01-01'))`

### icebergYear

`icebergYear(value)`

起始版本 26.9.0。参数类型 value Date / Date32 / DateTime / DateTime64。返回 Int32。

示例 `SELECT icebergYear(toDate32('1969-05-05'))`

### initial_query_id

`initial_query_id()`

等价名称 initialQueryID。起始版本 1.1.0。返回 String。

### initial_query_start_time

`initial_query_start_time()`

等价名称 initialQueryStartTime。起始版本 25.4.0。返回 DateTime。

### minSampleSizeContinous

`minSampleSizeContinous(baseline, sigma, mde, power, alpha)`

等价名称 minSampleSizeContinuous。起始版本 23.10.0。参数类型 baseline (U)Int* / Float*；sigma (U)Int* / Float*；mde (U)Int* / Float*；power (U)Int* / Float*；alpha (U)Int* / Float*。返回 Tuple(Float64, Float64, Float64)。

示例 `SELECT minSampleSizeContinuous(112.25, 21.1, 0.03, 0.80, 0.05) AS sample_size`

### normalizedQueryHashUnordered

`normalizedQueryHashUnordered(x)`

起始版本 26.10.0。参数类型 x String。返回 UInt64。

示例 `SELECT normalizedQueryHashUnordered('SELECT a, b FROM t WHERE x = 1') = normalizedQueryHashUnordered('SELECT b, a FROM t WHERE x = 2') AS res`

### parseISO8601Duration

`parseISO8601Duration(duration)`

起始版本 26.9.0。参数类型 duration String。返回 Float64。

示例 `SELECT parseISO8601Duration('PT1H30M')`

### parseQueryToJSON

`parseQueryToJSON(sql)`

起始版本 26.8.0。参数类型 sql String。返回 String。

示例 `SELECT formatQueryFromJSON(parseQueryToJSON('SELECT 1'))`

### pgGetUserById

`pgGetUserById(oid)`

起始版本 26.8.0。参数类型 oid UInt32。返回 String。

示例 `SELECT pg_get_userbyid(10)`
