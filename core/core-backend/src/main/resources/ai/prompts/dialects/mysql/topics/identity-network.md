# 会话信息、IP、UUID 与只读监测

> 比较数据库与登录身份、编码 IP/UUID、查询线程或读复制拓扑的状态时读。

- `DATABASE()`、`SCHEMA()` 返回当前默认库名，未选库为 NULL。`USER()`（`SESSION_USER()`、
  `SYSTEM_USER()`）给出连接提供的用户和客户端主机。`CURRENT_USER[()]` 是认证或定义者权限上下文。
  `CURRENT_ROLE()` 返回活跃角色字符串，`ROLES_GRAPHML()` 有 ROLE_ADMIN 或旧 SUPER 权限时可见角色图
  XML，否则只含空 graphml 元素。`VERSION()`、`ICU_VERSION()` 为服务端/ICU 版本字符串。
  `CONNECTION_ID()` 返回当前连接整数编号。例如
  `SELECT DATABASE(),CURRENT_USER(),CONNECTION_ID()` 给当前会话一行。
- `ROW_COUNT()` 读取上条语句的影响行数，返回结果集的 SELECT 一般给 −1。`FOUND_ROWS()` 依赖上一条查询与
  SQL_CALC_FOUND_ROWS，自 8.0.17 弃用。`LAST_INSERT_ID()` 返回本连接最近自动生成的 ID，带参数
  `LAST_INSERT_ID(n)` 会改变连接状态。连接池中的“上一次”依赖实际会话，不能用于还原业务表主键。`DEFAULT(col)`
  读取列可使用的默认值。要求字面默认值，不支持表达式默认值。`NAME_CONST('label',42)` 返回整数 42 并命名输出列，属内部日志用途，
  查询可直接写 `42 AS label`。
- `INET_ATON(ipv4_text)` ↔ `INET_NTOA(integer)` 在 IPv4 文本与无符号数间转换。
  `INET6_ATON(text)` ↔ `INET6_NTOA(bytes)` 支持 IPv4/IPv6 的 4/16 字节表示。
  `IS_IPV4(text)`、`IS_IPV6(text)` 判格式合法性。`IS_IPV4_COMPAT(bytes)` 与
  `IS_IPV4_MAPPED(bytes)` 分别判 IPv4 兼容/映射的 16 字节 IPv6 表示。
  `IS_IPV4_MAPPED(INET6_ATON('::ffff:192.0.2.1'))` 返回 1。无效转换可能返回 NULL。
- `UUID()` 返回 UUID 文本，`UUID_SHORT()` 返回基于实例和启动时间等条件的 64 位整数，跨实例唯一性有配置前提。
  `IS_UUID(s)` 判可接受格式。`UUID_TO_BIN(s[,swap])` 转 16 字节，`BIN_TO_UUID(b[,swap])`
  反向转文本。swap=1 调整基于时间的字段顺序，往返须相同。
  `BIN_TO_UUID(UUID_TO_BIN('aaaaaaaa-bbbb-1ccc-8ddd-eeeeeeeeeeee',1),1)` 还原原字符串。
- `FORMAT_BYTES(n)`、`FORMAT_PICO_TIME(n)` 返回易读字节/皮秒单位文本。`PS_CURRENT_THREAD_ID()`、
  `PS_THREAD_ID(connection_id)` 返回 Performance Schema 的线程编号。
  `SELECT PS_THREAD_ID(CONNECTION_ID())` 在启用所需监测时可得本线程 ID。无法确定时可为 NULL。8.0.16+
  有这些内置函数，先确认 Performance Schema 和版本。
- `IS_FREE_LOCK(name)`、`IS_USED_LOCK(name)` 仅观察命名锁，前者返回是否空闲，后者返回持有者连接号或 NULL。
  `GTID_SUBSET(a,b)` 判断 GTID 集合包含，`GTID_SUBTRACT(a,b)` 返回差集字符串。
  `GTID_SUBSET('','')` 为 1。Group Replication 插件提供
  `group_replication_get_communication_protocol()`（版本文本）、
  `group_replication_get_write_concurrency()`（并发共识实例数），限已启用且允许查看的实例。

MySQL 8.0.46 · 2026-12-01。
[information-functions](https://dev.mysql.com/doc/refman/8.0/en/information-functions.html)
[miscellaneous-functions](https://dev.mysql.com/doc/refman/8.0/en/miscellaneous-functions.html)
[performance-schema-functions](https://dev.mysql.com/doc/refman/8.0/en/performance-schema-functions.html)
[locking-functions](https://dev.mysql.com/doc/refman/8.0/en/locking-functions.html)
[gtid-functions](https://dev.mysql.com/doc/refman/8.0/en/gtid-functions.html)
[group-replication-functions-for-communication-protocol](https://dev.mysql.com/doc/refman/8.0/en/group-replication-functions-for-communication-protocol.html)
[group-replication-functions-for-maximum-consensus](https://dev.mysql.com/doc/refman/8.0/en/group-replication-functions-for-maximum-consensus.html)
