# 桌面 MySQL 模式函数 · UNIX_TIMESTAMP 至 LAST_INSERT_ID

> 在桌面兼容模式下按秒转换 Unix 时间、去掉日内时间或查询自增编号时读。UNIX_TIMESTAMP、FROM_UNIXTIME、DATE (MySQL mode)、LAST_INSERT_ID。

## UNIX_TIMESTAMP

`UNIX_TIMESTAMP([timestamp])`

桌面兼容模式特有。以秒返回有符号 32 位 Unix 时间。无参取当前时刻，带偏移值保留瞬时语义。

示例 `UNIX_TIMESTAMP(TIMESTAMP WITH TIME ZONE '1970-01-01 00:00:03Z')`。本例返回 `INTEGER`，`3`。

## FROM_UNIXTIME

`FROM_UNIXTIME(seconds [, format])`

桌面兼容模式特有。秒数按 JVM 本地时区格式化为字符串，可附格式。毫秒值应先除以 1000。

示例 `FROM_UNIXTIME(86400,'%Y')`。本例返回 `CHARACTER VARYING`，`1970`。

## DATE (MySQL mode)

`DATE(value)`

桌面兼容模式特有，去掉日期时间的日内部分。

示例 `DATE(TIMESTAMP '2025-01-02 23:45:00')`。本例返回 `DATE`，`2025-01-02`。

## LAST_INSERT_ID

`LAST_INSERT_ID()`

桌面兼容模式的无参形式读取本会话最近的自增编号。带参数形式会修改会话状态。

示例 `LAST_INSERT_ID()`。本例返回 `BIGINT`，当前连接最近分配的标识。
