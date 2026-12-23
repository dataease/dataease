# 连接、会话与实例统计（@@NESTLEVEL 至 XACT_STATE）

> 查实例版本、连接上下文、事务状态或累计计数器时读。

```sql
SELECT DB_NAME() AS current_database, @@SPID AS session_id,
       SERVERPROPERTY('ProductVersion') AS version
```

结果反映执行查询的连接。@@ROWCOUNT 和 @@ERROR 属于上一条语句，编排器可能插入其他语句。实例累计量用于诊断，不宜作为业务行数。

## @@NESTLEVEL

`@@NESTLEVEL`

读取执行嵌套层次、当前模块 ID 或远程过程调用源服务器。 返回类型 int。 示例 `@@NESTLEVEL`。

## NEWID

`NEWID ( )`

生成 uniqueidentifier 值。 返回类型 uniqueidentifier。 示例 `NEWID()`。

## @@OPTIONS

`@@OPTIONS`

返回会话选项位图、事务嵌套计数或事务可提交状态。XACT_STATE 的 1、0、-1 对应可提交、无事务、只能回滚。 示例 `@@OPTIONS`。

## ORIGINAL_DB_NAME

`ORIGINAL_DB_NAME ()`

返回客户端建立连接时指定的数据库名称。

## @@PACK_RECEIVED

`@@PACK_RECEIVED`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@PACK_RECEIVED`。

## @@PACK_SENT

`@@PACK_SENT`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@PACK_SENT`。

## @@PACKET_ERRORS

`@@PACKET_ERRORS`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@PACKET_ERRORS`。

## @@PROCID

`@@PROCID`

读取执行嵌套层次、当前模块 ID 或远程过程调用源服务器。 返回类型 int。 示例 `@@PROCID`。

## @@REMSERVER

`@@REMSERVER`

读取执行嵌套层次、当前模块 ID 或远程过程调用源服务器。 返回类型 nvarchar(128)。 示例 `@@REMSERVER`。

## PUBLISHINGSERVERNAME

`PUBLISHINGSERVERNAME()`

读取复制发布服务器名称，依赖复制上下文。 返回类型 nvarchar。

## ROWCOUNT_BIG

`ROWCOUNT_BIG ( )`

返回上条语句影响的行数，ROWCOUNT_BIG 返回 bigint。 返回类型 bigint。

## @@ROWCOUNT

`@@ROWCOUNT`

返回上条语句影响的行数，ROWCOUNT_BIG 返回 bigint。 返回类型 int。 示例 `@@ROWCOUNT`。

## SCOPE_IDENTITY

`SCOPE_IDENTITY()`

依次取当前会话各范围、给定表跨会话或当前会话当前范围最近产生的标识值。 返回类型 numeric(38,0)。

## @@SERVERNAME

`@@SERVERNAME`

返回当前服务器名、服务名、会话编号或数据库引擎版本文本。 返回类型 nvarchar。 示例 `@@SERVERNAME`。

## SERVERPROPERTY

`SERVERPROPERTY ( 'propertyname' )`

读取实例属性或当前会话选项。未知的属性可能返回 NULL。 返回类型 sql_variant。 示例 `SERVERPROPERTY('ProductVersion')`。

## @@SERVICENAME

`@@SERVICENAME`

返回当前服务器名、服务名、会话编号或数据库引擎版本文本。 返回类型 nvarchar。 示例 `@@SERVICENAME`。

## SESSION_CONTEXT

`SESSION_CONTEXT(N'key')`

读出会话二进制上下文或指定 Unicode 键已绑定的 sql_variant 值。 返回类型 sql_variant。 示例 `SESSION_CONTEXT(N'timezone')`。

## SESSIONPROPERTY

`SESSIONPROPERTY (option)`

读取实例属性或当前会话选项。未知的属性可能返回 NULL。 返回类型 sql_variant。 示例 `SESSIONPROPERTY('QUOTED_IDENTIFIER')`。

## @@SPID

`@@SPID`

返回当前服务器名、服务名、会话编号或数据库引擎版本文本。 返回类型 smallint。 示例 `@@SPID`。

## @@TEXTSIZE

`@@TEXTSIZE`

读取锁定超时毫秒数、最大连接数、最大数值精度或大字段传输长度设置。 示例 `@@TEXTSIZE`。

## @@TIMETICKS

`@@TIMETICKS`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@TIMETICKS`。

## @@TOTAL_ERRORS

`@@TOTAL_ERRORS`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@TOTAL_ERRORS`。

## @@TOTAL_READ

`@@TOTAL_READ`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@TOTAL_READ`。

## @@TOTAL_WRITE

`@@TOTAL_WRITE`

读取实例级连接、CPU、I/O 或网络累计计数。持续时间与计数单位依具体指标。 示例 `@@TOTAL_WRITE`。

## @@TRANCOUNT

`@@TRANCOUNT`

返回会话选项位图、事务嵌套计数或事务可提交状态。XACT_STATE 的 1、0、-1 对应可提交、无事务、只能回滚。 示例 `@@TRANCOUNT`。

## @@VERSION

`@@VERSION`

返回当前服务器名、服务名、会话编号或数据库引擎版本文本。 返回类型 nvarchar。 示例 `@@VERSION`。

## XACT_STATE

`XACT_STATE()`

返回会话选项位图、事务嵌套计数或事务可提交状态。XACT_STATE 的 1、0、-1 对应可提交、无事务、只能回滚。 返回类型 smallint。 示例 `XACT_STATE()`。
