# 连接、会话与实例统计（APP_NAME 至 @@MAX_PRECISION）

> 查实例版本、连接上下文、事务状态或累计计数器时读。

```sql
SELECT DB_NAME() AS current_database, @@SPID AS session_id,
       SERVERPROPERTY('ProductVersion') AS version
```

结果反映执行查询的连接。@@ROWCOUNT 和 @@ERROR 属于上一条语句，编排器可能插入其他语句。实例累计量用于诊断，不宜作为业务行数。

## APP_NAME

`APP_NAME ( )`

读取客户端提供的应用名、进程标识或主机名。这些字段不能证明身份。 返回类型 nvarchar(128)。 示例 `APP_NAME()`。

## APPLOCK_MODE

`APPLOCK_MODE( 'database_principal' , 'resource_name' , 'lock_owner' )`

读取现有应用锁模式或检测指定锁模式能否被授予，不申请该锁。 返回类型 nvarchar(32)。

## APPLOCK_TEST

`APPLOCK_TEST ( 'database_principal' , 'resource_name' , 'lock_mode' , 'lock_owner' )`

读取现有应用锁模式或检测指定锁模式能否被授予，不申请该锁。 返回类型 smallint。

## CONNECTIONPROPERTY

`CONNECTIONPROPERTY ( property )`

读取当前连接指定属性，例如本地或客户端地址、认证方案或连接协议。 示例 `CONNECTIONPROPERTY('net_transport')`。

## @@CONNECTIONS

`@@CONNECTIONS`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@CONNECTIONS`。

## CONTEXT_INFO

`CONTEXT_INFO()`

读出会话二进制上下文或指定 Unicode 键已绑定的 sql_variant 值。 示例 `CONTEXT_INFO()`。

## @@CPU_BUSY

`@@CPU_BUSY`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@CPU_BUSY`。

## CURRENT_REQUEST_ID

`CURRENT_REQUEST_ID()`

读取当前请求或事务的标识。 返回类型 smallint。 示例 `CURRENT_REQUEST_ID()`。

## CURRENT_TRANSACTION_ID

`CURRENT_TRANSACTION_ID( )`

读取当前请求或事务的标识。 返回类型 bigint。 示例 `CURRENT_TRANSACTION_ID()`。

## @@CURSOR_ROWS

`@@CURSOR_ROWS`

查看当前连接的游标行数、最后一次读取状态或指定游标状态。 返回类型 int。 示例 `@@CURSOR_ROWS`。

## CURSOR_STATUS

`CURSOR_STATUS ( { 'local' , 'cursor_name' } | { 'global' , 'cursor_name' } | { 'variable' , 'cursor_variable' } )`

查看当前连接的游标行数、最后一次读取状态或指定游标状态。 返回类型 smallint。

## @@DATEFIRST

`@@DATEFIRST`

依次查看本周首日、会话语言编号或名称。这些设置影响星期和日期名称。 返回类型 tinyint。 示例 `@@DATEFIRST`。

## @@DBTS

`@@DBTS`

读取本库最后生成或当前最早活动的 rowversion。它们不是日期时间。 返回类型 varbinary。 示例 `@@DBTS`。

## ERROR_LINE

`ERROR_LINE ( )`

读取上一条语句的错误号，或在 CATCH 内读取捕获错误的行、消息、编号、过程、严重性和状态。 返回类型 int。

## ERROR_MESSAGE

`ERROR_MESSAGE ( )`

读取上一条语句的错误号，或在 CATCH 内读取捕获错误的行、消息、编号、过程、严重性和状态。 返回类型 nvarchar(4000)。

## ERROR_NUMBER

`ERROR_NUMBER ( )`

读取上一条语句的错误号，或在 CATCH 内读取捕获错误的行、消息、编号、过程、严重性和状态。 返回类型 int。

## ERROR_PROCEDURE

`ERROR_PROCEDURE ( )`

读取上一条语句的错误号，或在 CATCH 内读取捕获错误的行、消息、编号、过程、严重性和状态。 返回类型 nvarchar(128)。

## ERROR_SEVERITY

`ERROR_SEVERITY ( )`

读取上一条语句的错误号，或在 CATCH 内读取捕获错误的行、消息、编号、过程、严重性和状态。 返回类型 int。

## ERROR_STATE

`ERROR_STATE ( )`

读取上一条语句的错误号，或在 CATCH 内读取捕获错误的行、消息、编号、过程、严重性和状态。 返回类型 int。

## @@ERROR

`@@ERROR`

读取上一条语句的错误号，或在 CATCH 内读取捕获错误的行、消息、编号、过程、严重性和状态。 示例 `@@ERROR`。

## @@FETCH_STATUS

`@@FETCH_STATUS`

查看当前连接的游标行数、最后一次读取状态或指定游标状态。 示例 `@@FETCH_STATUS`。

## GETANSINULL

`GETANSINULL ( [ 'database' ] )`

读取数据库对新建列默认可空性的设置。 返回类型 int。 示例 `GETANSINULL(DB_NAME())`。

## HOST_ID

`HOST_ID ()`

读取客户端提供的应用名、进程标识或主机名。这些字段不能证明身份。 返回类型 char(10)。 示例 `HOST_ID()`。

## HOST_NAME

`HOST_NAME ()`

读取客户端提供的应用名、进程标识或主机名。这些字段不能证明身份。 返回类型 nvarchar(128)。 示例 `HOST_NAME()`。

## @@IDENTITY

`@@IDENTITY`

依次取当前会话各范围、给定表跨会话或当前会话当前范围最近产生的标识值。 返回类型 numeric(38,0)。 示例 `@@IDENTITY`。

## @@IDLE

`@@IDLE`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@IDLE`。

## @@IO_BUSY

`@@IO_BUSY`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@IO_BUSY`。

## @@LANGID

`@@LANGID`

依次查看本周首日、会话语言编号或名称。这些设置影响星期和日期名称。 返回类型 smallint。 示例 `@@LANGID`。

## @@LANGUAGE

`@@LANGUAGE`

依次查看本周首日、会话语言编号或名称。这些设置影响星期和日期名称。 返回类型 nvarchar。 示例 `@@LANGUAGE`。

## @@LOCK_TIMEOUT

`@@LOCK_TIMEOUT`

读取锁定超时毫秒数、最大连接数、最大数值精度或大字段传输长度设置。 示例 `@@LOCK_TIMEOUT`。

## @@MAX_CONNECTIONS

`@@MAX_CONNECTIONS`

读取锁定超时毫秒数、最大连接数、最大数值精度或大字段传输长度设置。 示例 `@@MAX_CONNECTIONS`。

## @@MAX_PRECISION

`@@MAX_PRECISION`

读取锁定超时毫秒数、最大连接数、最大数值精度或大字段传输长度设置。 返回类型 tinyint。 示例 `@@MAX_PRECISION`。
