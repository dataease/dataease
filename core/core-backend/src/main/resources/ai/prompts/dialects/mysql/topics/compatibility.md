# MySQL 版本、SQL mode 与只读范围

> 确认当前连接是否适用 MySQL 8.0 语法，或判断模式、引号、只读权限和引擎差异时读。

本目录对照 Oracle MySQL Community Server 8.0.46 和 8.0 手册。入口标识 mysql。先用
`SELECT VERSION(), @@SESSION.sql_mode, @@lower_case_table_names,
@@SESSION.time_zone, @@collation_connection`
读当前会话。8.0 引入 CTE、窗口。8.0.14 引入 LATERAL，8.0.19 引入独立 VALUES/TABLE，8.0.31 增加
INTERSECT/EXCEPT。5.7 连接上可用派生表等相应写法。本基线聚焦 MySQL Server。NDB Cluster 专有运维接口、
HeatWave 服务和第三方实现要按部署另查。

核对样本服务器 `lower_case_table_names=1`，表名存为小写、查询比较不区分大小写，其他主机取决于启动配置和文件系统。引用保留字、
空格或非普通字符时给每段加反引号，嵌入的反引号写两次。列别名在引用位置使用标识符引号。`ANSI_QUOTES` 把双引号解释成标识符。文本统一用单引号。
`NO_BACKSLASH_ESCAPES` 取消字符串的反斜杠转义。`IGNORE_SPACE` 改变部分内置函数名后空白的解释，应紧接左括号。
`PIPES_AS_CONCAT` 使 || 变为字符串拼接。`HIGH_NOT_PRECEDENCE` 改变 NOT 与 BETWEEN 的结合方式，
用括号固定意图。`NO_UNSIGNED_SUBTRACTION` 改变含无符号整数的减法结果类型。排序、去重、LIKE 和分组还依赖列或显式 COLLATE、
字符集与尾随空格规则。

样本 SQL mode 启用
`ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION`。
零日期、不完整日期和错误转换会因函数、语句类型及模式而返回 NULL、警告或错误。SELECT 除零通常返回 NULL，
ERROR_FOR_DIVISION_BY_ZERO 下还发出警告。显式处理分母、缺值和时区。表/列 SELECT 权限决定可见性。元数据、
外部组件还各有独立条件。

结果查询返回行集。`SELECT ... INTO OUTFILE|DUMPFILE` 写文件、`INTO var` 或 `@var := expr`
改会话状态。`FOR UPDATE`、`FOR SHARE`、`LOCK IN SHARE MODE` 及 NOWAIT/SKIP LOCKED 是锁定读取。
DDL、DML、CALL、事务/锁操作、安装和控制复制均不属于分析查询示例。`EXPLAIN [FORMAT=...] SELECT ...` 是诊断入口，
EXPLAIN ANALYZE 实际执行计划，须按场景处理。查询用户可定义函数、存储函数、视图和 UDF 的存在、权限和副作用由当前部署决定。原生查询函数可在
SQL 编辑器按条件使用。计算字段使用画布绑定的字段、当前支持的公式和正式校验。示例中的表/列须换成当前获准的数据集结构。

MySQL 8.0.46 · 2026-12-01。
[select](https://dev.mysql.com/doc/refman/8.0/en/select.html)
[sql-mode](https://dev.mysql.com/doc/refman/8.0/en/sql-mode.html)
[identifier-case-sensitivity](https://dev.mysql.com/doc/refman/8.0/en/identifier-case-sensitivity.html)
[identifiers](https://dev.mysql.com/doc/refman/8.0/en/identifiers.html)
[charset](https://dev.mysql.com/doc/refman/8.0/en/charset.html)
[stored-programs-logging](https://dev.mysql.com/doc/refman/8.0/en/stored-programs-logging.html)
