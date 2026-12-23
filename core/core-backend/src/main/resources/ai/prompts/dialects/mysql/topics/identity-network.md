# 会话信息、IP、UUID 与只读监测

> 查看连接编号、比较数据库与登录身份、编码 IP/UUID、查询线程或读复制拓扑的状态时读。

{{shared:mysql/session-network}}

- MySQL 的 USER() 给出连接提供的用户和客户端主机。CURRENT_ROLE() 返回活跃角色字符串。CURRENT_USER 还可能反映定义者权限。ROLES_GRAPHML() 在有 ROLE_ADMIN 或旧 SUPER 权限时可见角色图 XML，否则只含空 graphml 元素。
  VERSION() 和 ICU_VERSION() 返回服务端和 ICU 版本。
- ROW_COUNT() 读取上条语句的影响行数，返回结果集的 SELECT 一般给 −1。FOUND_ROWS() 依赖上一条查询与 SQL_CALC_FOUND_ROWS，自 8.0.17 弃用。
  LAST_INSERT_ID() 返回本连接最近自动生成的 ID。DEFAULT(col) 要求字面默认值，不能取表达式默认值。NAME_CONST 用于内部日志。
- UUID_SHORT() 返回基于实例和启动时间等条件的 64 位整数，跨实例唯一性有配置前提。
- `FORMAT_BYTES(n)`、`FORMAT_PICO_TIME(n)` 返回易读字节/皮秒单位文本。`PS_CURRENT_THREAD_ID()`、
  `PS_THREAD_ID(connection_id)` 返回 Performance Schema 的线程编号。
  `SELECT PS_THREAD_ID(CONNECTION_ID())` 在启用所需监测时可得本线程 ID。无法确定时可为 NULL。8.0.16+
  有这些内置函数，先确认 Performance Schema 和版本。
- `IS_FREE_LOCK(name)`、`IS_USED_LOCK(name)` 仅观察命名锁，前者返回是否空闲，后者返回持有者连接号或 NULL。
  `GTID_SUBSET(a,b)` 判断 GTID 集合包含，`GTID_SUBTRACT(a,b)` 返回差集字符串。
  `GTID_SUBSET('','')` 为 1。Group Replication 插件提供
  `group_replication_get_communication_protocol()`（版本文本）、
  `group_replication_get_write_concurrency()`（并发共识实例数），限已启用且允许查看的实例。
