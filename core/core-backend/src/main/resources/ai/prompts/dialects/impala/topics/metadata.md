# Impala 会话与进程信息

> 在 Apache Impala 4.5.0 查当前身份、数据库、会话、协调节点或生成 UUID 时读。

## CURRENT_DATABASE / CURRENT_CATALOG

返回当前数据库名称。

`()` → `STRING`

示例 `CURRENT_DATABASE()`

## CURRENT_SESSION / CURRENT_SID

返回当前会话标识。

`()` → `STRING`

示例 `CURRENT_SESSION()`

## USER / SESSION_USER

返回建立连接的用户身份。

`()` → `STRING`

示例 `USER()`

## EFFECTIVE_USER / CURRENT_USER / LOGGED_IN_USER

返回当前查询的有效用户身份，代理连接时可与连接用户不同。

`()` → `STRING`

示例 `EFFECTIVE_USER()`

## UUID

生成新的 UUID 文本。

`()` → `STRING`

示例 `UUID()`

## PID

返回执行端进程标识。

`()` → `INT`

示例 `PID()`

## VERSION

返回当前 Impala 服务版本信息。

`()` → `STRING`

示例 `VERSION()`

## COORDINATOR

返回查询协调端信息。

`()` → `STRING`

示例 `COORDINATOR()`

## SLEEP

等待指定毫秒并返回布尔值。每个输入行均可能触发等待。

`(INT)` → `BOOLEAN`

示例 `SLEEP(1)`
