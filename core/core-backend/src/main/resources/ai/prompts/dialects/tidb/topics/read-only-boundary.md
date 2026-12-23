# 只读表达式、会话锁与序列边界

> 判断 SELECT 内的函数是否会改会话、占锁、推动序列或访问服务器文件时读。

LASTVAL(seq_name) 只读取本会话最近取得的指定序列值，当前会话从未取值时返回 NULL。NEXTVAL(seq_name)、NEXT VALUE FOR seq_name、SETVAL(seq_name,v) 改变序列，不能作为只读样本。

IS_FREE_LOCK(name) 返回锁是否可用，IS_USED_LOCK(name) 返回占有连接 ID 或 NULL；其他会话占锁且无法取到其 ID 时可得 1。GET_LOCK(name,timeout)、RELEASE_LOCK(name)、RELEASE_ALL_LOCKS() 影响集群会话锁。SLEEP(seconds)、BENCHMARK(count,expr) 占用执行资源。给业务数据集提出建议时请用列值、COUNT 等只读运算。

LOAD_FILE(path) 8.5.8 的实现返回 NULL，不能用于文件读取；MASTER_POS_WAIT 不可用。VALUES(col) 属于 INSERT 的冲突更新，LAST_INSERT_ID(expr)、用户变量赋值和事务/管理指令也超出只读范围。EXPLAIN 是诊断命令，EXPLAIN ANALYZE 会执行其操作数，生成数据集查询时输出普通 SELECT。

例如统计已有唯一订单号的行数写 `SELECT COUNT(order_id) FROM orders`；查询行数无需分配新 ID、读会话序列或获取命名锁。

库版本与部署模式以目标端 SELECT VERSION()、TIDB_VERSION() 为准。8.5 Self-Managed 的 MySQL 协议兼容层也不提供通用 GIS 空间类型/函数、XML 函数或 MySQL Enterprise 专属组件。
