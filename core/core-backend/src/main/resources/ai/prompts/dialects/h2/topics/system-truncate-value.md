# 空值、数组、会话或元数据 · TRUNCATE_VALUE 至 H2VERSION

> 检查 H2 版本、当前用户、角色或搜索路径时读。TRUNCATE_VALUE、CURRENT_PATH、CURRENT_ROLE、CURRENT_USER、H2VERSION。

## TRUNCATE_VALUE

`TRUNCATE_VALUE(value, precisionInt, forceBoolean)`

按目标精度截短值。force 为真时也处理固定精度类型。

示例 `TRUNCATE_VALUE('abcdef',3,TRUE)`。本例返回 `CHARACTER VARYING`，`abc`。

## CURRENT_PATH

`CURRENT_PATH`

读取用于解析例程等名称的模式搜索路径。

示例 `CURRENT_PATH`。本例返回 `CHARACTER VARYING`，当前模式搜索路径。

## CURRENT_ROLE

`CURRENT_ROLE`

H2 2.2.220 返回 PUBLIC 角色名。

示例 `CURRENT_ROLE`。本例返回 `CHARACTER VARYING`，PUBLIC。

## CURRENT_USER

`CURRENT_USER | SESSION_USER | SYSTEM_USER | USER`

读取当前会话数据库用户名。

示例 `CURRENT_USER`。本例返回 `CHARACTER VARYING`，当前账号名。

## H2VERSION

`H2VERSION()`

返回当前 H2 引擎版本字符串，检查兼容性时使用。

示例 `H2VERSION()`。本例返回 `CHARACTER VARYING`，`2.2.220`。
