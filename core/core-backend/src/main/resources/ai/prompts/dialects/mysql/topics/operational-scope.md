# 内部函数、会话副作用与管理操作

> 某个函数出现在官方索引，却涉及系统字典、锁、文件读写、复制管理或延迟执行时读。

MySQL 8.0 的函数索引还包含系统实现入口。数据集查询的输入是当前获准表/列。普通业务查询使用公开查询接口。本页给出官方索引和 8.0.46
运行时注册表中其余入口的归属。

- 会改变连接状态的命名锁函数包括 GET_LOCK、RELEASE_LOCK、RELEASE_ALL_LOCKS。SLEEP 会让连接等待、BENCHMARK
  重复执行表达式。二者属于诊断。LOAD_FILE 依赖 FILE 权限及服务器文件系统。它读取库外文件。VALUES(col) 是写入语句的旧取值写法，
  与返回关系的 VALUES ROW(...) 有别。赋值运算 :=、SET 中的 = 与 LAST_INSERT_ID(expr) 会写入会话状态。
- 占用查询连接等待复制位点或 GTID 的函数包括 MASTER_POS_WAIT（旧名）、SOURCE_POS_WAIT、
  WAIT_FOR_EXECUTED_GTID_SET、WAIT_UNTIL_SQL_THREAD_AFTER_GTIDS（弃用）。
  修改异步故障转移候选源的函数包括 asynchronous_connection_failover_add_managed、
  asynchronous_connection_failover_add_source、
  asynchronous_connection_failover_delete_managed、
  asynchronous_connection_failover_delete_source、
  asynchronous_connection_failover_reset。
- 改变主节点、模式或集群配置的 Group Replication 函数包括 group_replication_set_as_primary、
  group_replication_switch_to_multi_primary_mode、
  group_replication_switch_to_single_primary_mode、
  group_replication_set_communication_protocol、
  group_replication_set_write_concurrency、
  group_replication_disable_member_action、group_replication_enable_member_action、
  group_replication_reset_member_actions。两个纯读取的 group_replication_get_*
  函数见会话监测专题。
- MySQL 字典视图内部使用的权限和属性函数包括 CAN_ACCESS_COLUMN、CAN_ACCESS_DATABASE、CAN_ACCESS_TABLE、
  CAN_ACCESS_USER、CAN_ACCESS_VIEW、CAN_ACCESS_TRIGGER、CAN_ACCESS_ROUTINE、
  CAN_ACCESS_EVENT、CAN_ACCESS_RESOURCE_GROUP、GET_DD_COLUMN_PRIVILEGES、
  GET_DD_CREATE_OPTIONS、GET_DD_INDEX_SUB_PART_LENGTH、GET_DD_SCHEMA_OPTIONS、
  GET_DD_TABLESPACE_PRIVATE_DATA、GET_DD_INDEX_PRIVATE_DATA、
  GET_DD_PROPERTY_KEY_VALUE、REMOVE_DD_PROPERTY_KEY、CONVERT_CPU_ID_MASK、
  IS_VISIBLE_DD_OBJECT、CONVERT_INTERVAL_TO_USER_INTERVAL。公开元数据以已有权限访问
  INFORMATION_SCHEMA 视图。
- 供字典或存储引擎内部读取统计的函数包括 INTERNAL_AUTO_INCREMENT、INTERNAL_AVG_ROW_LENGTH、
  INTERNAL_CHECK_TIME、INTERNAL_CHECKSUM、INTERNAL_DATA_FREE、INTERNAL_DATA_LENGTH、
  INTERNAL_DD_CHAR_LENGTH、INTERNAL_GET_COMMENT_OR_ERROR、
  INTERNAL_GET_ENABLED_ROLE_JSON、INTERNAL_GET_HOSTNAME、INTERNAL_GET_USERNAME、
  INTERNAL_GET_VIEW_WARNING_OR_ERROR、INTERNAL_INDEX_COLUMN_CARDINALITY、
  INTERNAL_INDEX_LENGTH、INTERNAL_IS_ENABLED_ROLE、INTERNAL_IS_MANDATORY_ROLE、
  INTERNAL_KEYS_DISABLED、INTERNAL_MAX_DATA_LENGTH、INTERNAL_TABLE_ROWS、
  INTERNAL_UPDATE_TIME、INTERNAL_GET_PARTITION_NODEGROUP、
  INTERNAL_GET_DD_COLUMN_EXTRA、INTERNAL_GET_MANDATORY_ROLES_JSON。
- 读取表空间内部元数据的函数包括 INTERNAL_TABLESPACE_ID、INTERNAL_TABLESPACE_TYPE、
  INTERNAL_TABLESPACE_LOGFILE_GROUP_NAME、
  INTERNAL_TABLESPACE_LOGFILE_GROUP_NUMBER、INTERNAL_TABLESPACE_FREE_EXTENTS、
  INTERNAL_TABLESPACE_TOTAL_EXTENTS、INTERNAL_TABLESPACE_EXTENT_SIZE、
  INTERNAL_TABLESPACE_INITIAL_SIZE、INTERNAL_TABLESPACE_MAXIMUM_SIZE、
  INTERNAL_TABLESPACE_AUTOEXTEND_SIZE、INTERNAL_TABLESPACE_VERSION、
  INTERNAL_TABLESPACE_ROW_FORMAT、INTERNAL_TABLESPACE_DATA_FREE、
  INTERNAL_TABLESPACE_STATUS、INTERNAL_TABLESPACE_EXTRA。LIKE_RANGE_MIN 与
  LIKE_RANGE_MAX 为调试/测试构建的范围函数，正式查询按 LIKE 表达式比较。

MySQL 8.0.46 · 2026-12-01。
[built-in-function-reference](https://dev.mysql.com/doc/refman/8.0/en/built-in-function-reference.html)
[internal-functions](https://dev.mysql.com/doc/refman/8.0/en/internal-functions.html)
[locking-functions](https://dev.mysql.com/doc/refman/8.0/en/locking-functions.html)
[replication-functions-async-failover](https://dev.mysql.com/doc/refman/8.0/en/replication-functions-async-failover.html)
[replication-functions-synchronization](https://dev.mysql.com/doc/refman/8.0/en/replication-functions-synchronization.html)
[gtid-functions](https://dev.mysql.com/doc/refman/8.0/en/gtid-functions.html)
[8.0.46 源码](https://github.com/mysql/mysql-server/blob/mysql-8.0.46/sql/item_create.cc)
