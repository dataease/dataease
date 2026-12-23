# MySQL 组的产品版本、会话和可选能力

两种助手都可按下列词语检索后按 ID 读取。五个产品分别保留自己的 17 篇正文。协议客户端兼容号、服务端版本、组件注册、会话状态和实际存储副本分别决定一道题能否执行。各产品的这些条件不同，全文没有可直接复用的组合；这批专题均无共享模板依赖。

| 产品 | 专题 ID | 检索与结论 |
| --- | --- | --- |
| MySQL | `compatibility` | 补“会话模式”检索；用 VERSION 和 @@SESSION.sql_mode 判断 8.0 小版本语法与当前引号、转义规则。 |
| MySQL | `component-diagnostics` | 补“可选组件”、只读函数注册查询、无权查看及计算字段条件。Enterprise Encryption 在 8.0.30 切换到新组件，旧函数库的签名与填充方案有差异。 |
| MySQL | `component-masking` | 补“数据脱敏”和 MASK_INNER 的注册检查。8.0.13 起的企业插件与 8.0.33 起的组件支持的参数和掩码函数不同。 |
| MySQL | `identity-network` | 补“连接编号”检索；USER 与 CURRENT_USER、连接编号与 Performance Schema 线程编号各有用途。 |
| MySQL | `operational-scope` | 独立保留。GET_LOCK、会话赋值、等待复制等有副作用；查锁是否空闲可读 identity-network。 |
| MySQL | `sys-schema` | 独立保留。sys 例程、EXECUTE 和底层采集决定可见性；限定 `sys.format_bytes` 与无前缀内置函数区分。 |
| MariaDB | `ref-information-functions` | 补“产品版本”。修订固定的旧版本号、连接编号、字符集及影响行数；ROWNUM 与 LAST_VALUE 说明分别对应接受行序号和标量参数。 |
| MariaDB | `ref-miscellaneous-functions` | 补“命名锁”。分别说明空闲位、持锁连接、未占用时的 NULL 和每次生成的 UUID。 |
| MariaDB | `ref-reference-1` | 补“散列摘要”。修正算术、会话赋值、SCHEMA、REPLACE_ORACLE、字节格式化与十个几何构造签名。SHA 为 SHA1 别名；LASTVAL 受本连接的序列取值历史限制。 |
| MariaDB | `ref-reference-2` | 修订两个多边形集合构造签名、sys 例程权限、UUID_v4/v7 的 11.7 门槛及 VALUE 的写入上下文。向量段另按本库的余弦零向量、异维欧氏距离结果维护。 |
| TiDB | `query-hints` | 补“查询提示”，区分计划选择与单条查询的时间/资源限制。TiFlash 和 MPP 提示还需可用副本、匹配的查询块和计划。 |
| TiDB | `read-only-boundary` | 独立保留。IS_FREE_LOCK 与 IS_USED_LOCK 可观察命名锁；NEXTVAL 推动序列，GET_LOCK 改变会话锁。 |
| TiDB | `server-session` | 补“产品版本”。VERSION 的兼容号、TiDB 后缀和 TIDB_VERSION 中的 Release Version 含义不同。 |
| TiDB | `snapshot-tso` | 历史快照需要同一可读时间点、当时已存在且可读的表。修正自动提交时事务 TSO 可能为 0 的条件，给出物理时间与逻辑计数的独立样本。 |
| TiDB | `storage-diagnostics` | 补“语句指纹”。结构相同但常量不同的 SQL 可以有同一摘要；反查依赖语句汇总保留和 PROCESS 权限。分片哈希另用 TIDB_SHARD 或 VITESS_HASH。 |
| StarRocks | `ref-utility-functions` | 补“协议兼容号”，区分 VERSION、CURRENT_VERSION 和 @@version_comment；核对未选库返回空字符串及原生 SQL 限制。 |
| MongoDB Connector for BI | `ref-information-functions` | 保留后端版本、mongosqld 和协议版本的区分，补 EXPLAIN 的语句形式和计算字段边界。连接器版本未知时可读 @@version_comment，只有协议号时保留未知。 |

## 产品与组件

- MySQL 8.0.46 的 sys 主、次、补丁版本分别为 8、0、46；`sys.format_bytes(1024)` 返回 1.00 KiB。Performance Schema 开启时，注册表对 mask_inner、create_digest 的匹配数为 0，两次合成调用均报函数不存在。缺少注册表读取权限时，应保留“待核实”；企业组件的正向输出依照手册，需在已装组件上验收。[MySQL 8.0.46 基线](mysql-8.0.46.md) · [可加载函数注册表](https://dev.mysql.com/doc/refman/8.0/en/obtaining-loadable-function-information.html) · [企业版加密](https://dev.mysql.com/doc/refman/8.0/en/enterprise-encryption.html) · [数据掩码](https://dev.mysql.com/doc/refman/8.0/en/data-masking.html)
- TiDB 手册和实现基线为 8.5.8，原生实例实际返回 `8.0.11-TiDB-v8.5.3` 和 `Release Version: v8.5.3`。在同一张已有表上，读 5 秒前和 5 至 30 秒之间的快照均找到预期的一行，查询该表创建以前的快照报表不存在。自动提交单条查询的 TIDB_CURRENT_TSO 为 0，转换物理时间得到 NULL。已知 TSO 262144007 的 Unix 秒为 1、逻辑计数为 7。带 MAX_EXECUTION_TIME 的两行计数为 2；这个计数不能证明发生了超时或选择了特定副本。[TiDB 8.5.8 资料](tidb-8.5.8.md) · [AS OF TIMESTAMP](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/as-of-timestamp.md) · [事务 TSO](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/functions-and-operators/tidb-functions.md)
- StarRocks 3.5.21 的协议号为 8.0.33，CURRENT_VERSION 与 @@version_comment 均以 3.5.21 开头。无默认数据库的连接得到长度为 0 的字符串，IS NULL 为 0。MariaDB 在同一条件下 DATABASE() 为 NULL。[StarRocks 3.5 参考](starrocks-3.5.md) · [StarRocks 系统变量](https://docs.starrocks.io/docs/sql-reference/System_variable)
- mongosqld 2.14.28 通过 DataEase SQL 预览返回协议号 5.7.12、连接器标识 mongosqld v2.14.28。两列均不含后端 MongoDB Server 版本；需要该信息时在目标 MongoDB 实例查 db.version()。连接器支持清单标注的是 2.2，执行样本的连接器为 2.14.28。[MongoDB BI 连接与逐项资料](mongo-guide.md) · [MongoDB db.version()](https://www.mongodb.com/docs/manual/reference/method/db.version/)

## MariaDB 混合参考的函数归属

13.0.2 默认模式实际接受三参数 REPLACE_ORACLE，`REPLACE_ORACLE('abc','b','x')` 返回 axc。SCHEMA() 可直接调用，未加引号的 SCHEMAS() 报语法错误。SHA('abc') 返回 40 位十六进制文本，SHA(NULL) 返回 NULL。UUID_v4() 和 UUID_v7() 的结果版本位分别为 4 和 7，直接按目录标题拼写 UUIDv4() 或 UUIDv7() 均报函数不存在。[MariaDB 13.0.2 资料](mariadb-13.0.2.md) · [逐函数来源](mariadb.tsv) · [MariaDB UUID_v7](https://mariadb.com/docs/server/reference/sql-functions/secondary-functions/miscellaneous-functions/uuid_v7)

| 业务问题 | 两篇混合参考中的章节及续查方向 |
| --- | --- |
| 字符与日期 | CHARACTER_LENGTH、CONCAT_OPERATOR_ORACLE、LPAD/RPAD/LTRIM/RTRIM/REPLACE/SUBSTR/TRIM 的 Oracle 兼容变体、RLIKE 归字符专题。MONTHS_BETWEEN、TRUNC(date,fmt) 归日期专题。 |
| 数值、空值与汇总 | 算术、CASE、TO_NUMBER 归数值与空值专题，MEDIAN OVER 归窗口专题。FORMAT_BYTES 和 sys 辅助例程用于格式化结果。 |
| JSON 与空间 | JSON_KEY_VALUE 归 JSON 路径专题。MBR、ST_Collect、Geohash、简化、校验和 WKT/WKB 构造归空间专题。12 个集合几何构造签名分别用面、线、点集合往返核对。 |
| 向量 | VEC_DISTANCE 依赖索引距离；VEC_DISTANCE_COSINE 的零向量及 VEC_DISTANCE_EUCLIDEAN 的异维结果按 13.0.2 实例说明。[距离和近似统计](mysql-spatial-topics.md) |
| 会话和只读范围 | LASTVAL 需要已有序列及本连接历史；SHA、SCHEMA、UUID 和 sys 诊断留在本专题。赋值、VALUE 的写入上下文只作边界说明。[MariaDB 序列上次取值](https://mariadb.com/docs/server/reference/sql-structure/sequences/sequence-functions/previous-value-for-sequence_name) |

计算字段抽屉使用相同的产品目录。受控公式校验分别拒绝了 MySQL 的 MASK_INNER、MariaDB 的 CONNECTION_ID、TiDB 的 TIDB_PARSE_TSO、StarRocks 的 CURRENT_VERSION 和 MongoDB BI 的 VERSION，五库均能绑定直接字段引用。版本、组件和计划诊断在 SQL 入口执行。
