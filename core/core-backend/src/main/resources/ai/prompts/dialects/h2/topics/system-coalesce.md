# 空值、数组、会话或元数据 · COALESCE 至 CURRENT_CATALOG

> 取第一个非空值、类型转换或查询当前模式时读。COALESCE、CONVERT、CURRVAL、CSVWRITE、CURRENT_SCHEMA、CURRENT_CATALOG。

## COALESCE

`{ COALESCE | { NVL } } (aValue, bValue [,...]) | IFNULL(aValue, bValue)`

依次选第一个非 NULL 的值，结果采用各分支兼容的公共类型。

示例 `COALESCE(NULL,42,9)`。本例返回 `INTEGER`，`42`。

## CONVERT

`CONVERT(value, dataTypeOrDomain)`

显式转换为指定目标类型。在桌面 MySQL 模式下值在前，目标类型在后。

示例 `CONVERT('42',INTEGER)`。本例返回 `INTEGER`，`42`。

## CURRVAL

`CURRVAL( [ schemaNameString, ] sequenceString )`

返回会话中该序列最近分配的值。须已有序列且本会话已取过值。读取本身不推进序列。

示例 `CURRVAL('PUBLIC','demo_seq')`。本例返回 `BIGINT`，`7`。

## CSVWRITE

将查询导出到服务器文件系统。 此项仅用于辨认边界，助手查询使用授权的业务列。

## CURRENT_SCHEMA

`CURRENT_SCHEMA | SCHEMA()`

返回当前默认模式名。

示例 `CURRENT_SCHEMA`。本例返回 `CHARACTER VARYING`，当前模式名。

## CURRENT_CATALOG

`CURRENT_CATALOG | DATABASE()`

返回当前数据库名。

示例 `CURRENT_CATALOG`。本例返回 `CHARACTER VARYING`，当前库名。
