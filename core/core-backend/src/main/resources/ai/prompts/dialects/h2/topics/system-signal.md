# 空值、数组、会话或元数据 · SIGNAL 至 LEAST

> 选择最大最小值或估算空间包围盒时读。SIGNAL、ESTIMATED_ENVELOPE、FILE_READ、FILE_WRITE、GREATEST、LEAST。

## SIGNAL

主动抛出给定 SQLSTATE 的异常。 此项仅用于辨认边界，助手查询使用授权的业务列。

## ESTIMATED_ENVELOPE

`ESTIMATED_ENVELOPE(tableNameString, columnNameString)`

用空间索引估算某表几何列的包围盒。需有效的空间列与索引，空集可得 NULL。

示例 `ESTIMATED_ENVELOPE('shapes','g')`。本例返回 `GEOMETRY`，`NULL`。

## FILE_READ

`FILE_READ(fileNameString [,encodingString])`

按管理权限读取数据库以外的文件或 URL，结果可能为 BLOB 或 CLOB。 指定编码返回 CLOB，只给文件名返回 BLOB。 条件示例 `FILE_READ('orders.csv','UTF-8')`。

## FILE_WRITE

向数据库以外的路径写文件。 此项仅用于辨认边界，助手查询使用授权的业务列。

## GREATEST

`GREATEST(aValue, bValue [,...])`

选取多个可比较表达式中的最大值。 桌面模式忽略 NULL，全部为 NULL 时才返回 NULL。

示例 `GREATEST(7,11,3)`。本例返回 `INTEGER`，`11`。

## LEAST

`LEAST(aValue, bValue [,...])`

选取多个可比较表达式中的最小值。 桌面模式忽略 NULL，全部为 NULL 时才返回 NULL。

示例 `LEAST(7,11,3)`。本例返回 `INTEGER`，`3`。
