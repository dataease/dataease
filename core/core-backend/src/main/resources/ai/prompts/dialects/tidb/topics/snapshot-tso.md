# 历史快照、TSO 时间戳与只读事务

> 查几秒前的数据、在时间范围内选新鲜快照，或把 TiDB 的 TSO 解读为时间时读。

`FROM t AS OF TIMESTAMP datetime_expr` 读取该快照时刻可见的数据。时间须处在当前 TiDB 可以读取的范围内，不能早于 GC safe point，查询中的各表须共享同一个读取时间。历史读取确认表在快照时存在，用同一时区解释输入日期。

`TIDB_BOUNDED_STALENESS(min_time,max_time)` 供 AS OF TIMESTAMP 使用，按副本可读进度在给定界限内选尽量新的快照，min_time 不得晚于 max_time。例如查询已有订单表的可读近况。

~~~sql
SELECT COUNT(*) FROM orders AS OF TIMESTAMP
  TIDB_BOUNDED_STALENESS(NOW()-INTERVAL 30 SECOND,NOW()-INTERVAL 5 SECOND)
~~~

返回选定快照中的订单数。TIDB_CURRENT_TSO() 读取当前事务的整型时间戳。自动提交的单条查询可能得到 0，此时 TIDB_PARSE_TSO(0) 返回 NULL。对于已有的有效 TSO，TIDB_PARSE_TSO(tso) 提取物理时间，TIDB_PARSE_TSO_LOGICAL(tso) 提取逻辑计数。

以下查询对合成值返回物理时刻的 Unix 秒数 1、逻辑计数 7。
历史时间点查询是 SQL 语法，计算字段只取当前记录允许的表达式。

~~~sql
SELECT UNIX_TIMESTAMP(TIDB_PARSE_TSO(262144007)),
       TIDB_PARSE_TSO_LOGICAL(262144007)
~~~
